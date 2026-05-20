package com.aicode.saas;

import org.junit.jupiter.api.Assumptions;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * 真实 MySQL 集成测试，显式启用后验证核心落库链路和跨租户隔离不会只停留在 Mock 层。
 */
class RealMysqlTenantIsolationIntegrationTest {
    private static final String ENABLED_PROPERTY = "saas.mysql.integration.enabled";
    private static final String URL_PROPERTY = "saas.mysql.integration.url";
    private static final String USER_PROPERTY = "saas.mysql.integration.user";
    private static final String PASSWORD_PROPERTY = "saas.mysql.integration.password";

    /**
     * 在真实 MySQL 测试前校验连接参数，避免误连正式库或默认业务库。
     */
    @BeforeAll
    static void requireExplicitTestDatabase() {
        Assumptions.assumeTrue(Boolean.parseBoolean(System.getProperty(ENABLED_PROPERTY)),
                "真实 MySQL 集成测试默认跳过，请显式设置 -D" + ENABLED_PROPERTY + "=true");
        String url = requiredProperty(URL_PROPERTY);
        String lowerUrl = url.toLowerCase(Locale.ROOT);
        Assumptions.assumeTrue(lowerUrl.contains("test") || lowerUrl.contains("integration"),
                "真实 MySQL 集成测试只允许连接库名包含 test 或 integration 的测试库");
        Assumptions.assumeFalse(lowerUrl.matches(".*[/]saas_project([?].*)?$"),
                "真实 MySQL 集成测试不能直接连接默认业务库 saas_project");
    }

    /**
     * 验证注册核心链路涉及的用户、租户、成员和免费订阅能在真实 MySQL 事务中一起提交。
     */
    @Test
    void shouldPersistRegistrationCoreTablesInOneMysqlTransaction() throws Exception {
        initializeSchema();
        String unique = uniqueSuffix();

        try (Connection connection = openConnection()) {
            connection.setAutoCommit(false);
            try {
                long userId = insertUser(connection, "内测用户-" + unique,
                        "tenant-" + unique + "@example.test", "hash-" + unique);
                long tenantId = insertTenant(connection, "内测企业-" + unique);
                insertTenantMember(connection, tenantId, userId, "owner");
                insertSubscription(connection, tenantId, "free", "system_default");
                connection.commit();

                assertEquals(1, countByLong(connection, "tenant_member", "tenant_id", tenantId));
                assertEquals(1, countByLong(connection, "billing_subscription", "tenant_id", tenantId));
                assertEquals(0, countByLong(connection, "tenant_member", "tenant_id", tenantId + 100000));
            } catch (Exception ex) {
                connection.rollback();
                throw ex;
            } finally {
                connection.setAutoCommit(true);
            }
        }
    }

    /**
     * 验证重复邮箱触发真实唯一键异常时，注册事务中已写入的租户不会被部分提交。
     */
    @Test
    void shouldRollbackTenantCreationWhenDuplicateEmailBreaksRegistrationTransaction() throws Exception {
        initializeSchema();
        String unique = uniqueSuffix();
        String duplicatedEmail = "duplicate-" + unique + "@example.test";

        try (Connection connection = openConnection()) {
            insertUser(connection, "已存在用户-" + unique, duplicatedEmail, "hash-existing-" + unique);
            connection.setAutoCommit(false);
            try {
                long tenantId = insertTenant(connection, "应回滚企业-" + unique);

                SQLException error = assertThrows(SQLException.class,
                        () -> insertUser(connection, "重复邮箱用户-" + unique, duplicatedEmail, "hash-duplicate-" + unique));
                assertTrue(error.getMessage().toLowerCase(Locale.ROOT).contains("duplicate")
                        || "23000".equals(error.getSQLState()));

                connection.rollback();
                assertEquals(0, countByLong(connection, "tenant", "id", tenantId));
            } finally {
                connection.setAutoCommit(true);
            }
        }
    }

    /**
     * 验证 CRM 客户查询必须使用精确租户条件，tenantId=88 不会误读 tenantId=889 的客户。
     */
    @Test
    void shouldReadOnlyExactTenantCustomersFromMysql() throws Exception {
        initializeSchema();
        String unique = uniqueSuffix();

        try (Connection connection = openConnection()) {
            long tenant88CustomerId = insertCustomer(connection, 88L, "客户-88-" + unique, 8801L);
            long tenant889CustomerId = insertCustomer(connection, 889L, "客户-889-" + unique, 88901L);

            List<Long> tenant88Ids = selectCustomerIdsByTenant(connection, 88L);

            assertTrue(tenant88Ids.contains(tenant88CustomerId));
            assertFalse(tenant88Ids.contains(tenant889CustomerId));
        }
    }

    /**
     * 验证同一客户编号只在当前租户边界内查询联系人，防止跨租户同编号客户串读联系人。
     */
    @Test
    void shouldReadContactsOnlyInsideTenantAndCustomerBoundaryFromMysql() throws Exception {
        initializeSchema();
        String unique = uniqueSuffix();

        try (Connection connection = openConnection()) {
            long tenant1CustomerId = insertCustomer(connection, 701L, "租户701客户-" + unique, 70101L);
            long tenant2CustomerId = insertCustomer(connection, 702L, "租户702客户-" + unique, 70201L);
            long tenant1ContactId = insertContact(connection, 701L, tenant1CustomerId, "租户701联系人-" + unique);
            long tenant2ContactId = insertContact(connection, 702L, tenant2CustomerId, "租户702联系人-" + unique);

            List<Long> tenant1ContactIds = selectContactIds(connection, 701L, tenant1CustomerId);

            assertTrue(tenant1ContactIds.contains(tenant1ContactId));
            assertFalse(tenant1ContactIds.contains(tenant2ContactId));
        }
    }

    /**
     * 验证真实订单表按租户精确读取，租户后台不能通过订单编号或状态筛选串读其他租户订单。
     */
    @Test
    void shouldReadOrdersOnlyInsideCurrentTenantFromMysql() throws Exception {
        initializeSchema();
        String unique = uniqueSuffix();

        try (Connection connection = openConnection()) {
            long tenant1OrderId = insertOrder(connection, 8101L, "ORDER-8101-" + unique, "basic", "renewal");
            long tenant2OrderId = insertOrder(connection, 8102L, "ORDER-8102-" + unique, "professional", "renewal");

            List<Long> tenant1OrderIds = selectOrderIdsByTenant(connection, 8101L);

            assertTrue(tenant1OrderIds.contains(tenant1OrderId));
            assertFalse(tenant1OrderIds.contains(tenant2OrderId));
        }
    }

    /**
     * 验证订阅表在真实 MySQL 下强制一个租户只有一条当前订阅，避免权益计算出现多条来源冲突。
     */
    @Test
    void shouldRejectDuplicateCurrentSubscriptionForSameTenantFromMysql() throws Exception {
        initializeSchema();
        long tenantId = 820000L + System.nanoTime() % 100000L;

        try (Connection connection = openConnection()) {
            insertSubscription(connection, tenantId, "free", "system_default");

            SQLException error = assertThrows(SQLException.class,
                    () -> insertSubscription(connection, tenantId, "professional", "payment"));
            assertTrue(error.getMessage().toLowerCase(Locale.ROOT).contains("duplicate")
                    || "23000".equals(error.getSQLState()));
        }
    }

    /**
     * 初始化项目真实建表脚本，仅创建缺失表，不删除、不清空、不覆盖已有测试数据。
     */
    private void initializeSchema() throws Exception {
        try (Connection connection = openConnection()) {
            for (String statement : createTableStatements()) {
                String tableName = tableName(statement);
                if (tableName != null && !tableExists(connection, tableName)) {
                    try (Statement sql = connection.createStatement()) {
                        sql.execute(statement);
                    }
                }
            }
        }
    }

    /**
     * 读取 schema.sql 中的 CREATE TABLE 语句，跳过建库、选库和注释中的危险重建语句。
     */
    private List<String> createTableStatements() throws Exception {
        String schema = readResource("db/schema.sql");
        List<String> statements = new ArrayList<>();
        for (String rawStatement : schema.split(";")) {
            String statement = stripLineComments(rawStatement).trim();
            if (statement.toUpperCase(Locale.ROOT).startsWith("CREATE TABLE ")) {
                statements.add(statement);
            }
        }
        return statements;
    }

    /**
     * 打开测试库连接，凭据只从 JVM 参数读取，测试和日志不会输出明文密码。
     */
    private Connection openConnection() throws SQLException {
        return DriverManager.getConnection(requiredProperty(URL_PROPERTY),
                requiredProperty(USER_PROPERTY),
                System.getProperty(PASSWORD_PROPERTY, ""));
    }

    /**
     * 插入真实用户账号，模拟注册事务中的 sys_user 写入。
     */
    private long insertUser(Connection connection, String name, String email, String passwordHash) throws SQLException {
        try (PreparedStatement statement = connection.prepareStatement(
                "INSERT INTO sys_user (name, email, password_hash, user_type, role_code, status) VALUES (?, ?, ?, 'tenant', 'owner', 'active')",
                Statement.RETURN_GENERATED_KEYS)) {
            statement.setString(1, name);
            statement.setString(2, email);
            statement.setString(3, passwordHash);
            statement.executeUpdate();
            return generatedId(statement);
        }
    }

    /**
     * 插入真实租户，模拟注册事务中的 tenant 写入。
     */
    private long insertTenant(Connection connection, String name) throws SQLException {
        try (PreparedStatement statement = connection.prepareStatement(
                "INSERT INTO tenant (name, status) VALUES (?, 'active')", Statement.RETURN_GENERATED_KEYS)) {
            statement.setString(1, name);
            statement.executeUpdate();
            return generatedId(statement);
        }
    }

    /**
     * 插入租户成员关系，验证成员表真实唯一键和租户边界字段可用。
     */
    private void insertTenantMember(Connection connection, long tenantId, long userId, String roleCode) throws SQLException {
        try (PreparedStatement statement = connection.prepareStatement(
                "INSERT INTO tenant_member (tenant_id, user_id, role_code, status) VALUES (?, ?, ?, 'active')")) {
            statement.setLong(1, tenantId);
            statement.setLong(2, userId);
            statement.setString(3, roleCode);
            statement.executeUpdate();
        }
    }

    /**
     * 插入租户订阅，验证注册默认免费订阅能真实绑定当前租户。
     */
    private void insertSubscription(Connection connection, long tenantId, String planCode, String source) throws SQLException {
        try (PreparedStatement statement = connection.prepareStatement(
                "INSERT INTO billing_subscription (tenant_id, plan_code, status, source) VALUES (?, ?, 'active', ?)")) {
            statement.setLong(1, tenantId);
            statement.setString(2, planCode);
            statement.setString(3, source);
            statement.executeUpdate();
        }
    }

    /**
     * 插入套餐订单，用真实订单表验证订阅和支付链路的租户边界。
     */
    private long insertOrder(Connection connection, long tenantId, String orderNo, String planCode, String orderType)
            throws SQLException {
        try (PreparedStatement statement = connection.prepareStatement(
                "INSERT INTO billing_order (tenant_id, order_no, plan_code, order_type, channel, amount_cent, status) VALUES (?, ?, ?, ?, 'mock', 9900, 'pending')",
                Statement.RETURN_GENERATED_KEYS)) {
            statement.setLong(1, tenantId);
            statement.setString(2, orderNo);
            statement.setString(3, planCode);
            statement.setString(4, orderType);
            statement.executeUpdate();
            return generatedId(statement);
        }
    }

    /**
     * 插入 CRM 客户，用真实表数据验证租户隔离查询。
     */
    private long insertCustomer(Connection connection, long tenantId, String name, long ownerUserId) throws SQLException {
        try (PreparedStatement statement = connection.prepareStatement(
                "INSERT INTO crm_customer (tenant_id, name, owner_user_id, contact_name) VALUES (?, ?, ?, ?)",
                Statement.RETURN_GENERATED_KEYS)) {
            statement.setLong(1, tenantId);
            statement.setString(2, name);
            statement.setLong(3, ownerUserId);
            statement.setString(4, name + "联系人");
            statement.executeUpdate();
            return generatedId(statement);
        }
    }

    /**
     * 插入 CRM 联系人，用真实表数据验证租户和客户双边界。
     */
    private long insertContact(Connection connection, long tenantId, long customerId, String name) throws SQLException {
        try (PreparedStatement statement = connection.prepareStatement(
                "INSERT INTO crm_contact (tenant_id, customer_id, name, is_primary) VALUES (?, ?, ?, 0)",
                Statement.RETURN_GENERATED_KEYS)) {
            statement.setLong(1, tenantId);
            statement.setLong(2, customerId);
            statement.setString(3, name);
            statement.executeUpdate();
            return generatedId(statement);
        }
    }

    /**
     * 按精确租户编号查询客户编号，模拟租户后台客户列表的数据库边界。
     */
    private List<Long> selectCustomerIdsByTenant(Connection connection, long tenantId) throws SQLException {
        List<Long> ids = new ArrayList<>();
        try (PreparedStatement statement = connection.prepareStatement(
                "SELECT id FROM crm_customer WHERE tenant_id = ?")) {
            statement.setLong(1, tenantId);
            try (ResultSet resultSet = statement.executeQuery()) {
                while (resultSet.next()) {
                    ids.add(resultSet.getLong("id"));
                }
            }
        }
        return ids;
    }

    /**
     * 按租户和客户双边界查询联系人，模拟租户后台客户详情联系人读取。
     */
    private List<Long> selectContactIds(Connection connection, long tenantId, long customerId) throws SQLException {
        List<Long> ids = new ArrayList<>();
        try (PreparedStatement statement = connection.prepareStatement(
                "SELECT id FROM crm_contact WHERE tenant_id = ? AND customer_id = ?")) {
            statement.setLong(1, tenantId);
            statement.setLong(2, customerId);
            try (ResultSet resultSet = statement.executeQuery()) {
                while (resultSet.next()) {
                    ids.add(resultSet.getLong("id"));
                }
            }
        }
        return ids;
    }

    /**
     * 按租户边界读取订单编号，模拟租户账单中心只查看当前企业订单。
     */
    private List<Long> selectOrderIdsByTenant(Connection connection, long tenantId) throws SQLException {
        List<Long> ids = new ArrayList<>();
        try (PreparedStatement statement = connection.prepareStatement(
                "SELECT id FROM billing_order WHERE tenant_id = ?")) {
            statement.setLong(1, tenantId);
            try (ResultSet resultSet = statement.executeQuery()) {
                while (resultSet.next()) {
                    ids.add(resultSet.getLong("id"));
                }
            }
        }
        return ids;
    }

    /**
     * 统计单表指定 Long 字段数量，用于验证跨租户不存在误读。
     */
    private int countByLong(Connection connection, String tableName, String columnName, long value) throws SQLException {
        try (PreparedStatement statement = connection.prepareStatement(
                "SELECT COUNT(*) FROM " + tableName + " WHERE " + columnName + " = ?")) {
            statement.setLong(1, value);
            try (ResultSet resultSet = statement.executeQuery()) {
                resultSet.next();
                return resultSet.getInt(1);
            }
        }
    }

    /**
     * 判断目标表是否已经存在，避免对测试库重复执行 CREATE TABLE。
     */
    private boolean tableExists(Connection connection, String tableName) throws SQLException {
        try (ResultSet resultSet = connection.getMetaData().getTables(connection.getCatalog(), null, tableName, null)) {
            return resultSet.next();
        }
    }

    /**
     * 提取 CREATE TABLE 语句中的表名。
     */
    private String tableName(String createTableStatement) {
        String upper = createTableStatement.toUpperCase(Locale.ROOT);
        if (!upper.startsWith("CREATE TABLE ")) {
            return null;
        }
        String tableName = createTableStatement.substring("CREATE TABLE ".length()).trim().split("\\s+")[0];
        return tableName.replace("`", "");
    }

    /**
     * 获取自增主键，确保后续关系表使用真实数据库生成的编号。
     */
    private long generatedId(PreparedStatement statement) throws SQLException {
        try (ResultSet keys = statement.getGeneratedKeys()) {
            assertTrue(keys.next());
            return keys.getLong(1);
        }
    }

    /**
     * 按 UTF-8 读取测试资源，保证中文注释不会因系统编码差异影响 SQL 初始化。
     */
    private String readResource(String path) throws Exception {
        InputStream inputStream = getClass().getClassLoader().getResourceAsStream(path);
        if (inputStream == null) {
            throw new IllegalStateException("测试资源不存在：" + path);
        }
        try (InputStream input = inputStream; ByteArrayOutputStream output = new ByteArrayOutputStream()) {
            byte[] buffer = new byte[1024];
            int length;
            while ((length = input.read(buffer)) != -1) {
                output.write(buffer, 0, length);
            }
            return new String(output.toByteArray(), StandardCharsets.UTF_8);
        }
    }

    /**
     * 移除 SQL 行注释，避免注释中的 DROP DATABASE 被任何初始化流程执行。
     */
    private String stripLineComments(String statement) {
        StringBuilder cleaned = new StringBuilder();
        for (String line : statement.split("\\R")) {
            String trimmed = line.trim();
            if (!trimmed.startsWith("--")) {
                cleaned.append(line).append('\n');
            }
        }
        return cleaned.toString();
    }

    /**
     * 读取必填 JVM 参数，不在异常中输出敏感值。
     */
    private static String requiredProperty(String key) {
        String value = System.getProperty(key);
        if (value == null || value.trim().isEmpty()) {
            throw new IllegalStateException("缺少必填测试参数：" + key);
        }
        return value.trim();
    }

    /**
     * 生成唯一后缀，避免真实测试库重复运行时触发唯一键冲突。
     */
    private String uniqueSuffix() {
        return UUID.randomUUID().toString().replace("-", "").substring(0, 12);
    }
}
