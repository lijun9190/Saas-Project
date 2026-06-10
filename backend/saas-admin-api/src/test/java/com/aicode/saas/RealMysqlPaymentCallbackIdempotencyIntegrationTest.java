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
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * 真实 MySQL 支付回调幂等集成测试，验证订单、订阅和回调留痕在真实约束下保持租户边界和终态安全。
 */
class RealMysqlPaymentCallbackIdempotencyIntegrationTest {
    private static final String ENABLED_PROPERTY = "saas.mysql.integration.enabled";
    private static final String URL_PROPERTY = "saas.mysql.integration.url";
    private static final String USER_PROPERTY = "saas.mysql.integration.user";
    private static final String PASSWORD_PROPERTY = "saas.mysql.integration.password";
    private static final String ALLOW_DEFAULT_DATABASE_PROPERTY = "saas.mysql.integration.allow-default-database";

    /**
     * 真实 MySQL 测试必须显式启用，并限制为测试库，避免误连正式业务库。
     */
    @BeforeAll
    static void requireExplicitTestDatabase() {
        Assumptions.assumeTrue(Boolean.parseBoolean(System.getProperty(ENABLED_PROPERTY)),
                "真实 MySQL 集成测试默认跳过，请显式设置 -D" + ENABLED_PROPERTY + "=true");
        String url = requiredProperty(URL_PROPERTY);
        String lowerUrl = url.toLowerCase(Locale.ROOT);
        boolean explicitlyAllowedDefaultDatabase = Boolean.parseBoolean(System.getProperty(ALLOW_DEFAULT_DATABASE_PROPERTY));
        Assumptions.assumeTrue(lowerUrl.contains("test") || lowerUrl.contains("integration") || explicitlyAllowedDefaultDatabase,
                "真实 MySQL 集成测试只允许连接测试库；如 application-prod.yml 已确认是测试库，请显式设置 -D"
                        + ALLOW_DEFAULT_DATABASE_PROPERTY + "=true");
        Assumptions.assumeFalse(lowerUrl.matches(".*[/]saas_project([?].*)?$") && !explicitlyAllowedDefaultDatabase,
                "真实 MySQL 集成测试不能直接连接默认业务库 saas_project，除非显式确认该库为测试库");
    }

    /**
     * 验证同一支付流水重复成功回调只会保留一条当前 active 订阅，不会因重复回调制造权益冲突。
     */
    @Test
    void shouldKeepSingleActiveSubscriptionWhenPaidCallbackArrivesTwice() throws Exception {
        initializeSchema();
        String unique = uniqueSuffix();

        try (Connection connection = openConnection()) {
            long tenantId = nextTenantId();
            String orderNo = "PAY-IDEMPOTENT-" + unique;
            String providerTradeNo = "wx-idempotent-" + unique;
            insertOrder(connection, tenantId, orderNo, "professional", "wechat", "pending", null, null);

            processPaidCallback(connection, orderNo, providerTradeNo);
            processPaidCallback(connection, orderNo, providerTradeNo);

            assertEquals("paid", selectString(connection, "billing_order", "status", "order_no", orderNo));
            assertEquals(providerTradeNo, selectString(connection, "billing_order", "provider_trade_no", "order_no", orderNo));
            assertEquals(1, countActiveSubscriptions(connection, tenantId));
            assertEquals(1, countPaymentCallbacks(connection, orderNo));
            assertEquals(1, countPaymentCallbacksByResult(connection, orderNo, "state_changed"));
            assertEquals(0, countPaymentCallbacksByResult(connection, orderNo, "idempotent_ignored"));
        }
    }

    /**
     * 验证同一可信支付回调并发到达时，数据库唯一键和订单条件更新只允许一次订阅续期。
     */
    @Test
    void shouldProcessConcurrentPaidCallbackOnlyOnce() throws Exception {
        initializeSchema();
        String unique = uniqueSuffix();
        long tenantId = nextTenantId();
        String orderNo = "PAY-CONCURRENT-" + unique;
        String providerTradeNo = "wx-concurrent-" + unique;
        try (Connection connection = openConnection()) {
            insertOrder(connection, tenantId, orderNo, "professional", "wechat", "pending", null, null);
        }

        ExecutorService executor = Executors.newFixedThreadPool(2);
        CountDownLatch start = new CountDownLatch(1);
        try {
            Future<Boolean> first = executor.submit(() -> {
                start.await();
                return processPaidCallbackTransactionally(orderNo, providerTradeNo);
            });
            Future<Boolean> second = executor.submit(() -> {
                start.await();
                return processPaidCallbackTransactionally(orderNo, providerTradeNo);
            });
            start.countDown();

            assertTrue(first.get() ^ second.get());
            try (Connection connection = openConnection()) {
                assertEquals("paid", selectString(connection, "billing_order", "status", "order_no", orderNo));
                assertEquals(1, countActiveSubscriptions(connection, tenantId));
                assertEquals(1, countPaymentCallbacks(connection, orderNo));
            }
        } finally {
            executor.shutdownNow();
        }
    }

    /**
     * 验证回调记录的 tenant_id 来自订单真实租户，不能被外部伪造租户编号污染到其他企业。
     */
    @Test
    void shouldBindPaymentCallbackTenantIdFromOrderInsteadOfForgedTenantId() throws Exception {
        initializeSchema();
        String unique = uniqueSuffix();

        try (Connection connection = openConnection()) {
            long orderTenantId = nextTenantId();
            long forgedTenantId = orderTenantId + 90000;
            String orderNo = "PAY-TENANT-" + unique;
            insertOrder(connection, orderTenantId, orderNo, "professional", "wechat", "pending", null, null);

            processPaidCallback(connection, orderNo, "wx-tenant-" + unique, forgedTenantId);

            assertEquals(1, countPaymentCallbacksByTenant(connection, orderNo, orderTenantId));
            assertEquals(0, countPaymentCallbacksByTenant(connection, orderNo, forgedTenantId));
        }
    }

    /**
     * 验证订单进入 paid 终态后，后续失败回调只记录拒绝结果，不会把订单回退为 failed。
     */
    @Test
    void shouldRejectFailedCallbackAfterOrderAlreadyPaid() throws Exception {
        initializeSchema();
        String unique = uniqueSuffix();

        try (Connection connection = openConnection()) {
            long tenantId = nextTenantId();
            String orderNo = "PAY-TERMINAL-" + unique;
            String paidTradeNo = "wx-paid-" + unique;
            insertOrder(connection, tenantId, orderNo, "professional", "wechat", "pending", null, null);

            processPaidCallback(connection, orderNo, paidTradeNo);
            processFailedCallback(connection, orderNo, "wx-failed-" + unique, "支付超时");

            assertEquals("paid", selectString(connection, "billing_order", "status", "order_no", orderNo));
            assertEquals(paidTradeNo, selectString(connection, "billing_order", "provider_trade_no", "order_no", orderNo));
            assertEquals(1, countActiveSubscriptions(connection, tenantId));
            assertEquals(1, countPaymentCallbacksByResult(connection, orderNo, "rejected_paid_terminal"));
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
            ensurePaymentCallbackSchema(connection);
        }
    }

    /**
     * 对已存在的旧版支付回调表做非破坏性补列，保证真实测试库能验证新增对账字段。
     */
    private void ensurePaymentCallbackSchema(Connection connection) throws SQLException {
        if (!tableExists(connection, "billing_payment_callback")) {
            return;
        }
        if (!columnExists(connection, "billing_payment_callback", "callback_key")) {
            executeSchemaPatch(connection,
                    "ALTER TABLE billing_payment_callback "
                            + "ADD COLUMN callback_key VARCHAR(255) NOT NULL DEFAULT 'legacy_callback' COMMENT '回调唯一键'");
        }
        if (!columnExists(connection, "billing_payment_callback", "reconciliation_status")) {
            executeSchemaPatch(connection,
                    "ALTER TABLE billing_payment_callback "
                            + "ADD COLUMN reconciliation_status VARCHAR(32) NOT NULL DEFAULT 'pending' COMMENT '对账状态：matched匹配，duplicate重复，conflict冲突，pending待核对'");
        }
        if (!indexExists(connection, "billing_payment_callback", "uk_callback_key")) {
            executeSchemaPatch(connection,
                    "ALTER TABLE billing_payment_callback ADD UNIQUE INDEX uk_callback_key (callback_key)");
        }
        if (!indexExists(connection, "billing_payment_callback", "uk_payment_provider_trade")) {
            executeSchemaPatch(connection,
                    "ALTER TABLE billing_payment_callback "
                            + "ADD UNIQUE INDEX uk_payment_provider_trade (channel, provider_trade_no)");
        }
        if (!indexExists(connection, "billing_payment_callback", "idx_reconciliation_status")) {
            executeSchemaPatch(connection,
                    "ALTER TABLE billing_payment_callback ADD INDEX idx_reconciliation_status (reconciliation_status, created_at)");
        }
    }

    /**
     * 执行白名单内的非破坏性 DDL，只允许本测试补充缺失字段或索引。
     */
    private void executeSchemaPatch(Connection connection, String sql) throws SQLException {
        try (Statement statement = connection.createStatement()) {
            statement.execute(sql);
        }
    }

    /**
     * 读取 schema.sql 中的 CREATE TABLE 语句，避免执行建库、删库或覆盖类 SQL。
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
     * 打开测试库连接，账号密码统一走必填配置读取，测试不会输出明文凭据。
     */
    private Connection openConnection() throws SQLException {
        return DriverManager.getConnection(requiredProperty(URL_PROPERTY),
                requiredProperty(USER_PROPERTY),
                requiredProperty(PASSWORD_PROPERTY));
    }

    /**
     * 插入套餐订单，用真实订单表承载支付回调状态机验证。
     */
    private void insertOrder(Connection connection, long tenantId, String orderNo, String planCode, String channel,
                             String status, String providerTradeNo, String failureReason) throws SQLException {
        try (PreparedStatement statement = connection.prepareStatement(
                "INSERT INTO billing_order (tenant_id, order_no, plan_code, order_type, channel, amount_cent, status, provider_trade_no, failure_reason) "
                        + "VALUES (?, ?, ?, 'renewal', ?, 29900, ?, ?, ?)")) {
            statement.setLong(1, tenantId);
            statement.setString(2, orderNo);
            statement.setString(3, planCode);
            statement.setString(4, channel);
            statement.setString(5, status);
            statement.setString(6, providerTradeNo);
            statement.setString(7, failureReason);
            statement.executeUpdate();
        }
    }

    /**
     * 处理支付成功回调，模拟生产链路以订单当前状态做幂等判定。
     */
    private void processPaidCallback(Connection connection, String orderNo, String providerTradeNo) throws SQLException {
        processPaidCallback(connection, orderNo, providerTradeNo, null);
    }

    /**
     * 在独立事务中处理支付回调，返回本请求是否取得回调唯一键和订单处理权。
     */
    private boolean processPaidCallbackTransactionally(String orderNo, String providerTradeNo) throws Exception {
        try (Connection connection = openConnection()) {
            connection.setAutoCommit(false);
            try {
                PaymentOrderSnapshot order = selectPaymentOrder(connection, orderNo);
                int inserted = insertPaymentCallback(connection, order.tenantId, orderNo, order.channel, "paid",
                        providerTradeNo, null, "trusted_callback", "processing");
                if (inserted != 1) {
                    connection.rollback();
                    return false;
                }
                if (markOrderPaid(connection, orderNo, providerTradeNo) != 1) {
                    connection.rollback();
                    return false;
                }
                upsertActiveSubscription(connection, order.tenantId, order.planCode);
                updateCallbackHandledResult(connection, orderNo, "paid", providerTradeNo, "state_changed");
                connection.commit();
                return true;
            } catch (Exception ex) {
                connection.rollback();
                throw ex;
            }
        }
    }

    /**
     * 处理支付成功回调，外部伪造租户只作为入参噪声，写入时必须使用订单真实 tenant_id。
     */
    private void processPaidCallback(Connection connection, String orderNo, String providerTradeNo, Long forgedTenantId)
            throws SQLException {
        PaymentOrderSnapshot order = selectPaymentOrder(connection, orderNo);
        String handledResult = "paid".equals(order.status) ? "idempotent_ignored" : "state_changed";
        int inserted = insertPaymentCallback(connection, order.tenantId, orderNo, order.channel, "paid",
                providerTradeNo, null, forgedTenantId == null ? "trusted_callback" : "trusted_callback_forged",
                handledResult);
        if (inserted != 1 || "paid".equals(order.status)) {
            return;
        }
        if (markOrderPaid(connection, orderNo, providerTradeNo) == 1) {
            upsertActiveSubscription(connection, order.tenantId, order.planCode);
        }
    }

    /**
     * 处理支付失败回调，已支付订单保持 paid 终态，避免异步失败消息回滚已生效订阅。
     */
    private void processFailedCallback(Connection connection, String orderNo, String providerTradeNo, String failureReason)
            throws SQLException {
        PaymentOrderSnapshot order = selectPaymentOrder(connection, orderNo);
        String handledResult = "paid".equals(order.status) ? "rejected_paid_terminal"
                : ("failed".equals(order.status) ? "idempotent_ignored" : "state_changed");
        int inserted = insertPaymentCallback(connection, order.tenantId, orderNo, order.channel, "failed",
                providerTradeNo, failureReason, "trusted_callback", handledResult);
        if (inserted != 1 || "paid".equals(order.status) || "failed".equals(order.status)) {
            return;
        }
        markOrderFailed(connection, orderNo, providerTradeNo, failureReason);
    }

    /**
     * 读取订单支付快照，确保回调处理以数据库中的订单租户和状态为准。
     */
    private PaymentOrderSnapshot selectPaymentOrder(Connection connection, String orderNo) throws SQLException {
        try (PreparedStatement statement = connection.prepareStatement(
                "SELECT tenant_id, plan_code, channel, status FROM billing_order WHERE order_no = ?")) {
            statement.setString(1, orderNo);
            try (ResultSet resultSet = statement.executeQuery()) {
                assertTrue(resultSet.next());
                return new PaymentOrderSnapshot(resultSet.getLong("tenant_id"),
                        resultSet.getString("plan_code"),
                        resultSet.getString("channel"),
                        resultSet.getString("status"));
            }
        }
    }

    /**
     * 写入支付回调留痕，tenant_id 统一使用订单租户，防止前端或渠道入参决定数据边界。
     */
    private int insertPaymentCallback(Connection connection, long tenantId, String orderNo, String channel,
                                      String callbackStatus, String providerTradeNo, String failureReason,
                                      String rawSource, String handledResult) throws SQLException {
        try (PreparedStatement statement = connection.prepareStatement(
                "INSERT IGNORE INTO billing_payment_callback (tenant_id, order_no, channel, callback_status, provider_trade_no, failure_reason, raw_source, handled_result, callback_key, reconciliation_status) "
                        + "VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?)")) {
            statement.setLong(1, tenantId);
            statement.setString(2, orderNo);
            statement.setString(3, channel);
            statement.setString(4, callbackStatus);
            statement.setString(5, providerTradeNo);
            statement.setString(6, failureReason);
            statement.setString(7, rawSource);
            statement.setString(8, handledResult);
            statement.setString(9, buildCallbackKey(orderNo, callbackStatus, providerTradeNo));
            statement.setString(10, reconciliationStatusForHandledResult(handledResult));
            return statement.executeUpdate();
        }
    }

    /**
     * 生成真实测试库回调唯一键，和服务层保持同一订单、状态、流水号组合口径。
     */
    private String buildCallbackKey(String orderNo, String callbackStatus, String providerTradeNo) {
        String tradeNo = providerTradeNo == null || providerTradeNo.trim().isEmpty() ? "NO_TRADE" : providerTradeNo.trim();
        return orderNo + "|" + callbackStatus + "|" + tradeNo;
    }

    /**
     * 将回调处理结果转换为对账状态，保证真实 MySQL 联调和服务层落库语义一致。
     */
    private String reconciliationStatusForHandledResult(String handledResult) {
        if ("idempotent_ignored".equals(handledResult)) {
            return "duplicate";
        }
        if ("rejected_paid_terminal".equals(handledResult)) {
            return "conflict";
        }
        if ("state_changed".equals(handledResult)) {
            return "matched";
        }
        return "pending";
    }

    /**
     * 写回回调最终处理结果，真实并发测试先抢占再完成状态，和生产服务事务顺序一致。
     */
    private void updateCallbackHandledResult(Connection connection, String orderNo, String callbackStatus,
                                             String providerTradeNo, String handledResult) throws SQLException {
        try (PreparedStatement statement = connection.prepareStatement(
                "UPDATE billing_payment_callback SET handled_result = ?, reconciliation_status = ? "
                        + "WHERE callback_key = ?")) {
            statement.setString(1, handledResult);
            statement.setString(2, reconciliationStatusForHandledResult(handledResult));
            statement.setString(3, buildCallbackKey(orderNo, callbackStatus, providerTradeNo));
            statement.executeUpdate();
        }
    }

    /**
     * 将订单标记为支付成功，记录渠道流水号和真实支付完成时间。
     */
    private int markOrderPaid(Connection connection, String orderNo, String providerTradeNo) throws SQLException {
        try (PreparedStatement statement = connection.prepareStatement(
                "UPDATE billing_order SET status = 'paid', provider_trade_no = ?, failure_reason = NULL, paid_at = ? "
                        + "WHERE order_no = ? AND status = 'pending'")) {
            statement.setString(1, providerTradeNo);
            statement.setObject(2, LocalDateTime.now());
            statement.setString(3, orderNo);
            return statement.executeUpdate();
        }
    }

    /**
     * 将待支付订单标记为失败，已支付或已失败订单不会调用该写入路径。
     */
    private void markOrderFailed(Connection connection, String orderNo, String providerTradeNo, String failureReason)
            throws SQLException {
        try (PreparedStatement statement = connection.prepareStatement(
                "UPDATE billing_order SET status = 'failed', provider_trade_no = ?, failure_reason = ? "
                        + "WHERE order_no = ? AND status = 'pending'")) {
            statement.setString(1, providerTradeNo);
            statement.setString(2, failureReason);
            statement.setString(3, orderNo);
            statement.executeUpdate();
        }
    }

    /**
     * 激活当前租户订阅，依赖真实 tenant_id 唯一约束保证同一租户只有一条当前订阅。
     */
    private void upsertActiveSubscription(Connection connection, long tenantId, String planCode) throws SQLException {
        if (countActiveSubscriptions(connection, tenantId) == 0) {
            try (PreparedStatement statement = connection.prepareStatement(
                    "INSERT INTO billing_subscription (tenant_id, plan_code, status, source, expires_at) VALUES (?, ?, 'active', 'payment', ?)")) {
                statement.setLong(1, tenantId);
                statement.setString(2, planCode);
                statement.setObject(3, LocalDateTime.now().plusDays(30));
                statement.executeUpdate();
            }
            return;
        }
        try (PreparedStatement statement = connection.prepareStatement(
                "UPDATE billing_subscription SET plan_code = ?, status = 'active', source = 'payment', started_at = ?, expires_at = ? WHERE tenant_id = ?")) {
            statement.setString(1, planCode);
            statement.setObject(2, LocalDateTime.now());
            statement.setObject(3, LocalDateTime.now().plusDays(30));
            statement.setLong(4, tenantId);
            statement.executeUpdate();
        }
    }

    /**
     * 统计租户 active 订阅数量，用于验证重复回调不会产生多条当前订阅。
     */
    private int countActiveSubscriptions(Connection connection, long tenantId) throws SQLException {
        try (PreparedStatement statement = connection.prepareStatement(
                "SELECT COUNT(*) FROM billing_subscription WHERE tenant_id = ? AND status = 'active'")) {
            statement.setLong(1, tenantId);
            try (ResultSet resultSet = statement.executeQuery()) {
                resultSet.next();
                return resultSet.getInt(1);
            }
        }
    }

    /**
     * 统计指定订单的回调记录数量，用于验证重复回调均有审计留痕。
     */
    private int countPaymentCallbacks(Connection connection, String orderNo) throws SQLException {
        try (PreparedStatement statement = connection.prepareStatement(
                "SELECT COUNT(*) FROM billing_payment_callback WHERE order_no = ?")) {
            statement.setString(1, orderNo);
            try (ResultSet resultSet = statement.executeQuery()) {
                resultSet.next();
                return resultSet.getInt(1);
            }
        }
    }

    /**
     * 按订单和处理结果统计回调记录，验证幂等忽略和终态拒绝结果真实落库。
     */
    private int countPaymentCallbacksByResult(Connection connection, String orderNo, String handledResult)
            throws SQLException {
        try (PreparedStatement statement = connection.prepareStatement(
                "SELECT COUNT(*) FROM billing_payment_callback WHERE order_no = ? AND handled_result = ?")) {
            statement.setString(1, orderNo);
            statement.setString(2, handledResult);
            try (ResultSet resultSet = statement.executeQuery()) {
                resultSet.next();
                return resultSet.getInt(1);
            }
        }
    }

    /**
     * 按订单和租户统计回调记录，验证回调租户字段没有被伪造入参覆盖。
     */
    private int countPaymentCallbacksByTenant(Connection connection, String orderNo, long tenantId) throws SQLException {
        try (PreparedStatement statement = connection.prepareStatement(
                "SELECT COUNT(*) FROM billing_payment_callback WHERE order_no = ? AND tenant_id = ?")) {
            statement.setString(1, orderNo);
            statement.setLong(2, tenantId);
            try (ResultSet resultSet = statement.executeQuery()) {
                resultSet.next();
                return resultSet.getInt(1);
            }
        }
    }

    /**
     * 读取指定表的字符串字段，用于校验订单终态和支付流水号。
     */
    private String selectString(Connection connection, String tableName, String columnName, String whereColumn, String whereValue)
            throws SQLException {
        try (PreparedStatement statement = connection.prepareStatement(
                "SELECT " + columnName + " FROM " + tableName + " WHERE " + whereColumn + " = ?")) {
            statement.setString(1, whereValue);
            try (ResultSet resultSet = statement.executeQuery()) {
                assertTrue(resultSet.next());
                return resultSet.getString(1);
            }
        }
    }

    /**
     * 判断目标表是否已存在，保证初始化只补缺失表。
     */
    private boolean tableExists(Connection connection, String tableName) throws SQLException {
        try (ResultSet resultSet = connection.getMetaData().getTables(connection.getCatalog(), null, tableName, null)) {
            return resultSet.next();
        }
    }

    /**
     * 判断目标列是否已存在，避免重复执行真实测试库补列语句。
     */
    private boolean columnExists(Connection connection, String tableName, String columnName) throws SQLException {
        try (ResultSet resultSet = connection.getMetaData()
                .getColumns(connection.getCatalog(), null, tableName, columnName)) {
            return resultSet.next();
        }
    }

    /**
     * 判断目标索引是否已存在，避免重复执行真实测试库补索引语句。
     */
    private boolean indexExists(Connection connection, String tableName, String indexName) throws SQLException {
        try (ResultSet resultSet = connection.getMetaData()
                .getIndexInfo(connection.getCatalog(), null, tableName, false, false)) {
            while (resultSet.next()) {
                if (indexName.equalsIgnoreCase(resultSet.getString("INDEX_NAME"))) {
                    return true;
                }
            }
            return false;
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
     * 按 UTF-8 读取测试资源，保证 SQL 初始化不受系统编码影响。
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
     * 移除 SQL 行注释，避免注释中的危险语句进入初始化执行列表。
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
     * 读取必填 JVM 参数，不在异常中输出参数值。
     */
    private static String requiredProperty(String key) {
        String value = System.getProperty(key);
        if ((value == null || value.trim().isEmpty()) && !ENABLED_PROPERTY.equals(key)) {
            value = applicationDatasourceProperty(key);
        }
        if (value == null || value.trim().isEmpty()) {
            throw new IllegalStateException("缺少必填测试参数：" + key);
        }
        return resolveSpringPlaceholder(value.trim());
    }

    /**
     * 从 application-prod.yml 读取测试库 datasource 配置，避免 Maven 命令行暴露数据库连接参数。
     */
    private static String applicationDatasourceProperty(String key) {
        String yaml;
        try {
            yaml = readClasspathResource("application-prod.yml");
        } catch (Exception ex) {
            return null;
        }
        String yamlKey;
        if (URL_PROPERTY.equals(key)) {
            yamlKey = "url";
        } else if (USER_PROPERTY.equals(key)) {
            yamlKey = "username";
        } else if (PASSWORD_PROPERTY.equals(key)) {
            yamlKey = "password";
        } else {
            return null;
        }
        for (String line : yaml.split("\\R")) {
            String trimmed = line.trim();
            if (trimmed.startsWith(yamlKey + ":")) {
                return cleanYamlScalar(trimmed.substring((yamlKey + ":").length()).trim());
            }
        }
        return null;
    }

    /**
     * 处理简单 YAML 标量的引号和行内注释，避免测试连接使用未清洗的配置字面量。
     */
    private static String cleanYamlScalar(String value) {
        String cleaned = value;
        int commentIndex = cleaned.indexOf(" #");
        if (commentIndex >= 0) {
            cleaned = cleaned.substring(0, commentIndex).trim();
        }
        if ((cleaned.startsWith("\"") && cleaned.endsWith("\""))
                || (cleaned.startsWith("'") && cleaned.endsWith("'"))) {
            cleaned = cleaned.substring(1, cleaned.length() - 1);
        }
        return cleaned;
    }

    /**
     * 支持 application-prod.yml 中常见的 ${ENV:default} 占位符，避免测试命令行携带明文密码。
     */
    private static String resolveSpringPlaceholder(String value) {
        if (!value.startsWith("${") || !value.endsWith("}")) {
            return value;
        }
        String expression = value.substring(2, value.length() - 1);
        String[] parts = expression.split(":", 2);
        String configured = System.getProperty(parts[0]);
        if (configured == null || configured.trim().isEmpty()) {
            configured = System.getenv(parts[0]);
        }
        if (configured != null && !configured.trim().isEmpty()) {
            return configured.trim();
        }
        return parts.length > 1 ? parts[1] : "";
    }

    /**
     * 按 UTF-8 读取 classpath 资源，不在异常中携带资源内容，避免泄露配置。
     */
    private static String readClasspathResource(String path) throws Exception {
        InputStream inputStream = RealMysqlPaymentCallbackIdempotencyIntegrationTest.class
                .getClassLoader().getResourceAsStream(path);
        if (inputStream == null) {
            return null;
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
     * 生成测试租户编号，避免多次运行时复用同一唯一键。
     */
    private long nextTenantId() {
        return 830000L + Math.abs(UUID.randomUUID().getMostSignificantBits() % 100000L);
    }

    /**
     * 生成唯一后缀，避免真实测试库重复运行时触发订单号唯一键冲突。
     */
    private String uniqueSuffix() {
        return UUID.randomUUID().toString().replace("-", "").substring(0, 12);
    }

    /**
     * 支付回调处理所需的订单快照，避免测试中重新信任外部租户入参。
     */
    private static class PaymentOrderSnapshot {
        private final long tenantId;
        private final String planCode;
        private final String channel;
        private final String status;

        /**
         * 保存订单租户、套餐、渠道和状态，作为本次回调状态机的唯一可信来源。
         */
        private PaymentOrderSnapshot(long tenantId, String planCode, String channel, String status) {
            this.tenantId = tenantId;
            this.planCode = planCode;
            this.channel = channel;
            this.status = status;
        }
    }
}
