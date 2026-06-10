package com.aicode.saas;

import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * 真实 MySQL 成员隔离集成测试，显式启用后验证 tenant_member 的租户边界和唯一约束。
 */
class RealMysqlMemberIsolationIntegrationTest {
    /**
     * 在真实 MySQL 测试前校验连接参数，避免默认运行时误连业务库。
     */
    @BeforeAll
    static void requireExplicitTestDatabase() {
        RealMysqlIntegrationSupport.requireExplicitTestDatabase();
    }

    /**
     * 验证成员列表必须使用 tenant_id 精确匹配，tenantId=88 不会误读 tenantId=889 的成员。
     */
    @Test
    void shouldReadOnlyExactTenantMembersFromMysql() throws Exception {
        initializeSchema();
        String unique = uniqueSuffix();

        try (Connection connection = openConnection()) {
            long tenant88UserId = insertUser(connection, "租户88成员-" + unique,
                    "member-88-" + unique + "@example.test");
            long tenant889UserId = insertUser(connection, "租户889成员-" + unique,
                    "member-889-" + unique + "@example.test");
            long tenant88MemberId = insertTenantMember(connection, 88L, tenant88UserId, "admin", "active");
            long tenant889MemberId = insertTenantMember(connection, 889L, tenant889UserId, "admin", "active");

            List<Long> tenant88MemberIds = selectMemberIdsByTenant(connection, 88L);

            assertTrue(tenant88MemberIds.contains(tenant88MemberId));
            assertFalse(tenant88MemberIds.contains(tenant889MemberId));
        }
    }

    /**
     * 验证成员状态和角色更新必须同时限定租户和成员编号，避免当前租户操作影响其他租户。
     */
    @Test
    void shouldUpdateMemberStatusAndRoleOnlyInsideCurrentTenantFromMysql() throws Exception {
        initializeSchema();
        String unique = uniqueSuffix();

        try (Connection connection = openConnection()) {
            long tenant1UserId = insertUser(connection, "租户9001成员-" + unique,
                    "member-9001-" + unique + "@example.test");
            long tenant2UserId = insertUser(connection, "租户9002成员-" + unique,
                    "member-9002-" + unique + "@example.test");
            long tenant1MemberId = insertTenantMember(connection, 9001L, tenant1UserId, "member", "active");
            long tenant2MemberId = insertTenantMember(connection, 9002L, tenant2UserId, "member", "active");

            int crossTenantStatusRows = updateMemberStatus(connection, 9001L, tenant2MemberId, "disabled");
            int currentTenantStatusRows = updateMemberStatus(connection, 9001L, tenant1MemberId, "disabled");
            int crossTenantRoleRows = updateMemberRole(connection, 9001L, tenant2MemberId, "admin");
            int currentTenantRoleRows = updateMemberRole(connection, 9001L, tenant1MemberId, "admin");

            assertEquals(0, crossTenantStatusRows);
            assertEquals(1, currentTenantStatusRows);
            assertEquals(0, crossTenantRoleRows);
            assertEquals(1, currentTenantRoleRows);
            assertMemberState(connection, tenant1MemberId, "disabled", "admin");
            assertMemberState(connection, tenant2MemberId, "active", "member");
        }
    }

    /**
     * 验证 uk_tenant_user 允许同一用户加入不同租户，但拒绝同一租户重复成员关系。
     */
    @Test
    void shouldAllowSameUserAcrossTenantsAndRejectDuplicateMemberInSameTenantFromMysql() throws Exception {
        initializeSchema();
        String unique = uniqueSuffix();

        try (Connection connection = openConnection()) {
            long userId = insertUser(connection, "跨租户成员-" + unique,
                    "shared-member-" + unique + "@example.test");
            insertTenantMember(connection, 9101L, userId, "member", "active");
            insertTenantMember(connection, 9102L, userId, "member", "active");

            SQLException error = assertThrows(SQLException.class,
                    () -> insertTenantMember(connection, 9101L, userId, "admin", "active"));
            assertTrue(error.getMessage().toLowerCase(Locale.ROOT).contains("duplicate")
                    || "23000".equals(error.getSQLState()));

            assertEquals(1, countMembersByTenantAndUser(connection, 9101L, userId));
            assertEquals(1, countMembersByTenantAndUser(connection, 9102L, userId));
        }
    }

    /**
     * 验证同一 owner 的并发转移会被行锁串行化，最多一个请求能在操作者仍是 owner 时完成。
     */
    @Test
    void shouldSerializeConcurrentOwnerTransfersAndKeepActiveOwnerFromMysql() throws Exception {
        initializeSchema();
        String unique = uniqueSuffix();
        long tenantId = Math.abs(UUID.randomUUID().getMostSignificantBits() % 100000000L) + 100000L;
        long actorUserId;
        long firstTargetMemberId;
        long secondTargetMemberId;
        try (Connection connection = openConnection()) {
            actorUserId = insertUser(connection, "并发转移owner-" + unique,
                    "owner-transfer-" + unique + "@example.test");
            long firstTargetUserId = insertUser(connection, "目标成员A-" + unique,
                    "owner-target-a-" + unique + "@example.test");
            long secondTargetUserId = insertUser(connection, "目标成员B-" + unique,
                    "owner-target-b-" + unique + "@example.test");
            insertTenantMember(connection, tenantId, actorUserId, "owner", "active");
            firstTargetMemberId = insertTenantMember(connection, tenantId, firstTargetUserId, "admin", "active");
            secondTargetMemberId = insertTenantMember(connection, tenantId, secondTargetUserId, "admin", "active");
        }

        ExecutorService executor = Executors.newFixedThreadPool(2);
        CountDownLatch start = new CountDownLatch(1);
        try {
            Future<Boolean> first = executor.submit(() -> {
                start.await();
                return transferOwnerInTransaction(tenantId, actorUserId, firstTargetMemberId);
            });
            Future<Boolean> second = executor.submit(() -> {
                start.await();
                return transferOwnerInTransaction(tenantId, actorUserId, secondTargetMemberId);
            });
            start.countDown();

            int successCount = (first.get() ? 1 : 0) + (second.get() ? 1 : 0);
            assertEquals(1, successCount);
            try (Connection connection = openConnection()) {
                assertEquals(1, countActiveOwners(connection, tenantId));
            }
        } finally {
            executor.shutdownNow();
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
     * 读取 schema.sql 中的 CREATE TABLE 语句，跳过建库、选库和注释里的危险重建语句。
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
     * 打开测试库连接，凭据统一由真实 MySQL 测试支持工具读取，避免在测试输出中泄露敏感信息。
     */
    private Connection openConnection() throws SQLException {
        return RealMysqlIntegrationSupport.openConnection();
    }

    /**
     * 插入真实用户账号，为 tenant_member 关系提供唯一 user_id。
     */
    private long insertUser(Connection connection, String name, String email) throws SQLException {
        try (PreparedStatement statement = connection.prepareStatement(
                "INSERT INTO sys_user (name, email, password_hash, user_type, role_code, status) VALUES (?, ?, ?, 'tenant', 'member', 'active')",
                Statement.RETURN_GENERATED_KEYS)) {
            statement.setString(1, name);
            statement.setString(2, email);
            statement.setString(3, "hash-" + uniqueSuffix());
            statement.executeUpdate();
            return generatedId(statement);
        }
    }

    /**
     * 插入租户成员关系，用真实唯一键验证租户内成员去重。
     */
    private long insertTenantMember(Connection connection, long tenantId, long userId, String roleCode, String status)
            throws SQLException {
        try (PreparedStatement statement = connection.prepareStatement(
                "INSERT INTO tenant_member (tenant_id, user_id, role_code, status) VALUES (?, ?, ?, ?)",
                Statement.RETURN_GENERATED_KEYS)) {
            statement.setLong(1, tenantId);
            statement.setLong(2, userId);
            statement.setString(3, roleCode);
            statement.setString(4, status);
            statement.executeUpdate();
            return generatedId(statement);
        }
    }

    /**
     * 按租户精确读取成员编号，模拟租户后台成员列表的数据边界。
     */
    private List<Long> selectMemberIdsByTenant(Connection connection, long tenantId) throws SQLException {
        List<Long> ids = new ArrayList<>();
        try (PreparedStatement statement = connection.prepareStatement(
                "SELECT id FROM tenant_member WHERE tenant_id = ?")) {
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
     * 按租户和成员编号更新成员状态，返回受影响行数用于验证跨租户更新被拦截。
     */
    private int updateMemberStatus(Connection connection, long tenantId, long memberId, String status) throws SQLException {
        try (PreparedStatement statement = connection.prepareStatement(
                "UPDATE tenant_member SET status = ? WHERE tenant_id = ? AND id = ?")) {
            statement.setString(1, status);
            statement.setLong(2, tenantId);
            statement.setLong(3, memberId);
            return statement.executeUpdate();
        }
    }

    /**
     * 按租户和成员编号更新成员角色，确保角色调整不会越权修改其他租户成员。
     */
    private int updateMemberRole(Connection connection, long tenantId, long memberId, String roleCode) throws SQLException {
        try (PreparedStatement statement = connection.prepareStatement(
                "UPDATE tenant_member SET role_code = ? WHERE tenant_id = ? AND id = ?")) {
            statement.setString(1, roleCode);
            statement.setLong(2, tenantId);
            statement.setLong(3, memberId);
            return statement.executeUpdate();
        }
    }

    /**
     * 断言成员当前状态和角色，验证越权更新没有留下副作用。
     */
    private void assertMemberState(Connection connection, long memberId, String status, String roleCode) throws SQLException {
        try (PreparedStatement statement = connection.prepareStatement(
                "SELECT status, role_code FROM tenant_member WHERE id = ?")) {
            statement.setLong(1, memberId);
            try (ResultSet resultSet = statement.executeQuery()) {
                assertTrue(resultSet.next());
                assertEquals(status, resultSet.getString("status"));
                assertEquals(roleCode, resultSet.getString("role_code"));
            }
        }
    }

    /**
     * 统计指定租户和用户的成员关系数量，用于验证唯一键拒绝租户内重复成员。
     */
    private int countMembersByTenantAndUser(Connection connection, long tenantId, long userId) throws SQLException {
        try (PreparedStatement statement = connection.prepareStatement(
                "SELECT COUNT(*) FROM tenant_member WHERE tenant_id = ? AND user_id = ?")) {
            statement.setLong(1, tenantId);
            statement.setLong(2, userId);
            try (ResultSet resultSet = statement.executeQuery()) {
                resultSet.next();
                return resultSet.getInt(1);
            }
        }
    }

    /**
     * 在独立事务中锁定启用 owner 并执行转移，锁后再次确认操作者身份避免陈旧授权。
     */
    private boolean transferOwnerInTransaction(long tenantId, long actorUserId, long targetMemberId) throws Exception {
        try (Connection connection = openConnection()) {
            connection.setAutoCommit(false);
            try {
                boolean actorIsOwner = false;
                try (PreparedStatement statement = connection.prepareStatement(
                        "SELECT user_id FROM tenant_member WHERE tenant_id = ? AND role_code = 'owner' "
                                + "AND status = 'active' ORDER BY id FOR UPDATE")) {
                    statement.setLong(1, tenantId);
                    try (ResultSet resultSet = statement.executeQuery()) {
                        while (resultSet.next()) {
                            if (resultSet.getLong("user_id") == actorUserId) {
                                actorIsOwner = true;
                            }
                        }
                    }
                }
                if (!actorIsOwner) {
                    connection.rollback();
                    return false;
                }
                updateMemberRole(connection, tenantId, targetMemberId, "owner");
                try (PreparedStatement statement = connection.prepareStatement(
                        "UPDATE tenant_member SET role_code = 'admin' "
                                + "WHERE tenant_id = ? AND user_id = ? AND role_code = 'owner' AND status = 'active'")) {
                    statement.setLong(1, tenantId);
                    statement.setLong(2, actorUserId);
                    if (statement.executeUpdate() != 1) {
                        connection.rollback();
                        return false;
                    }
                }
                connection.commit();
                return true;
            } catch (Exception ex) {
                connection.rollback();
                throw ex;
            }
        }
    }

    /**
     * 统计租户启用 owner 数量，验证并发转移后仍保留明确唯一的 owner。
     */
    private int countActiveOwners(Connection connection, long tenantId) throws SQLException {
        try (PreparedStatement statement = connection.prepareStatement(
                "SELECT COUNT(*) FROM tenant_member "
                        + "WHERE tenant_id = ? AND role_code = 'owner' AND status = 'active'")) {
            statement.setLong(1, tenantId);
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
     * 获取真实数据库生成的自增主键，后续断言依赖该编号定位成员。
     */
    private long generatedId(PreparedStatement statement) throws SQLException {
        try (ResultSet keys = statement.getGeneratedKeys()) {
            assertTrue(keys.next());
            return keys.getLong(1);
        }
    }

    /**
     * 按 UTF-8 读取测试资源，保证 SQL 初始化与中文注释不受系统编码影响。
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
     * 生成唯一后缀，避免真实测试库重复运行时触发唯一键冲突。
     */
    private String uniqueSuffix() {
        return UUID.randomUUID().toString().replace("-", "").substring(0, 12);
    }
}
