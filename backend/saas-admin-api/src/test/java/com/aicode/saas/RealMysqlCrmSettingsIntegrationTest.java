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

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * CRM 设置真实 MySQL 联调测试，显式启用后验证提醒规则、评分权重和导入冲突查询真实落库。
 */
class RealMysqlCrmSettingsIntegrationTest {
    /**
     * 在真实 MySQL 测试前校验连接参数，避免误连正式库或默认业务库。
     */
    @BeforeAll
    static void requireExplicitTestDatabase() {
        RealMysqlIntegrationSupport.requireExplicitTestDatabase();
    }

    /**
     * 验证 CRM 设置新增字段可在真实 MySQL 中写入、读取，并参与客户评分权重计算。
     */
    @Test
    void shouldPersistCrmSettingsAndUseScoreWeightsFromMysql() throws Exception {
        initializeSchema();
        String unique = uniqueSuffix();
        long tenantId = nextTenantId();
        long ownerUserId = tenantId + 10L;

        try (Connection connection = openConnection()) {
            upsertCrmSettings(connection, tenantId, 45, 36, 10, 60, 25, 15);
            long customerId = insertCustomer(connection, tenantId, "评分客户-" + unique, ownerUserId, "vip");
            insertOpportunity(connection, tenantId, customerId, ownerUserId, 300000L);

            CrmSettingSnapshot setting = selectCrmSettings(connection, tenantId);
            long openAmountCent = selectOpenOpportunityAmount(connection, tenantId, customerId);
            int score = customerScore("vip", 12L, openAmountCent, setting);

            assertEquals(45, setting.staleCustomerDays);
            assertEquals(36, setting.dueSoonTaskHours);
            assertEquals(10, setting.opportunityCloseReminderDays);
            assertEquals(87, score);
        }
    }

    /**
     * 验证导入冲突查询只统计当前租户历史线索，不会把其他租户同电话或邮箱计入冲突。
     */
    @Test
    void shouldReadLeadImportConflictsOnlyInsideCurrentTenantFromMysql() throws Exception {
        initializeSchema();
        String unique = uniqueSuffix();
        long tenantId = nextTenantId();
        long otherTenantId = tenantId + 1L;

        try (Connection connection = openConnection()) {
            insertLead(connection, tenantId, "历史电话-" + unique, "官网", tenantId + 10L,
                    "13800000001", null);
            insertLead(connection, otherTenantId, "其他租户电话-" + unique, "官网", otherTenantId + 10L,
                    "13800000001", "same@example.test");

            assertEquals(1, countLeadContactConflicts(connection, tenantId, "phone", "13800000001"));
            assertEquals(0, countLeadContactConflicts(connection, tenantId, "email", "same@example.test"));
            assertFalse(selectLeadIdsByTenantAndPhone(connection, tenantId, "13800000001")
                    .contains(otherTenantId));
        }
    }

    /**
     * 初始化项目真实建表脚本，仅创建缺失表，并对旧测试库做非破坏性 CRM 设置补列。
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
            ensureCrmSettingColumns(connection);
        }
    }

    /**
     * 对旧版 CRM 设置表补充新增配置列，只做 ADD COLUMN，不删除或覆盖已有数据。
     */
    private void ensureCrmSettingColumns(Connection connection) throws SQLException {
        addColumnIfMissing(connection, "crm_tenant_setting", "due_soon_task_hours",
                "ALTER TABLE crm_tenant_setting ADD COLUMN due_soon_task_hours INT NOT NULL DEFAULT 24 COMMENT '任务临近截止提醒小时数'");
        addColumnIfMissing(connection, "crm_tenant_setting", "opportunity_close_reminder_days",
                "ALTER TABLE crm_tenant_setting ADD COLUMN opportunity_close_reminder_days INT NOT NULL DEFAULT 7 COMMENT '预计成交临近提醒天数'");
        addColumnIfMissing(connection, "crm_tenant_setting", "customer_priority_score_weight",
                "ALTER TABLE crm_tenant_setting ADD COLUMN customer_priority_score_weight INT NOT NULL DEFAULT 65 COMMENT '客户评分优先级权重'");
        addColumnIfMissing(connection, "crm_tenant_setting", "customer_unfollowed_score_weight",
                "ALTER TABLE crm_tenant_setting ADD COLUMN customer_unfollowed_score_weight INT NOT NULL DEFAULT 20 COMMENT '客户评分未跟进权重'");
        addColumnIfMissing(connection, "crm_tenant_setting", "customer_opportunity_score_weight",
                "ALTER TABLE crm_tenant_setting ADD COLUMN customer_opportunity_score_weight INT NOT NULL DEFAULT 35 COMMENT '客户评分商机金额权重'");
    }

    /**
     * 仅在列缺失时执行白名单补列语句，确保真实测试库升级可重复运行。
     */
    private void addColumnIfMissing(Connection connection, String tableName, String columnName, String sql)
            throws SQLException {
        if (!columnExists(connection, tableName, columnName)) {
            try (Statement statement = connection.createStatement()) {
                statement.execute(sql);
            }
        }
    }

    /**
     * 写入或更新当前租户 CRM 设置，模拟真实服务保存后的表状态。
     */
    private void upsertCrmSettings(Connection connection, long tenantId, int staleDays, int dueHours,
                                   int closeDays, int priorityWeight, int unfollowedWeight, int opportunityWeight)
            throws SQLException {
        try (PreparedStatement statement = connection.prepareStatement(
                "INSERT INTO crm_tenant_setting (tenant_id, stale_customer_days, monthly_sales_goal_cent, "
                        + "due_soon_task_hours, opportunity_close_reminder_days, customer_priority_score_weight, "
                        + "customer_unfollowed_score_weight, customer_opportunity_score_weight) "
                        + "VALUES (?, ?, 0, ?, ?, ?, ?, ?) "
                        + "ON DUPLICATE KEY UPDATE stale_customer_days = VALUES(stale_customer_days), "
                        + "due_soon_task_hours = VALUES(due_soon_task_hours), "
                        + "opportunity_close_reminder_days = VALUES(opportunity_close_reminder_days), "
                        + "customer_priority_score_weight = VALUES(customer_priority_score_weight), "
                        + "customer_unfollowed_score_weight = VALUES(customer_unfollowed_score_weight), "
                        + "customer_opportunity_score_weight = VALUES(customer_opportunity_score_weight)")) {
            statement.setLong(1, tenantId);
            statement.setInt(2, staleDays);
            statement.setInt(3, dueHours);
            statement.setInt(4, closeDays);
            statement.setInt(5, priorityWeight);
            statement.setInt(6, unfollowedWeight);
            statement.setInt(7, opportunityWeight);
            statement.executeUpdate();
        }
    }

    /**
     * 读取 CRM 设置快照，确认 MyBatis 字段对应的真实列都可查询。
     */
    private CrmSettingSnapshot selectCrmSettings(Connection connection, long tenantId) throws SQLException {
        try (PreparedStatement statement = connection.prepareStatement(
                "SELECT stale_customer_days, due_soon_task_hours, opportunity_close_reminder_days, "
                        + "customer_priority_score_weight, customer_unfollowed_score_weight, "
                        + "customer_opportunity_score_weight FROM crm_tenant_setting WHERE tenant_id = ?")) {
            statement.setLong(1, tenantId);
            try (ResultSet resultSet = statement.executeQuery()) {
                assertTrue(resultSet.next());
                return new CrmSettingSnapshot(
                        resultSet.getInt("stale_customer_days"),
                        resultSet.getInt("due_soon_task_hours"),
                        resultSet.getInt("opportunity_close_reminder_days"),
                        resultSet.getInt("customer_priority_score_weight"),
                        resultSet.getInt("customer_unfollowed_score_weight"),
                        resultSet.getInt("customer_opportunity_score_weight"));
            }
        }
    }

    /**
     * 插入客户记录，优先级字段用于验证评分权重读取后仍按当前租户数据计算。
     */
    private long insertCustomer(Connection connection, long tenantId, String name, long ownerUserId, String priority)
            throws SQLException {
        try (PreparedStatement statement = connection.prepareStatement(
                "INSERT INTO crm_customer (tenant_id, name, owner_user_id, priority) VALUES (?, ?, ?, ?)",
                Statement.RETURN_GENERATED_KEYS)) {
            statement.setLong(1, tenantId);
            statement.setString(2, name);
            statement.setLong(3, ownerUserId);
            statement.setString(4, priority);
            statement.executeUpdate();
            return generatedId(statement);
        }
    }

    /**
     * 插入推进中商机，用真实金额字段验证客户评分中的商机金额权重。
     */
    private void insertOpportunity(Connection connection, long tenantId, long customerId, long ownerUserId, long amountCent)
            throws SQLException {
        try (PreparedStatement statement = connection.prepareStatement(
                "INSERT INTO crm_opportunity (tenant_id, customer_id, name, owner_user_id, amount_cent, stage, status) "
                        + "VALUES (?, ?, '真实库评分商机', ?, ?, 'proposal', 'open')")) {
            statement.setLong(1, tenantId);
            statement.setLong(2, customerId);
            statement.setLong(3, ownerUserId);
            statement.setLong(4, amountCent);
            statement.executeUpdate();
        }
    }

    /**
     * 汇总当前客户推进中商机金额，查询同时绑定租户和客户编号。
     */
    private long selectOpenOpportunityAmount(Connection connection, long tenantId, long customerId) throws SQLException {
        try (PreparedStatement statement = connection.prepareStatement(
                "SELECT COALESCE(SUM(amount_cent), 0) FROM crm_opportunity "
                        + "WHERE tenant_id = ? AND customer_id = ? AND status = 'open'")) {
            statement.setLong(1, tenantId);
            statement.setLong(2, customerId);
            try (ResultSet resultSet = statement.executeQuery()) {
                resultSet.next();
                return resultSet.getLong(1);
            }
        }
    }

    /**
     * 插入线索记录，联系方式使用服务端归一后的值验证导入冲突查询。
     */
    private long insertLead(Connection connection, long tenantId, String name, String source, long ownerUserId,
                            String phone, String email) throws SQLException {
        try (PreparedStatement statement = connection.prepareStatement(
                "INSERT INTO crm_lead (tenant_id, name, source, owner_user_id, phone, email) VALUES (?, ?, ?, ?, ?, ?)",
                Statement.RETURN_GENERATED_KEYS)) {
            statement.setLong(1, tenantId);
            statement.setString(2, name);
            statement.setString(3, source);
            statement.setLong(4, ownerUserId);
            statement.setString(5, phone);
            statement.setString(6, email);
            statement.executeUpdate();
            return generatedId(statement);
        }
    }

    /**
     * 按租户和联系方式统计导入冲突，模拟导入摘要对历史存量线索的查询边界。
     */
    private int countLeadContactConflicts(Connection connection, long tenantId, String type, String value)
            throws SQLException {
        String column = "email".equals(type) ? "email" : "phone";
        try (PreparedStatement statement = connection.prepareStatement(
                "SELECT COUNT(*) FROM crm_lead WHERE tenant_id = ? AND " + column + " = ?")) {
            statement.setLong(1, tenantId);
            statement.setString(2, value);
            try (ResultSet resultSet = statement.executeQuery()) {
                resultSet.next();
                return resultSet.getInt(1);
            }
        }
    }

    /**
     * 按租户和手机号读取线索所属租户，辅助确认其他租户记录不会混入当前租户冲突结果。
     */
    private List<Long> selectLeadIdsByTenantAndPhone(Connection connection, long tenantId, String phone) throws SQLException {
        List<Long> tenants = new ArrayList<>();
        try (PreparedStatement statement = connection.prepareStatement(
                "SELECT tenant_id FROM crm_lead WHERE tenant_id = ? AND phone = ?")) {
            statement.setLong(1, tenantId);
            statement.setString(2, phone);
            try (ResultSet resultSet = statement.executeQuery()) {
                while (resultSet.next()) {
                    tenants.add(resultSet.getLong("tenant_id"));
                }
            }
        }
        return tenants;
    }

    /**
     * 使用和服务层一致的权重上限计算客户评分，验证真实库配置读出后能支撑评分逻辑。
     */
    private int customerScore(String priority, long unfollowedDays, long openOpportunityAmountCent,
                              CrmSettingSnapshot setting) {
        int score = "vip".equals(priority) ? setting.priorityWeight
                : ("high".equals(priority) ? Math.round(setting.priorityWeight * 0.7f)
                : Math.round(setting.priorityWeight * 0.3f));
        score += (int) Math.min(Math.max(unfollowedDays, 0L), setting.unfollowedWeight);
        score += (int) Math.min(openOpportunityAmountCent / 10000L, setting.opportunityWeight);
        return Math.min(score, 100);
    }

    /**
     * 打开测试库连接，凭据统一由真实 MySQL 测试支持工具读取，测试和日志不会输出明文密码。
     */
    private Connection openConnection() throws SQLException {
        return RealMysqlIntegrationSupport.openConnection();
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
     * 判断目标表是否已经存在，避免对测试库重复执行 CREATE TABLE。
     */
    private boolean tableExists(Connection connection, String tableName) throws SQLException {
        try (ResultSet resultSet = connection.getMetaData().getTables(connection.getCatalog(), null, tableName, null)) {
            return resultSet.next();
        }
    }

    /**
     * 判断目标列是否已经存在，避免重复执行补列语句。
     */
    private boolean columnExists(Connection connection, String tableName, String columnName) throws SQLException {
        try (ResultSet resultSet = connection.getMetaData().getColumns(connection.getCatalog(), null, tableName, columnName)) {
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
     * 生成测试租户编号，避免多次运行时复用同一唯一键。
     */
    private long nextTenantId() {
        return 840000L + Math.abs(UUID.randomUUID().getMostSignificantBits() % 100000L);
    }

    /**
     * 生成唯一后缀，避免真实测试库重复运行时触发唯一键或断言冲突。
     */
    private String uniqueSuffix() {
        return UUID.randomUUID().toString().replace("-", "").substring(0, 12);
    }

    /**
     * CRM 设置快照，保存评分和提醒配置的真实库读取结果。
     */
    private static class CrmSettingSnapshot {
        private final int staleCustomerDays;
        private final int dueSoonTaskHours;
        private final int opportunityCloseReminderDays;
        private final int priorityWeight;
        private final int unfollowedWeight;
        private final int opportunityWeight;

        /**
         * 保存 CRM 设置字段，避免测试断言重复读取 ResultSet。
         */
        private CrmSettingSnapshot(int staleCustomerDays, int dueSoonTaskHours, int opportunityCloseReminderDays,
                                   int priorityWeight, int unfollowedWeight, int opportunityWeight) {
            this.staleCustomerDays = staleCustomerDays;
            this.dueSoonTaskHours = dueSoonTaskHours;
            this.opportunityCloseReminderDays = opportunityCloseReminderDays;
            this.priorityWeight = priorityWeight;
            this.unfollowedWeight = unfollowedWeight;
            this.opportunityWeight = opportunityWeight;
        }
    }
}
