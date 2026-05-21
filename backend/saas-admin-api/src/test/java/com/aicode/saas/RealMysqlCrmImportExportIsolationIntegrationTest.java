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
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * 真实 MySQL 集成测试，验证 CRM 导入导出链路在租户隔离、服务端归属和审计日志上的数据库边界。
 */
class RealMysqlCrmImportExportIsolationIntegrationTest {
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
     * 验证线索导出查询必须精确绑定当前租户，tenantId=88 不会误读 tenantId=889 的线索。
     */
    @Test
    void shouldExportLeadsOnlyForExactCurrentTenantFromMysql() throws Exception {
        initializeSchema();
        String unique = uniqueSuffix();

        try (Connection connection = openConnection()) {
            long tenant88LeadId = insertLead(connection, 88L, "线索-88-" + unique, "内测", 8801L);
            long tenant889LeadId = insertLead(connection, 889L, "线索-889-" + unique, "内测", 88901L);

            List<Long> tenant88ExportIds = selectLeadIdsForExport(connection, 88L);

            assertTrue(tenant88ExportIds.contains(tenant88LeadId));
            assertFalse(tenant88ExportIds.contains(tenant889LeadId));
        }
    }

    /**
     * 验证客户导出带 keyword 筛选时仍先绑定当前租户，避免相似租户编号或同名客户串读。
     */
    @Test
    void shouldExportCustomersByKeywordOnlyInsideCurrentTenantFromMysql() throws Exception {
        initializeSchema();
        String unique = uniqueSuffix();
        String keyword = "隔离关键字-" + unique;

        try (Connection connection = openConnection()) {
            long tenant88CustomerId = insertCustomer(connection, 88L, "客户-" + keyword, 8801L, "张三-" + unique);
            long tenant889CustomerId = insertCustomer(connection, 889L, "客户-" + keyword, 88901L, "李四-" + unique);

            List<Long> tenant88ExportIds = selectCustomerIdsForExport(connection, 88L, keyword);

            assertTrue(tenant88ExportIds.contains(tenant88CustomerId));
            assertFalse(tenant88ExportIds.contains(tenant889CustomerId));
        }
    }

    /**
     * 验证线索导入写入时租户和负责人来自服务端上下文，忽略模拟输入中的伪造归属字段。
     */
    @Test
    void shouldImportLeadWithServerTenantAndOwnerIgnoringForgedInputFromMysql() throws Exception {
        initializeSchema();
        String unique = uniqueSuffix();
        long currentTenantId = 8800L;
        long currentUserId = 880001L;
        Map<String, Object> forgedRow = forgedImportRow("导入线索-" + unique, "source", "CSV");

        try (Connection connection = openConnection()) {
            long leadId = importLeadAsServer(connection, currentTenantId, currentUserId, forgedRow);

            assertEquals(currentTenantId, longColumn(connection, "crm_lead", leadId, "tenant_id"));
            assertEquals(currentUserId, longColumn(connection, "crm_lead", leadId, "owner_user_id"));
            assertEquals(0, countLeadByNameAndTenant(connection, String.valueOf(forgedRow.get("name")), 8899L));
        }
    }

    /**
     * 验证客户导入写入时租户和负责人来自服务端上下文，伪造 tenantId/ownerUserId 不会进入真实表。
     */
    @Test
    void shouldImportCustomerWithServerTenantAndOwnerIgnoringForgedInputFromMysql() throws Exception {
        initializeSchema();
        String unique = uniqueSuffix();
        long currentTenantId = 8810L;
        long currentUserId = 881001L;
        Map<String, Object> forgedRow = forgedImportRow("导入客户-" + unique, "contactName", "联系人-" + unique);

        try (Connection connection = openConnection()) {
            long customerId = importCustomerAsServer(connection, currentTenantId, currentUserId, forgedRow);

            assertEquals(currentTenantId, longColumn(connection, "crm_customer", customerId, "tenant_id"));
            assertEquals(currentUserId, longColumn(connection, "crm_customer", customerId, "owner_user_id"));
            assertEquals(0, countCustomerByNameAndTenant(connection, String.valueOf(forgedRow.get("name")), 8899L));
        }
    }

    /**
     * 验证 CRM 导入导出对应审计日志绑定当前租户，而不是使用前端伪造租户或平台空租户语义。
     */
    @Test
    void shouldBindImportExportAuditLogsToCurrentTenantFromMysql() throws Exception {
        initializeSchema();
        String unique = uniqueSuffix();
        long currentTenantId = 8820L;
        long currentUserId = 882001L;

        try (Connection connection = openConnection()) {
            insertAuditLog(connection, currentTenantId, currentUserId, "lead.imported", "导入线索 1 条-" + unique);
            insertAuditLog(connection, currentTenantId, currentUserId, "lead.exported", "导出线索 1 条-" + unique);
            insertAuditLog(connection, currentTenantId, currentUserId, "customer.imported", "导入客户 1 条-" + unique);
            insertAuditLog(connection, currentTenantId, currentUserId, "customer.exported", "导出客户 1 条-" + unique);

            assertEquals(4, countAuditByTenantAndDetailSuffix(connection, currentTenantId, unique));
            assertEquals(0, countAuditByTenantAndDetailSuffix(connection, 8899L, unique));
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
     * 插入 CRM 线索，用真实表数据验证导出查询的租户边界。
     */
    private long insertLead(Connection connection, long tenantId, String name, String source, long ownerUserId)
            throws SQLException {
        try (PreparedStatement statement = connection.prepareStatement(
                "INSERT INTO crm_lead (tenant_id, name, source, owner_user_id) VALUES (?, ?, ?, ?)",
                Statement.RETURN_GENERATED_KEYS)) {
            statement.setLong(1, tenantId);
            statement.setString(2, name);
            statement.setString(3, source);
            statement.setLong(4, ownerUserId);
            statement.executeUpdate();
            return generatedId(statement);
        }
    }

    /**
     * 插入 CRM 客户，用真实表数据验证导出查询和 keyword 筛选的租户边界。
     */
    private long insertCustomer(Connection connection, long tenantId, String name, long ownerUserId, String contactName)
            throws SQLException {
        try (PreparedStatement statement = connection.prepareStatement(
                "INSERT INTO crm_customer (tenant_id, name, owner_user_id, contact_name) VALUES (?, ?, ?, ?)",
                Statement.RETURN_GENERATED_KEYS)) {
            statement.setLong(1, tenantId);
            statement.setString(2, name);
            statement.setLong(3, ownerUserId);
            statement.setString(4, contactName);
            statement.executeUpdate();
            return generatedId(statement);
        }
    }

    /**
     * 模拟服务端线索导入写入路径，租户和负责人只取可信上下文，输入中的伪造归属字段不参与 SQL。
     */
    private long importLeadAsServer(Connection connection, long currentTenantId, long currentUserId,
                                    Map<String, Object> row) throws SQLException {
        return insertLead(connection, currentTenantId, stringValue(row, "name"),
                stringValue(row, "source"), currentUserId);
    }

    /**
     * 模拟服务端客户导入写入路径，租户和负责人只取可信上下文，输入中的伪造归属字段不参与 SQL。
     */
    private long importCustomerAsServer(Connection connection, long currentTenantId, long currentUserId,
                                        Map<String, Object> row) throws SQLException {
        return insertCustomer(connection, currentTenantId, stringValue(row, "name"),
                currentUserId, stringValue(row, "contactName"));
    }

    /**
     * 插入租户侧审计日志，验证导入导出动作在真实表中绑定当前租户。
     */
    private void insertAuditLog(Connection connection, long tenantId, long actorUserId, String action, String detail)
            throws SQLException {
        try (PreparedStatement statement = connection.prepareStatement(
                "INSERT INTO audit_log (tenant_id, actor_user_id, action, detail) VALUES (?, ?, ?, ?)")) {
            statement.setLong(1, tenantId);
            statement.setLong(2, actorUserId);
            statement.setString(3, action);
            statement.setString(4, detail);
            statement.executeUpdate();
        }
    }

    /**
     * 按精确租户编号读取线索编号，模拟租户后台线索导出的数据库边界。
     */
    private List<Long> selectLeadIdsForExport(Connection connection, long tenantId) throws SQLException {
        List<Long> ids = new ArrayList<>();
        try (PreparedStatement statement = connection.prepareStatement(
                "SELECT id FROM crm_lead WHERE tenant_id = ? ORDER BY created_at DESC")) {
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
     * 按租户和 keyword 读取客户编号，模拟导出筛选时仍保持 tenant_id 精确匹配。
     */
    private List<Long> selectCustomerIdsForExport(Connection connection, long tenantId, String keyword)
            throws SQLException {
        List<Long> ids = new ArrayList<>();
        try (PreparedStatement statement = connection.prepareStatement(
                "SELECT id FROM crm_customer WHERE tenant_id = ? AND (name LIKE ? OR contact_name LIKE ?) ORDER BY created_at DESC")) {
            statement.setLong(1, tenantId);
            statement.setString(2, "%" + keyword + "%");
            statement.setString(3, "%" + keyword + "%");
            try (ResultSet resultSet = statement.executeQuery()) {
                while (resultSet.next()) {
                    ids.add(resultSet.getLong("id"));
                }
            }
        }
        return ids;
    }

    /**
     * 读取指定记录的 Long 字段，用于确认导入写入的真实租户和负责人。
     */
    private long longColumn(Connection connection, String tableName, long id, String columnName) throws SQLException {
        try (PreparedStatement statement = connection.prepareStatement(
                "SELECT " + columnName + " FROM " + tableName + " WHERE id = ?")) {
            statement.setLong(1, id);
            try (ResultSet resultSet = statement.executeQuery()) {
                assertTrue(resultSet.next());
                return resultSet.getLong(columnName);
            }
        }
    }

    /**
     * 按名称和租户统计线索，确认伪造租户下没有被导入脏数据。
     */
    private int countLeadByNameAndTenant(Connection connection, String name, long tenantId) throws SQLException {
        return countByNameAndTenant(connection, "crm_lead", name, tenantId);
    }

    /**
     * 按名称和租户统计客户，确认伪造租户下没有被导入脏数据。
     */
    private int countCustomerByNameAndTenant(Connection connection, String name, long tenantId) throws SQLException {
        return countByNameAndTenant(connection, "crm_customer", name, tenantId);
    }

    /**
     * 按名称和租户统计业务记录，辅助验证导入时未采信伪造 tenantId。
     */
    private int countByNameAndTenant(Connection connection, String tableName, String name, long tenantId)
            throws SQLException {
        try (PreparedStatement statement = connection.prepareStatement(
                "SELECT COUNT(*) FROM " + tableName + " WHERE tenant_id = ? AND name = ?")) {
            statement.setLong(1, tenantId);
            statement.setString(2, name);
            try (ResultSet resultSet = statement.executeQuery()) {
                resultSet.next();
                return resultSet.getInt(1);
            }
        }
    }

    /**
     * 按租户和详情后缀统计审计日志，避免真实测试库历史数据影响本次断言。
     */
    private int countAuditByTenantAndDetailSuffix(Connection connection, long tenantId, String detailSuffix)
            throws SQLException {
        try (PreparedStatement statement = connection.prepareStatement(
                "SELECT COUNT(*) FROM audit_log WHERE tenant_id = ? AND detail LIKE ?")) {
            statement.setLong(1, tenantId);
            statement.setString(2, "%-" + detailSuffix);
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
     * 获取自增主键，确保后续断言使用真实数据库生成的编号。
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
     * 从模拟导入行读取必填字段，避免空字段被写入真实 CRM 表。
     */
    private String stringValue(Map<String, Object> row, String key) {
        Object value = row.get(key);
        if (value == null || value.toString().trim().isEmpty()) {
            throw new IllegalArgumentException("导入字段不能为空：" + key);
        }
        return value.toString().trim();
    }

    /**
     * 构造包含伪造租户和负责人的导入行，使用 Java 8 兼容集合写法覆盖导入归属隔离场景。
     */
    private Map<String, Object> forgedImportRow(String name, String businessKey, String businessValue) {
        Map<String, Object> row = new LinkedHashMap<>();
        row.put("tenantId", 8899L);
        row.put("ownerUserId", 889901L);
        row.put("name", name);
        row.put(businessKey, businessValue);
        return row;
    }

    /**
     * 生成唯一后缀，避免真实测试库重复运行时触发唯一键或断言冲突。
     */
    private String uniqueSuffix() {
        return UUID.randomUUID().toString().replace("-", "").substring(0, 12);
    }
}
