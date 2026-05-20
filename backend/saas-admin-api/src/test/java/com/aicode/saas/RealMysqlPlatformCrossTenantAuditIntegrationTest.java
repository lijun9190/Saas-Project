package com.aicode.saas;

import com.aicode.saas.module.audit.mapper.AuditLogMapper;
import com.aicode.saas.module.audit.model.AuditLog;
import com.aicode.saas.module.billing.mapper.OrderMapper;
import com.aicode.saas.module.billing.model.Order;
import com.aicode.saas.module.tenant.mapper.TenantMapper;
import com.aicode.saas.module.tenant.model.Tenant;
import com.aicode.saas.service.SaasConsoleQueryService;
import org.junit.jupiter.api.Assumptions;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.ObjectProvider;

import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.lang.reflect.InvocationHandler;
import java.lang.reflect.Proxy;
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
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

/**
 * 真实 MySQL 平台跨租户读取审计测试，验证平台查看租户和订单详情时会写入可追溯且脱敏的 audit_log。
 */
class RealMysqlPlatformCrossTenantAuditIntegrationTest {
    private static final String ENABLED_PROPERTY = "saas.mysql.integration.enabled";
    private static final String URL_PROPERTY = "saas.mysql.integration.url";
    private static final String USER_PROPERTY = "saas.mysql.integration.user";
    private static final String PASSWORD_PROPERTY = "saas.mysql.integration.password";

    /**
     * 在真实 MySQL 测试前校验连接参数，避免默认执行时误连正式库或业务库。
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
     * 验证平台查看租户详情会通过真实 MySQL 写入平台审计，并用精确动作、操作者和详情条件读取目标日志。
     */
    @Test
    void shouldWriteMysqlAuditLogWhenPlatformViewsTenantDetail() throws Exception {
        initializeSchema();
        String unique = uniqueSuffix();
        long actorUserId = 910000L + System.nanoTime() % 100000L;
        long neighborTenantId;
        long targetTenantId;

        try (Connection connection = openConnection()) {
            targetTenantId = insertTenant(connection, "平台审计目标企业-" + unique);
            neighborTenantId = insertTenant(connection, "平台审计邻近企业-" + unique);
        }

        SaasConsoleQueryService service = serviceWithMysqlMappers(null);

        service.platformTenantDetail(actorUserId, targetTenantId);

        String expectedDetail = "平台查看租户 " + targetTenantId + " 详情";
        String neighborDetail = "平台查看租户 " + neighborTenantId + " 详情";
        try (Connection connection = openConnection()) {
            AuditRow audit = selectAuditLogByExactDetail(connection, actorUserId,
                    "tenant.detail_viewed", expectedDetail);

            assertNotNull(audit);
            assertEquals(actorUserId, audit.actorUserId);
            assertEquals("tenant.detail_viewed", audit.action);
            assertEquals(expectedDetail, audit.detail);
            assertEquals(0, countAuditLogByExactDetail(connection, actorUserId,
                    "tenant.detail_viewed", neighborDetail));
            assertSensitiveKeywordsAbsent(audit.detail);
        }
    }

    /**
     * 验证平台查看订单详情会通过真实 MySQL 写入平台审计，并能按精确订单号追溯目标订单。
     */
    @Test
    void shouldWriteMysqlAuditLogWhenPlatformViewsOrderDetail() throws Exception {
        initializeSchema();
        String unique = uniqueSuffix();
        long actorUserId = 920000L + System.nanoTime() % 100000L;
        long tenantId;
        String orderNo = "AUDIT-ORDER-" + unique;
        String neighborOrderNo = "AUDIT-ORDER-" + unique + "-NEXT";

        try (Connection connection = openConnection()) {
            tenantId = insertTenant(connection, "平台订单审计企业-" + unique);
            insertOrder(connection, tenantId, orderNo, "professional", "renewal");
            insertOrder(connection, tenantId, neighborOrderNo, "basic", "purchase");
        }

        SaasConsoleQueryService service = serviceWithMysqlMappers(orderNo);

        service.platformOrderDetail(actorUserId, orderNo);

        String expectedDetail = "平台查看订单 " + orderNo + " 详情";
        String neighborDetail = "平台查看订单 " + neighborOrderNo + " 详情";
        try (Connection connection = openConnection()) {
            AuditRow audit = selectAuditLogByExactDetail(connection, actorUserId,
                    "order.detail_viewed", expectedDetail);

            assertNotNull(audit);
            assertEquals(actorUserId, audit.actorUserId);
            assertEquals("order.detail_viewed", audit.action);
            assertEquals(expectedDetail, audit.detail);
            assertEquals(0, countAuditLogByExactDetail(connection, actorUserId,
                    "order.detail_viewed", neighborDetail));
            assertSensitiveKeywordsAbsent(audit.detail);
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
     * 构造只覆盖本测试所需方法的真实 MySQL Mapper，服务层仍走生产审计写入逻辑。
     */
    private SaasConsoleQueryService serviceWithMysqlMappers(String orderNo) {
        TenantMapper tenantMapper = mapperProxy(TenantMapper.class, (proxy, method, args) -> {
            if ("selectById".equals(method.getName())) {
                return selectTenant(Long.valueOf(String.valueOf(args[0])));
            }
            return unsupportedMapperMethod(method.getName());
        });
        OrderMapper orderMapper = mapperProxy(OrderMapper.class, (proxy, method, args) -> {
            if ("selectOne".equals(method.getName())) {
                return selectOrder(orderNo);
            }
            if ("selectList".equals(method.getName())) {
                return new ArrayList<Order>();
            }
            return unsupportedMapperMethod(method.getName());
        });
        AuditLogMapper auditLogMapper = mapperProxy(AuditLogMapper.class, (proxy, method, args) -> {
            if ("insert".equals(method.getName())) {
                insertAuditLog((AuditLog) args[0]);
                return 1;
            }
            if ("selectList".equals(method.getName())) {
                return new ArrayList<AuditLog>();
            }
            return unsupportedMapperMethod(method.getName());
        });
        return new SaasConsoleQueryService(null,
                missingProvider(), provider(tenantMapper), missingProvider(), missingProvider(),
                missingProvider(), missingProvider(), missingProvider(), provider(auditLogMapper),
                orderNo == null ? missingProvider() : provider(orderMapper), missingProvider());
    }

    /**
     * 创建 Mapper 动态代理，避免为了真实库集成测试实现 BaseMapper 的全部方法。
     */
    @SuppressWarnings("unchecked")
    private <T> T mapperProxy(Class<T> mapperType, InvocationHandler handler) {
        return (T) Proxy.newProxyInstance(mapperType.getClassLoader(), new Class[]{mapperType}, handler);
    }

    /**
     * 返回包含目标实例的 ObjectProvider，让服务层以和 Spring 注入一致的方式获取 Mapper。
     */
    @SuppressWarnings("unchecked")
    private <T> ObjectProvider<T> provider(T instance) {
        ObjectProvider<T> provider = mock(ObjectProvider.class);
        when(provider.getIfAvailable()).thenReturn(instance);
        return provider;
    }

    /**
     * 返回空 ObjectProvider，用于让非本测试关注的 Mapper 保持生产代码中的空组件兜底路径。
     */
    @SuppressWarnings("unchecked")
    private <T> ObjectProvider<T> missingProvider() {
        ObjectProvider<T> provider = mock(ObjectProvider.class);
        when(provider.getIfAvailable()).thenReturn(null);
        return provider;
    }

    /**
     * 对未覆盖的 Mapper 方法直接失败，避免测试静默走到未预期的数据库路径。
     */
    private Object unsupportedMapperMethod(String methodName) {
        throw new UnsupportedOperationException("测试未覆盖 Mapper 方法：" + methodName);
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
     * 插入真实租户，作为平台跨租户详情读取的目标数据。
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
     * 插入真实订单，作为平台订单详情读取和审计追溯的目标数据。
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
     * 按主键从真实租户表读取模型，验证服务层详情查询不是静态演示数据。
     */
    private Tenant selectTenant(Long tenantId) throws SQLException {
        try (Connection connection = openConnection();
             PreparedStatement statement = connection.prepareStatement(
                     "SELECT id, name FROM tenant WHERE id = ?")) {
            statement.setLong(1, tenantId);
            try (ResultSet resultSet = statement.executeQuery()) {
                if (!resultSet.next()) {
                    return null;
                }
                return new Tenant(resultSet.getLong("id"), resultSet.getString("name"));
            }
        }
    }

    /**
     * 按订单号从真实订单表精确读取模型，避免用字符串包含模拟订单追溯。
     */
    private Order selectOrder(String orderNo) throws SQLException {
        try (Connection connection = openConnection();
             PreparedStatement statement = connection.prepareStatement(
                     "SELECT id, tenant_id, order_no, plan_code, order_type, channel, amount_cent FROM billing_order WHERE order_no = ?")) {
            statement.setString(1, orderNo);
            try (ResultSet resultSet = statement.executeQuery()) {
                if (!resultSet.next()) {
                    return null;
                }
                return new Order(resultSet.getLong("id"), resultSet.getLong("tenant_id"),
                        resultSet.getString("order_no"), resultSet.getString("plan_code"),
                        resultSet.getString("order_type"), resultSet.getString("channel"),
                        resultSet.getInt("amount_cent"));
            }
        }
    }

    /**
     * 将服务层生成的审计模型真实写入 audit_log，覆盖平台读取审计的落库路径。
     */
    private void insertAuditLog(AuditLog auditLog) throws SQLException {
        try (Connection connection = openConnection();
             PreparedStatement statement = connection.prepareStatement(
                     "INSERT INTO audit_log (tenant_id, actor_user_id, action, detail) VALUES (?, ?, ?, ?)")) {
            if (auditLog.getTenantId() == null) {
                statement.setNull(1, java.sql.Types.BIGINT);
            } else {
                statement.setLong(1, auditLog.getTenantId());
            }
            if (auditLog.getActorUserId() == null) {
                statement.setNull(2, java.sql.Types.BIGINT);
            } else {
                statement.setLong(2, auditLog.getActorUserId());
            }
            statement.setString(3, auditLog.getAction());
            statement.setString(4, auditLog.getDetail());
            statement.executeUpdate();
        }
    }

    /**
     * 使用动作、操作者和完整详情精确查询审计日志，避免 tenantId=88 误命中 889 这类字符串包含问题。
     */
    private AuditRow selectAuditLogByExactDetail(Connection connection, long actorUserId, String action, String detail)
            throws SQLException {
        try (PreparedStatement statement = connection.prepareStatement(
                "SELECT id, tenant_id, actor_user_id, action, detail FROM audit_log WHERE actor_user_id = ? AND action = ? AND detail = ? ORDER BY id DESC LIMIT 1")) {
            statement.setLong(1, actorUserId);
            statement.setString(2, action);
            statement.setString(3, detail);
            try (ResultSet resultSet = statement.executeQuery()) {
                if (!resultSet.next()) {
                    return null;
                }
                return new AuditRow(resultSet.getLong("id"),
                        resultSet.getObject("tenant_id") == null ? null : resultSet.getLong("tenant_id"),
                        resultSet.getLong("actor_user_id"),
                        resultSet.getString("action"),
                        resultSet.getString("detail"));
            }
        }
    }

    /**
     * 使用完整详情统计审计日志，确认相邻租户或订单编号不会被误匹配。
     */
    private int countAuditLogByExactDetail(Connection connection, long actorUserId, String action, String detail)
            throws SQLException {
        try (PreparedStatement statement = connection.prepareStatement(
                "SELECT COUNT(*) FROM audit_log WHERE actor_user_id = ? AND action = ? AND detail = ?")) {
            statement.setLong(1, actorUserId);
            statement.setString(2, action);
            statement.setString(3, detail);
            try (ResultSet resultSet = statement.executeQuery()) {
                resultSet.next();
                return resultSet.getInt(1);
            }
        }
    }

    /**
     * 检查审计摘要不包含敏感关键词，避免把密码、Token、密钥、证书或支付流水写入审计详情。
     */
    private void assertSensitiveKeywordsAbsent(String detail) {
        String lowerDetail = detail.toLowerCase(Locale.ROOT);
        for (String keyword : new String[]{"password", "token", "secret", "key", "certificate", "trade_no",
                "密码", "令牌", "密钥", "私钥", "证书", "支付流水"}) {
            assertFalse(lowerDetail.contains(keyword.toLowerCase(Locale.ROOT)));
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
            if (!keys.next()) {
                throw new SQLException("未返回自增主键");
            }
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

    /**
     * 审计日志查询结果，只保留断言所需的结构化字段。
     */
    private static class AuditRow {
        private final Long id;
        private final Long tenantId;
        private final Long actorUserId;
        private final String action;
        private final String detail;

        /**
         * 创建审计查询行，避免测试断言依赖 ResultSet 生命周期。
         */
        AuditRow(Long id, Long tenantId, Long actorUserId, String action, String detail) {
            this.id = id;
            this.tenantId = tenantId;
            this.actorUserId = actorUserId;
            this.action = action;
            this.detail = detail;
        }
    }
}
