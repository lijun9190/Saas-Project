package com.aicode.saas;

import org.junit.jupiter.api.Test;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * 数据库结构测试，验证核心建表脚本与真实业务写入语义保持一致。
 */
class DatabaseSchemaTest {

    /**
     * 验证销售内容、Playbook 定义、执行和使用记录表具备租户边界与关键索引。
     */
    @Test
    void shouldPersistSalesContentAndPlaybookTables() throws IOException {
        String contentDefinition = tableDefinition("crm_sales_content", "CRM销售内容库表");
        String checklistDefinition = tableDefinition("crm_playbook_checklist", "CRM Playbook检查清单表");
        String executionDefinition = tableDefinition("crm_playbook_execution", "CRM Playbook执行记录表");
        String usageDefinition = tableDefinition("crm_sales_content_usage", "CRM销售内容使用记录表");

        assertTrue(contentDefinition.contains("tenant_id BIGINT NOT NULL"));
        assertTrue(contentDefinition.contains("content_body TEXT NOT NULL"));
        assertTrue(contentDefinition.contains("UNIQUE KEY uk_sales_content_tenant_code (tenant_id, content_code)"));
        assertTrue(checklistDefinition.contains("required_flag TINYINT(1) NOT NULL DEFAULT 0"));
        assertTrue(checklistDefinition.contains("INDEX idx_playbook_checklist_scene (tenant_id, scene_type, enabled, sort_order)"));
        assertTrue(executionDefinition.contains("skip_reason VARCHAR(500) NULL"));
        assertTrue(executionDefinition.contains("UNIQUE KEY uk_playbook_execution_object (tenant_id, checklist_id, object_type, object_id)"));
        assertTrue(usageDefinition.contains("action_type VARCHAR(32) NOT NULL"));
        assertTrue(usageDefinition.contains("INDEX idx_sales_content_usage_object (tenant_id, object_type, object_id, created_at)"));
    }

    /**
     * 验证销售内容补丁只创建受控业务表，不包含清空或删除数据语句。
     */
    @Test
    void shouldKeepSalesContentPlaybookSchemaPatchDataSafe() throws IOException {
        String sql = resourceSql("db/crm_sales_content_playbook_schema_patch.sql");

        assertTrue(sql.contains("CREATE TABLE IF NOT EXISTS crm_sales_content"));
        assertTrue(sql.contains("CREATE TABLE IF NOT EXISTS crm_playbook_checklist"));
        assertTrue(sql.contains("CREATE TABLE IF NOT EXISTS crm_playbook_execution"));
        assertTrue(sql.contains("CREATE TABLE IF NOT EXISTS crm_sales_content_usage"));
        assertFalse(Pattern.compile("\\b(drop\\s+database|drop\\s+table|truncate|delete\\s+from)\\b",
                        Pattern.CASE_INSENSITIVE)
                .matcher(sql)
                .find());
    }

    /**
     * 验证建表脚本自带建库和选库语句，便于本地环境从空 MySQL 实例一条龙初始化。
     */
    @Test
    void shouldCreateAndUseProjectDatabaseBeforeTables() throws IOException {
        String schemaSql = schemaSql();

        assertTrue(Pattern.compile("CREATE\\s+DATABASE\\s+IF\\s+NOT\\s+EXISTS\\s+saas_project\\s+DEFAULT\\s+CHARACTER\\s+SET\\s+utf8mb4",
                        Pattern.CASE_INSENSITIVE)
                .matcher(schemaSql)
                .find());
        assertTrue(Pattern.compile("USE\\s+saas_project\\s*;", Pattern.CASE_INSENSITIVE)
                .matcher(schemaSql)
                .find());
    }

    /**
     * 验证平台审计日志允许不绑定租户，避免平台运营动作在真实 MySQL 下因 tenant_id 为空写入失败。
     */
    @Test
    void shouldAllowPlatformAuditLogWithoutTenantId() throws IOException {
        String auditLogDefinition = auditLogDefinition();

        assertTrue(Pattern.compile("tenant_id\\s+BIGINT\\s+NULL\\s+COMMENT\\s+'租户ID'", Pattern.CASE_INSENSITIVE)
                .matcher(auditLogDefinition)
                .find());
    }

    /**
     * 验证匿名登录失败审计允许不绑定操作者，避免未知账号失败登录在真实 MySQL 下无法留痕。
     */
    @Test
    void shouldAllowAnonymousLoginFailureAuditLogWithoutActorUserId() throws IOException {
        String auditLogDefinition = auditLogDefinition();

        assertTrue(Pattern.compile("actor_user_id\\s+BIGINT\\s+NULL\\s+COMMENT\\s+'操作者用户ID'", Pattern.CASE_INSENSITIVE)
                .matcher(auditLogDefinition)
                .find());
    }

    /**
     * 验证租户表包含结构化状态原因，平台停用或恢复企业时能沉淀可查询的运营处置依据。
     */
    @Test
    void shouldPersistTenantStatusReason() throws IOException {
        String tenantDefinition = tenantDefinition();

        assertTrue(Pattern.compile("status_reason\\s+VARCHAR\\(255\\)\\s+NULL\\s+COMMENT\\s+'状态变更原因'", Pattern.CASE_INSENSITIVE)
                .matcher(tenantDefinition)
                .find());
    }

    /**
     * 验证登录日志表包含结果、失败原因和请求来源字段，支撑独立登录安全审计。
     */
    @Test
    void shouldPersistStructuredLoginLog() throws IOException {
        String loginLogDefinition = loginLogDefinition();

        assertTrue(Pattern.compile("login_result\\s+VARCHAR\\(32\\)\\s+NOT\\s+NULL\\s+COMMENT\\s+'登录结果'", Pattern.CASE_INSENSITIVE)
                .matcher(loginLogDefinition)
                .find());
        assertTrue(Pattern.compile("failure_reason\\s+VARCHAR\\(128\\)\\s+NULL\\s+COMMENT\\s+'失败原因'", Pattern.CASE_INSENSITIVE)
                .matcher(loginLogDefinition)
                .find());
        assertTrue(Pattern.compile("ip_address\\s+VARCHAR\\(64\\)\\s+NULL\\s+COMMENT\\s+'请求IP'", Pattern.CASE_INSENSITIVE)
                .matcher(loginLogDefinition)
                .find());
        assertTrue(Pattern.compile("user_agent\\s+VARCHAR\\(255\\)\\s+NULL\\s+COMMENT\\s+'请求UA'", Pattern.CASE_INSENSITIVE)
                .matcher(loginLogDefinition)
                .find());
        assertTrue(Pattern.compile("device_fingerprint\\s+VARCHAR\\(32\\)\\s+NULL\\s+COMMENT\\s+'设备指纹'", Pattern.CASE_INSENSITIVE)
                .matcher(loginLogDefinition)
                .find());
        assertTrue(Pattern.compile("login_region\\s+VARCHAR\\(32\\)\\s+NULL\\s+COMMENT\\s+'登录地区'", Pattern.CASE_INSENSITIVE)
                .matcher(loginLogDefinition)
                .find());
    }

    /**
     * 验证订单表持久化订单类型，后续平台运营可区分新购和续费订单。
     */
    @Test
    void shouldPersistBillingOrderTypeWithPurchaseDefault() throws IOException {
        String orderDefinition = tableDefinition("billing_order", "套餐订单表");

        assertTrue(Pattern.compile("order_type\\s+VARCHAR\\(32\\)\\s+NOT\\s+NULL\\s+DEFAULT\\s+'purchase'\\s+COMMENT\\s+'订单类型：purchase新购，renewal续费，upgrade升级差价'",
                        Pattern.CASE_INSENSITIVE)
                .matcher(orderDefinition)
                .find());
    }

    /**
     * 验证正式商用套餐表包含描述、状态、周期、价格口径和排序字段，平台套餐管理不能继续只依赖早期容量字段。
     */
    @Test
    void shouldPersistCommercialPlanBaselineFields() throws IOException {
        String planDefinition = tableDefinition("billing_plan", "套餐定义表");

        assertTrue(Pattern.compile("description\\s+VARCHAR\\(500\\)\\s+NULL\\s+COMMENT\\s+'套餐说明'",
                        Pattern.CASE_INSENSITIVE)
                .matcher(planDefinition)
                .find());
        assertTrue(Pattern.compile("status\\s+VARCHAR\\(32\\)\\s+NOT\\s+NULL\\s+DEFAULT\\s+'active'\\s+COMMENT\\s+'套餐状态：active启用，inactive停用，archived归档'",
                        Pattern.CASE_INSENSITIVE)
                .matcher(planDefinition)
                .find());
        assertTrue(Pattern.compile("billing_cycle\\s+VARCHAR\\(32\\)\\s+NOT\\s+NULL\\s+DEFAULT\\s+'monthly'\\s+COMMENT\\s+'适用周期：monthly月付，yearly年付，trial试用'",
                        Pattern.CASE_INSENSITIVE)
                .matcher(planDefinition)
                .find());
        assertTrue(Pattern.compile("price_mode\\s+VARCHAR\\(32\\)\\s+NOT\\s+NULL\\s+DEFAULT\\s+'fixed'\\s+COMMENT\\s+'价格口径：fixed固定价，negotiated商务议价，free免费'",
                        Pattern.CASE_INSENSITIVE)
                .matcher(planDefinition)
                .find());
        assertTrue(Pattern.compile("sort_order\\s+INT\\s+NOT\\s+NULL\\s+DEFAULT\\s+0\\s+COMMENT\\s+'展示排序'",
                        Pattern.CASE_INSENSITIVE)
                .matcher(planDefinition)
                .find());
        assertTrue(Pattern.compile("INDEX\\s+idx_billing_plan_status_sort\\s+\\(status,\\s*sort_order\\)",
                        Pattern.CASE_INSENSITIVE)
                .matcher(planDefinition)
                .find());
    }

    /**
     * 验证正式商用权益表按套餐维护功能、数量和用量权益，并明确是否允许超限。
     */
    @Test
    void shouldPersistCommercialPlanEntitlementTable() throws IOException {
        String entitlementDefinition = tableDefinition("billing_plan_entitlement", "套餐权益定义表");

        assertTrue(Pattern.compile("plan_code\\s+VARCHAR\\(32\\)\\s+NOT\\s+NULL\\s+COMMENT\\s+'套餐编码'",
                        Pattern.CASE_INSENSITIVE)
                .matcher(entitlementDefinition)
                .find());
        assertTrue(Pattern.compile("entitlement_code\\s+VARCHAR\\(64\\)\\s+NOT\\s+NULL\\s+COMMENT\\s+'权益编码'",
                        Pattern.CASE_INSENSITIVE)
                .matcher(entitlementDefinition)
                .find());
        assertTrue(Pattern.compile("entitlement_name\\s+VARCHAR\\(128\\)\\s+NOT\\s+NULL\\s+COMMENT\\s+'权益名称'",
                        Pattern.CASE_INSENSITIVE)
                .matcher(entitlementDefinition)
                .find());
        assertTrue(Pattern.compile("entitlement_type\\s+VARCHAR\\(32\\)\\s+NOT\\s+NULL\\s+COMMENT\\s+'权益类型：feature功能，quantity数量，usage用量'",
                        Pattern.CASE_INSENSITIVE)
                .matcher(entitlementDefinition)
                .find());
        assertTrue(Pattern.compile("enabled\\s+TINYINT\\(1\\)\\s+NOT\\s+NULL\\s+DEFAULT\\s+1\\s+COMMENT\\s+'是否启用'",
                        Pattern.CASE_INSENSITIVE)
                .matcher(entitlementDefinition)
                .find());
        assertTrue(Pattern.compile("limit_value\\s+INT\\s+NULL\\s+COMMENT\\s+'权益限制值，功能权益可为空'",
                        Pattern.CASE_INSENSITIVE)
                .matcher(entitlementDefinition)
                .find());
        assertTrue(Pattern.compile("allow_overage\\s+TINYINT\\(1\\)\\s+NOT\\s+NULL\\s+DEFAULT\\s+0\\s+COMMENT\\s+'是否允许超限'",
                        Pattern.CASE_INSENSITIVE)
                .matcher(entitlementDefinition)
                .find());
        assertTrue(Pattern.compile("UNIQUE\\s+KEY\\s+uk_plan_entitlement\\s+\\(plan_code,\\s*entitlement_code\\)",
                        Pattern.CASE_INSENSITIVE)
                .matcher(entitlementDefinition)
                .find());
        assertTrue(Pattern.compile("INDEX\\s+idx_plan_entitlement_type\\s+\\(plan_code,\\s*entitlement_type,\\s*display_order\\)",
                        Pattern.CASE_INSENSITIVE)
                .matcher(entitlementDefinition)
                .find());
    }

    /**
     * 验证正式商用订阅表包含周期、试用标记、续费提醒和平台备注字段。
     */
    @Test
    void shouldPersistCommercialSubscriptionFieldsAndHistoryTable() throws IOException {
        String subscriptionDefinition = tableDefinition("billing_subscription", "企业订阅表");
        String historyDefinition = tableDefinition("billing_subscription_status_history", "订阅状态历史表");

        assertTrue(Pattern.compile("ended_at\\s+DATETIME\\s+NULL\\s+COMMENT\\s+'订阅结束时间'",
                        Pattern.CASE_INSENSITIVE)
                .matcher(subscriptionDefinition)
                .find());
        assertTrue(Pattern.compile("trial\\s+TINYINT\\(1\\)\\s+NOT\\s+NULL\\s+DEFAULT\\s+0\\s+COMMENT\\s+'是否试用订阅'",
                        Pattern.CASE_INSENSITIVE)
                .matcher(subscriptionDefinition)
                .find());
        assertTrue(Pattern.compile("renewal_reminder_at\\s+DATETIME\\s+NULL\\s+COMMENT\\s+'续费提醒时间'",
                        Pattern.CASE_INSENSITIVE)
                .matcher(subscriptionDefinition)
                .find());
        assertTrue(Pattern.compile("remark\\s+VARCHAR\\(500\\)\\s+NULL\\s+COMMENT\\s+'平台订阅备注'",
                        Pattern.CASE_INSENSITIVE)
                .matcher(subscriptionDefinition)
                .find());
        assertTrue(Pattern.compile("subscription_id\\s+BIGINT\\s+NULL\\s+COMMENT\\s+'订阅ID'",
                        Pattern.CASE_INSENSITIVE)
                .matcher(historyDefinition)
                .find());
        assertTrue(Pattern.compile("from_status\\s+VARCHAR\\(32\\)\\s+NULL\\s+COMMENT\\s+'变更前状态'",
                        Pattern.CASE_INSENSITIVE)
                .matcher(historyDefinition)
                .find());
        assertTrue(Pattern.compile("to_status\\s+VARCHAR\\(32\\)\\s+NOT\\s+NULL\\s+COMMENT\\s+'变更后状态'",
                        Pattern.CASE_INSENSITIVE)
                .matcher(historyDefinition)
                .find());
        assertTrue(Pattern.compile("reason\\s+VARCHAR\\(500\\)\\s+NOT\\s+NULL\\s+COMMENT\\s+'变更原因'",
                        Pattern.CASE_INSENSITIVE)
                .matcher(historyDefinition)
                .find());
        assertTrue(Pattern.compile("INDEX\\s+idx_subscription_history_tenant\\s+\\(tenant_id,\\s*changed_at\\)",
                        Pattern.CASE_INSENSITIVE)
                .matcher(historyDefinition)
                .find());
    }

    /**
     * 验证内部账单表只记录内部应收口径，不包含真实发票、税务或外部财务字段。
     */
    @Test
    void shouldPersistInternalBillTableWithoutInvoiceOrTaxFields() throws IOException {
        String billDefinition = tableDefinition("billing_internal_bill", "内部账单表");

        assertTrue(Pattern.compile("tenant_id\\s+BIGINT\\s+NOT\\s+NULL\\s+COMMENT\\s+'租户ID'",
                        Pattern.CASE_INSENSITIVE)
                .matcher(billDefinition)
                .find());
        assertTrue(Pattern.compile("subscription_id\\s+BIGINT\\s+NOT\\s+NULL\\s+COMMENT\\s+'订阅ID'",
                        Pattern.CASE_INSENSITIVE)
                .matcher(billDefinition)
                .find());
        assertTrue(Pattern.compile("period_start\\s+DATETIME\\s+NOT\\s+NULL\\s+COMMENT\\s+'账期开始时间'",
                        Pattern.CASE_INSENSITIVE)
                .matcher(billDefinition)
                .find());
        assertTrue(Pattern.compile("period_end\\s+DATETIME\\s+NOT\\s+NULL\\s+COMMENT\\s+'账期结束时间'",
                        Pattern.CASE_INSENSITIVE)
                .matcher(billDefinition)
                .find());
        assertTrue(Pattern.compile("plan_amount_cent\\s+INT\\s+NOT\\s+NULL\\s+COMMENT\\s+'套餐金额分'",
                        Pattern.CASE_INSENSITIVE)
                .matcher(billDefinition)
                .find());
        assertTrue(Pattern.compile("discount_cent\\s+INT\\s+NOT\\s+NULL\\s+DEFAULT\\s+0\\s+COMMENT\\s+'折扣金额分'",
                        Pattern.CASE_INSENSITIVE)
                .matcher(billDefinition)
                .find());
        assertTrue(Pattern.compile("receivable_amount_cent\\s+INT\\s+NOT\\s+NULL\\s+COMMENT\\s+'应收金额分'",
                        Pattern.CASE_INSENSITIVE)
                .matcher(billDefinition)
                .find());
        assertTrue(Pattern.compile("status\\s+VARCHAR\\(32\\)\\s+NOT\\s+NULL\\s+DEFAULT\\s+'draft'\\s+COMMENT\\s+'内部账单状态：draft草稿，pending_confirm待确认，confirmed已确认，voided已作废，archived已归档'",
                        Pattern.CASE_INSENSITIVE)
                .matcher(billDefinition)
                .find());
        assertTrue(Pattern.compile("created_by_user_id\\s+BIGINT\\s+NOT\\s+NULL\\s+COMMENT\\s+'创建人用户ID'",
                        Pattern.CASE_INSENSITIVE)
                .matcher(billDefinition)
                .find());
        assertTrue(Pattern.compile("void_reason\\s+VARCHAR\\(500\\)\\s+NULL\\s+COMMENT\\s+'作废原因'",
                        Pattern.CASE_INSENSITIVE)
                .matcher(billDefinition)
                .find());
        assertTrue(Pattern.compile("INDEX\\s+idx_internal_bill_tenant_status\\s+\\(tenant_id,\\s*status,\\s*period_end\\)",
                        Pattern.CASE_INSENSITIVE)
                .matcher(billDefinition)
                .find());
        assertFalse(Pattern.compile("\\b(invoice|tax|payment_channel|external_finance|real_invoice)\\b",
                        Pattern.CASE_INSENSITIVE)
                .matcher(billDefinition)
                .find());
    }

    /**
     * 验证正式商用限额豁免表记录租户、动作、权益、原因、有效期和创建人，便于平台短期放行可审计。
     */
    @Test
    void shouldPersistCommercialLimitExemptionTable() throws IOException {
        String exemptionDefinition = tableDefinition("billing_commercial_limit_exemption", "商业限额豁免表");

        assertTrue(Pattern.compile("tenant_id\\s+BIGINT\\s+NOT\\s+NULL\\s+COMMENT\\s+'租户ID'",
                        Pattern.CASE_INSENSITIVE)
                .matcher(exemptionDefinition)
                .find());
        assertTrue(Pattern.compile("action_code\\s+VARCHAR\\(64\\)\\s+NOT\\s+NULL\\s+COMMENT\\s+'豁免动作编码'",
                        Pattern.CASE_INSENSITIVE)
                .matcher(exemptionDefinition)
                .find());
        assertTrue(Pattern.compile("entitlement_code\\s+VARCHAR\\(64\\)\\s+NOT\\s+NULL\\s+COMMENT\\s+'权益编码'",
                        Pattern.CASE_INSENSITIVE)
                .matcher(exemptionDefinition)
                .find());
        assertTrue(Pattern.compile("reason\\s+VARCHAR\\(500\\)\\s+NOT\\s+NULL\\s+COMMENT\\s+'豁免原因'",
                        Pattern.CASE_INSENSITIVE)
                .matcher(exemptionDefinition)
                .find());
        assertTrue(Pattern.compile("valid_until\\s+DATETIME\\s+NOT\\s+NULL\\s+COMMENT\\s+'豁免有效期'",
                        Pattern.CASE_INSENSITIVE)
                .matcher(exemptionDefinition)
                .find());
        assertTrue(Pattern.compile("active\\s+TINYINT\\(1\\)\\s+NOT\\s+NULL\\s+DEFAULT\\s+1\\s+COMMENT\\s+'是否有效'",
                        Pattern.CASE_INSENSITIVE)
                .matcher(exemptionDefinition)
                .find());
        assertTrue(Pattern.compile("created_by_user_id\\s+BIGINT\\s+NOT\\s+NULL\\s+COMMENT\\s+'创建人用户ID'",
                        Pattern.CASE_INSENSITIVE)
                .matcher(exemptionDefinition)
                .find());
        assertTrue(Pattern.compile("INDEX\\s+idx_commercial_limit_exemption_active\\s+\\(tenant_id,\\s*action_code,\\s*active,\\s*valid_until\\)",
                        Pattern.CASE_INSENSITIVE)
                .matcher(exemptionDefinition)
                .find());
    }

    /**
     * 验证商业跟进记录表属于平台侧商业运营域，记录报价、折扣、待确认事项和下一步时间。
     */
    @Test
    void shouldPersistCommercialFollowupTableWithoutCrmOrInvoiceFields() throws IOException {
        String followupDefinition = tableDefinition("billing_commercial_followup", "商业跟进记录表");

        assertTrue(Pattern.compile("tenant_id\\s+BIGINT\\s+NOT\\s+NULL\\s+COMMENT\\s+'租户ID'",
                        Pattern.CASE_INSENSITIVE)
                .matcher(followupDefinition)
                .find());
        assertTrue(Pattern.compile("subscription_id\\s+BIGINT\\s+NULL\\s+COMMENT\\s+'订阅ID'",
                        Pattern.CASE_INSENSITIVE)
                .matcher(followupDefinition)
                .find());
        assertTrue(Pattern.compile("internal_bill_id\\s+BIGINT\\s+NULL\\s+COMMENT\\s+'内部账单ID'",
                        Pattern.CASE_INSENSITIVE)
                .matcher(followupDefinition)
                .find());
        assertTrue(Pattern.compile("quote_communication\\s+VARCHAR\\(500\\)\\s+NULL\\s+COMMENT\\s+'报价沟通摘要'",
                        Pattern.CASE_INSENSITIVE)
                .matcher(followupDefinition)
                .find());
        assertTrue(Pattern.compile("discount_reason\\s+VARCHAR\\(500\\)\\s+NULL\\s+COMMENT\\s+'折扣原因'",
                        Pattern.CASE_INSENSITIVE)
                .matcher(followupDefinition)
                .find());
        assertTrue(Pattern.compile("pending_items\\s+VARCHAR\\(500\\)\\s+NULL\\s+COMMENT\\s+'待确认事项'",
                        Pattern.CASE_INSENSITIVE)
                .matcher(followupDefinition)
                .find());
        assertTrue(Pattern.compile("next_follow_at\\s+DATETIME\\s+NULL\\s+COMMENT\\s+'下一步跟进时间'",
                        Pattern.CASE_INSENSITIVE)
                .matcher(followupDefinition)
                .find());
        assertTrue(Pattern.compile("todo_status\\s+VARCHAR\\(32\\)\\s+NOT\\s+NULL\\s+DEFAULT\\s+'none'\\s+COMMENT\\s+'平台待办状态：none无，pending待跟进，completed已完成，canceled已取消'",
                        Pattern.CASE_INSENSITIVE)
                .matcher(followupDefinition)
                .find());
        assertTrue(Pattern.compile("INDEX\\s+idx_commercial_followup_tenant_next\\s+\\(tenant_id,\\s*todo_status,\\s*next_follow_at\\)",
                        Pattern.CASE_INSENSITIVE)
                .matcher(followupDefinition)
                .find());
        assertFalse(Pattern.compile("\\b(crm_follow|customer_follow|invoice_no|tax_no|external_finance|payment_channel)\\b",
                        Pattern.CASE_INSENSITIVE)
                .matcher(followupDefinition)
                .find());
    }

    /**
     * 验证正式商用套餐权益补丁只补结构，不包含清库、删表或截断等高风险语句。
     */
    @Test
    void shouldKeepCommercialPlanEntitlementSchemaPatchDataSafe() throws IOException {
        String sql = resourceSql("db/commercial_plan_entitlement_schema_patch.sql");
        String normalizedSql = normalizedSql(sql);

        assertTrue(sql.contains("CALL add_column_if_missing('billing_plan', 'description'"));
        assertTrue(sql.contains("CALL add_index_if_missing('billing_plan', 'idx_billing_plan_status_sort'"));
        assertTrue(sql.contains("CREATE TABLE IF NOT EXISTS billing_plan_entitlement"));
        assertTrue(sql.contains("UNIQUE KEY uk_plan_entitlement (plan_code, entitlement_code)"));
        assertTrue(sql.contains("INDEX idx_plan_entitlement_type (plan_code, entitlement_type, display_order)"));
        assertTrue(normalizedSql.contains("INDEX idx_billing_plan_status_sort (status, sort_order)"));
        assertFalse(Pattern.compile("\\b(drop\\s+database|drop\\s+table|truncate|delete\\s+from)\\b",
                        Pattern.CASE_INSENSITIVE)
                .matcher(sql)
                .find());
    }

    /**
     * 验证正式商用限额豁免补丁只创建短期豁免表，不包含清空、删除或真实支付字段。
     */
    @Test
    void shouldKeepCommercialLimitExemptionSchemaPatchDataSafe() throws IOException {
        String sql = resourceSql("db/commercial_limit_exemption_schema_patch.sql");

        assertTrue(sql.contains("CREATE TABLE IF NOT EXISTS billing_commercial_limit_exemption"));
        assertTrue(sql.contains("INDEX idx_commercial_limit_exemption_active (tenant_id, action_code, active, valid_until)"));
        assertFalse(Pattern.compile("\\b(invoice|tax|payment_channel|external_finance|real_invoice)\\b",
                        Pattern.CASE_INSENSITIVE)
                .matcher(sql)
                .find());
        assertFalse(Pattern.compile("\\b(drop\\s+database|drop\\s+table|truncate|delete\\s+from)\\b",
                        Pattern.CASE_INSENSITIVE)
                .matcher(sql)
                .find());
    }

    /**
     * 验证商业跟进补丁只创建平台侧跟进记录表，不包含 CRM 跟进、真实发票、支付或外部财务字段。
     */
    @Test
    void shouldKeepCommercialFollowupSchemaPatchDataSafe() throws IOException {
        String sql = resourceSql("db/commercial_followup_schema_patch.sql");

        assertTrue(sql.contains("CREATE TABLE IF NOT EXISTS billing_commercial_followup"));
        assertTrue(sql.contains("INDEX idx_commercial_followup_tenant_next (tenant_id, todo_status, next_follow_at)"));
        assertFalse(Pattern.compile("\\b(crm_follow|customer_follow|invoice_no|tax_no|external_finance|payment_channel|real_invoice)\\b",
                        Pattern.CASE_INSENSITIVE)
                .matcher(sql)
                .find());
        assertFalse(Pattern.compile("\\b(drop\\s+database|drop\\s+table|truncate|delete\\s+from)\\b",
                        Pattern.CASE_INSENSITIVE)
                .matcher(sql)
                .find());
    }

    /**
     * 验证正式商用订阅模型补丁只补结构，不包含清库、删表或截断等高风险语句。
     */
    @Test
    void shouldKeepCommercialSubscriptionSchemaPatchDataSafe() throws IOException {
        String sql = resourceSql("db/commercial_subscription_schema_patch.sql");
        String normalizedSql = normalizedSql(sql);

        assertTrue(sql.contains("CALL add_column_if_missing('billing_subscription', 'ended_at'"));
        assertTrue(normalizedSql.contains("trial TINYINT(1) NOT NULL DEFAULT 0 COMMENT '是否试用订阅'"));
        assertTrue(sql.contains("CREATE TABLE IF NOT EXISTS billing_subscription_status_history"));
        assertTrue(sql.contains("INDEX idx_subscription_history_tenant (tenant_id, changed_at)"));
        assertFalse(Pattern.compile("\\b(drop\\s+database|drop\\s+table|truncate|delete\\s+from)\\b",
                        Pattern.CASE_INSENSITIVE)
                .matcher(sql)
                .find());
    }

    /**
     * 验证内部账单补丁只创建内部应收表，不包含清空、删除或真实发票税务字段。
     */
    @Test
    void shouldKeepInternalBillSchemaPatchDataSafe() throws IOException {
        String sql = resourceSql("db/internal_bill_schema_patch.sql");

        assertTrue(sql.contains("CREATE TABLE IF NOT EXISTS billing_internal_bill"));
        assertTrue(sql.contains("INDEX idx_internal_bill_tenant_status (tenant_id, status, period_end)"));
        assertFalse(Pattern.compile("\\b(invoice|tax|payment_channel|external_finance|real_invoice)\\b",
                        Pattern.CASE_INSENSITIVE)
                .matcher(sql)
                .find());
        assertFalse(Pattern.compile("\\b(drop\\s+database|drop\\s+table|truncate|delete\\s+from)\\b",
                        Pattern.CASE_INSENSITIVE)
                .matcher(sql)
                .find());
    }

    /**
     * 验证异常订单处理历史独立成表，避免只在订单主表保留最后一次人工处理结果。
     */
    @Test
    void shouldPersistBillingOrderHandlingRecordTable() throws IOException {
        String handlingDefinition = tableDefinition("billing_order_handling_record", "订单处理历史表");

        assertTrue(Pattern.compile("tenant_id\\s+BIGINT\\s+NOT\\s+NULL\\s+COMMENT\\s+'租户ID'", Pattern.CASE_INSENSITIVE)
                .matcher(handlingDefinition)
                .find());
        assertTrue(Pattern.compile("order_no\\s+VARCHAR\\(64\\)\\s+NOT\\s+NULL\\s+COMMENT\\s+'订单号'", Pattern.CASE_INSENSITIVE)
                .matcher(handlingDefinition)
                .find());
        assertTrue(Pattern.compile("handling_status\\s+VARCHAR\\(32\\)\\s+NOT\\s+NULL\\s+COMMENT\\s+'处理结果：resolved已处理，ignored忽略'", Pattern.CASE_INSENSITIVE)
                .matcher(handlingDefinition)
                .find());
        assertTrue(Pattern.compile("handling_note\\s+VARCHAR\\(255\\)\\s+NOT\\s+NULL\\s+COMMENT\\s+'处理说明'", Pattern.CASE_INSENSITIVE)
                .matcher(handlingDefinition)
                .find());
        assertTrue(Pattern.compile("operator_user_id\\s+BIGINT\\s+NOT\\s+NULL\\s+COMMENT\\s+'操作人用户ID'", Pattern.CASE_INSENSITIVE)
                .matcher(handlingDefinition)
                .find());
        assertTrue(Pattern.compile("INDEX\\s+idx_order_handling_order_no\\s+\\(order_no,\\s*created_at\\)", Pattern.CASE_INSENSITIVE)
                .matcher(handlingDefinition)
                .find());
    }

    /**
     * 验证退款记录独立成表，人工退款必须绑定订单、租户、金额、原因、状态和操作人。
     */
    @Test
    void shouldPersistBillingRefundRecordTable() throws IOException {
        String refundDefinition = tableDefinition("billing_refund_record", "订单退款记录表");

        assertTrue(Pattern.compile("tenant_id\\s+BIGINT\\s+NOT\\s+NULL\\s+COMMENT\\s+'租户ID'", Pattern.CASE_INSENSITIVE)
                .matcher(refundDefinition)
                .find());
        assertTrue(Pattern.compile("order_no\\s+VARCHAR\\(64\\)\\s+NOT\\s+NULL\\s+COMMENT\\s+'订单号'", Pattern.CASE_INSENSITIVE)
                .matcher(refundDefinition)
                .find());
        assertTrue(Pattern.compile("refund_amount_cent\\s+INT\\s+NOT\\s+NULL\\s+COMMENT\\s+'退款金额分'", Pattern.CASE_INSENSITIVE)
                .matcher(refundDefinition)
                .find());
        assertTrue(Pattern.compile("refund_status\\s+VARCHAR\\(32\\)\\s+NOT\\s+NULL\\s+COMMENT\\s+'退款状态：succeeded成功，failed失败'", Pattern.CASE_INSENSITIVE)
                .matcher(refundDefinition)
                .find());
        assertTrue(Pattern.compile("reason\\s+VARCHAR\\(255\\)\\s+NOT\\s+NULL\\s+COMMENT\\s+'退款原因'", Pattern.CASE_INSENSITIVE)
                .matcher(refundDefinition)
                .find());
        assertTrue(Pattern.compile("operator_user_id\\s+BIGINT\\s+NOT\\s+NULL\\s+COMMENT\\s+'操作人用户ID'", Pattern.CASE_INSENSITIVE)
                .matcher(refundDefinition)
                .find());
        assertTrue(Pattern.compile("INDEX\\s+idx_refund_order_no\\s+\\(order_no\\)", Pattern.CASE_INSENSITIVE)
                .matcher(refundDefinition)
                .find());
        assertTrue(Pattern.compile("INDEX\\s+idx_refund_tenant_created\\s+\\(tenant_id,\\s*created_at\\)", Pattern.CASE_INSENSITIVE)
                .matcher(refundDefinition)
                .find());
    }

    /**
     * 验证支付回调记录包含回调唯一键和对账状态，便于重复回调与终态拒绝回调后续排查。
     */
    @Test
    void shouldPersistPaymentCallbackReconciliationFields() throws IOException {
        String callbackDefinition = tableDefinition("billing_payment_callback", "支付回调记录表");

        assertTrue(Pattern.compile("callback_key\\s+VARCHAR\\(255\\)\\s+NOT\\s+NULL\\s+COMMENT\\s+'回调唯一键'",
                        Pattern.CASE_INSENSITIVE)
                .matcher(callbackDefinition)
                .find());
        assertTrue(Pattern.compile("reconciliation_status\\s+VARCHAR\\(32\\)\\s+NOT\\s+NULL\\s+DEFAULT\\s+'pending'\\s+COMMENT\\s+'对账状态：matched匹配，duplicate重复，conflict冲突，pending待核对'",
                        Pattern.CASE_INSENSITIVE)
                .matcher(callbackDefinition)
                .find());
        assertTrue(Pattern.compile("UNIQUE\\s+KEY\\s+uk_callback_key\\s+\\(callback_key\\)", Pattern.CASE_INSENSITIVE)
                .matcher(callbackDefinition)
                .find());
        assertTrue(Pattern.compile("UNIQUE\\s+KEY\\s+uk_payment_provider_trade\\s+\\(channel,\\s*provider_trade_no\\)",
                        Pattern.CASE_INSENSITIVE)
                .matcher(callbackDefinition)
                .find());
        assertTrue(Pattern.compile("INDEX\\s+idx_reconciliation_status\\s+\\(reconciliation_status,\\s*created_at\\)",
                        Pattern.CASE_INSENSITIVE)
                .matcher(callbackDefinition)
                .find());
    }

    /**
     * 验证 CRM 独立联系人表包含租户和客户边界字段，联系人读写必须能按租户隔离。
     */
    @Test
    void shouldPersistCrmContactTableWithTenantBoundary() throws IOException {
        String contactDefinition = tableDefinition("crm_contact", "CRM联系人表");

        assertTrue(Pattern.compile("tenant_id\\s+BIGINT\\s+NOT\\s+NULL\\s+COMMENT\\s+'租户ID'", Pattern.CASE_INSENSITIVE)
                .matcher(contactDefinition)
                .find());
        assertTrue(Pattern.compile("customer_id\\s+BIGINT\\s+NOT\\s+NULL\\s+COMMENT\\s+'客户ID'", Pattern.CASE_INSENSITIVE)
                .matcher(contactDefinition)
                .find());
        assertTrue(Pattern.compile("INDEX\\s+idx_tenant_customer\\s+\\(tenant_id,\\s*customer_id\\)", Pattern.CASE_INSENSITIVE)
                .matcher(contactDefinition)
                .find());
        assertTrue(Pattern.compile("decision_role\\s+VARCHAR\\(32\\)\\s+NULL\\s+COMMENT\\s+'决策角色'", Pattern.CASE_INSENSITIVE)
                .matcher(contactDefinition)
                .find());
        assertTrue(Pattern.compile("decision_relation\\s+VARCHAR\\(64\\)\\s+NULL\\s+COMMENT\\s+'决策关系'", Pattern.CASE_INSENSITIVE)
                .matcher(contactDefinition)
                .find());
        assertTrue(Pattern.compile("influence_level\\s+VARCHAR\\(32\\)\\s+NULL\\s+COMMENT\\s+'影响力等级'", Pattern.CASE_INSENSITIVE)
                .matcher(contactDefinition)
                .find());
        assertTrue(Pattern.compile("is_key_contact\\s+TINYINT\\(1\\)\\s+NOT\\s+NULL\\s+DEFAULT\\s+0\\s+COMMENT\\s+'是否关键联系人'", Pattern.CASE_INSENSITIVE)
                .matcher(contactDefinition)
                .find());
        assertTrue(Pattern.compile("department\\s+VARCHAR\\(64\\)\\s+NULL\\s+COMMENT\\s+'所属部门'", Pattern.CASE_INSENSITIVE)
                .matcher(contactDefinition)
                .find());
        assertTrue(Pattern.compile("remark\\s+VARCHAR\\(255\\)\\s+NULL\\s+COMMENT\\s+'联系人备注'", Pattern.CASE_INSENSITIVE)
                .matcher(contactDefinition)
                .find());
    }

    /**
     * 验证旧库支付安全补丁只增加回调唯一约束，不删除或清空历史支付记录。
     */
    @Test
    void shouldPatchPaymentCallbackUniqueConstraintsWithoutDataLoss() throws IOException {
        String patchSql = resourceSql("db/payment_security_schema_patch.sql");
        String normalized = normalizedSql(patchSql);

        assertTrue(patchSql.contains("'uk_callback_key'"));
        assertTrue(patchSql.contains("'uk_payment_provider_trade'"));
        assertTrue(normalized.contains("UNIQUE INDEX uk_callback_key (callback_key)"));
        assertTrue(normalized.contains("UNIQUE INDEX uk_payment_provider_trade (channel, provider_trade_no)"));
        assertFalse(Pattern.compile("\\b(delete\\s+from|truncate\\s+table|drop\\s+table)\\b",
                        Pattern.CASE_INSENSITIVE)
                .matcher(normalized)
                .find());
    }

    /**
     * 验证租户业务配置中心基础表持久化分类、键、值、启用状态、版本和来源，支持平台默认与租户覆盖。
     */
    @Test
    void shouldPersistTenantBusinessConfigCenterTables() throws IOException {
        String configDefinition = tableDefinition("crm_tenant_business_config", "租户业务配置中心表");
        String dictionaryDefinition = tableDefinition("crm_tenant_dictionary_item", "租户业务字典项表");
        String stageDefinition = tableDefinition("crm_tenant_stage_config", "租户阶段配置表");
        String fieldDefinition = tableDefinition("crm_tenant_field_config", "租户字段显示配置表");

        assertTrue(Pattern.compile("tenant_id\\s+BIGINT\\s+NULL\\s+COMMENT\\s+'租户ID，NULL表示平台默认配置'", Pattern.CASE_INSENSITIVE)
                .matcher(configDefinition)
                .find());
        assertTrue(configDefinition.contains("config_category VARCHAR(64) NOT NULL COMMENT '配置分类'"));
        assertTrue(configDefinition.contains("config_key VARCHAR(128) NOT NULL COMMENT '配置键'"));
        assertTrue(configDefinition.contains("config_value TEXT NOT NULL COMMENT '配置值'"));
        assertTrue(configDefinition.contains("enabled TINYINT NOT NULL DEFAULT 1 COMMENT '是否启用'"));
        assertTrue(configDefinition.contains("version INT NOT NULL DEFAULT 1 COMMENT '配置版本'"));
        assertTrue(configDefinition.contains("config_source VARCHAR(32) NOT NULL DEFAULT 'tenant' COMMENT '配置来源：platform平台默认，tenant租户覆盖'"));
        assertTrue(Pattern.compile("UNIQUE\\s+KEY\\s+uk_tenant_config_key\\s+\\(tenant_id,\\s*config_category,\\s*config_key\\)", Pattern.CASE_INSENSITIVE)
                .matcher(configDefinition)
                .find());
        assertTrue(dictionaryDefinition.contains("dictionary_type VARCHAR(64) NOT NULL COMMENT '字典类型'"));
        assertTrue(dictionaryDefinition.contains("item_code VARCHAR(64) NOT NULL COMMENT '字典项编码'"));
        assertTrue(dictionaryDefinition.contains("built_in TINYINT NOT NULL DEFAULT 0 COMMENT '是否系统内置'"));
        assertTrue(stageDefinition.contains("stage_group VARCHAR(64) NOT NULL COMMENT '阶段分组'"));
        assertTrue(stageDefinition.contains("default_stage TINYINT NOT NULL DEFAULT 0 COMMENT '是否默认阶段'"));
        assertTrue(fieldDefinition.contains("field_code VARCHAR(128) NOT NULL COMMENT '字段编码'"));
        assertTrue(fieldDefinition.contains("default_hidden TINYINT NOT NULL DEFAULT 0 COMMENT '是否默认隐藏'"));
        assertTrue(fieldDefinition.contains("sensitive_field TINYINT NOT NULL DEFAULT 0 COMMENT '是否敏感字段'"));
    }

    /**
     * 验证租户自动编号规则和业务对象编号字段持久化，确保客户、合同、工单和拜访计划编号按租户唯一。
     */
    @Test
    void shouldPersistTenantNumberingRulesAndBusinessNumbers() throws IOException {
        String customerDefinition = tableDefinition("crm_customer", "CRM客户表");
        String contractDefinition = tableDefinition("crm_contract", "CRM合同记录表");
        String ticketDefinition = tableDefinition("crm_ticket", "CRM客户工单表");
        String visitDefinition = tableDefinition("crm_visit_plan", "CRM拜访计划表");
        String ruleDefinition = tableDefinition("crm_tenant_numbering_rule", "租户自动编号规则表");

        assertTrue(customerDefinition.contains("customer_no VARCHAR(64) NOT NULL COMMENT '客户编号'"));
        assertTrue(Pattern.compile("UNIQUE\\s+KEY\\s+uk_tenant_customer_no\\s+\\(tenant_id,\\s*customer_no\\)",
                        Pattern.CASE_INSENSITIVE)
                .matcher(customerDefinition)
                .find());
        assertTrue(Pattern.compile("UNIQUE\\s+KEY\\s+uk_tenant_contract_no\\s+\\(tenant_id,\\s*contract_no\\)",
                        Pattern.CASE_INSENSITIVE)
                .matcher(contractDefinition)
                .find());
        assertTrue(Pattern.compile("contract_type\\s+VARCHAR\\(32\\)\\s+NULL\\s+COMMENT\\s+'合同类型编码'",
                        Pattern.CASE_INSENSITIVE)
                .matcher(contractDefinition)
                .find());
        assertTrue(Pattern.compile("owner_user_id\\s+BIGINT\\s+NOT\\s+NULL\\s+COMMENT\\s+'负责人用户ID'",
                        Pattern.CASE_INSENSITIVE)
                .matcher(contractDefinition)
                .find());
        assertTrue(Pattern.compile("remark\\s+VARCHAR\\(500\\)\\s+NULL\\s+COMMENT\\s+'合同备注'",
                        Pattern.CASE_INSENSITIVE)
                .matcher(contractDefinition)
                .find());
        assertTrue(ticketDefinition.contains("ticket_no VARCHAR(64) NOT NULL COMMENT '工单编号'"));
        assertTrue(Pattern.compile("UNIQUE\\s+KEY\\s+uk_tenant_ticket_no\\s+\\(tenant_id,\\s*ticket_no\\)",
                        Pattern.CASE_INSENSITIVE)
                .matcher(ticketDefinition)
                .find());
        assertTrue(visitDefinition.contains("visit_no VARCHAR(64) NOT NULL COMMENT '拜访计划编号'"));
        assertTrue(Pattern.compile("UNIQUE\\s+KEY\\s+uk_tenant_visit_no\\s+\\(tenant_id,\\s*visit_no\\)",
                        Pattern.CASE_INSENSITIVE)
                .matcher(visitDefinition)
                .find());
        assertTrue(ruleDefinition.contains("object_type VARCHAR(32) NOT NULL COMMENT '编号对象类型'"));
        assertTrue(ruleDefinition.contains("prefix VARCHAR(32) NOT NULL COMMENT '编号前缀'"));
        assertTrue(ruleDefinition.contains("date_pattern VARCHAR(16) NOT NULL COMMENT '日期片段格式'"));
        assertTrue(ruleDefinition.contains("sequence_value INT NOT NULL DEFAULT 0 COMMENT '当前序列值'"));
        assertTrue(ruleDefinition.contains("min_width INT NOT NULL DEFAULT 4 COMMENT '序列最小位数'"));
        assertTrue(Pattern.compile("UNIQUE\\s+KEY\\s+uk_tenant_numbering_object\\s+\\(tenant_id,\\s*object_type\\)",
                        Pattern.CASE_INSENSITIVE)
                .matcher(ruleDefinition)
                .find());
    }

    /**
     * 验证用户账号表包含会话版本和凭证更新时间，JWT 可用这两个字段主动失效旧会话。
     */
    @Test
    void shouldPersistUserSessionVersionFields() throws IOException {
        String userDefinition = tableDefinition("sys_user", "系统用户表");

        assertTrue(Pattern.compile("session_version\\s+BIGINT\\s+NOT\\s+NULL\\s+DEFAULT\\s+0\\s+COMMENT\\s+'会话版本号'",
                        Pattern.CASE_INSENSITIVE)
                .matcher(userDefinition)
                .find());
        assertTrue(Pattern.compile("credentials_updated_at\\s+DATETIME\\s+NOT\\s+NULL\\s+DEFAULT\\s+CURRENT_TIMESTAMP\\s+COMMENT\\s+'凭证更新时间'",
                        Pattern.CASE_INSENSITIVE)
                .matcher(userDefinition)
                .find());
        assertTrue(Pattern.compile("INDEX\\s+idx_user_session_version\\s+\\(id,\\s*session_version\\)",
                        Pattern.CASE_INSENSITIVE)
                .matcher(userDefinition)
                .find());
    }

    /**
     * 验证旧库会话版本补丁只补齐 sys_user 字段和索引，不清空或删除任何账号数据。
     */
    @Test
    void shouldPatchUserSessionVersionFieldsForExistingDatabase() throws IOException {
        String patchSql = resourceSql("db/user_session_version_schema_patch.sql");
        String normalizedSql = normalizedSql(patchSql);

        assertTrue(patchSql.contains("CALL add_column_if_missing('sys_user', 'session_version'"));
        assertTrue(patchSql.contains("CALL add_column_if_missing('sys_user', 'credentials_updated_at'"));
        assertTrue(patchSql.contains("CALL add_index_if_missing('sys_user', 'idx_user_session_version'"));
        assertTrue(normalizedSql.contains("session_version BIGINT NOT NULL DEFAULT 0 COMMENT '会话版本号'"));
        assertTrue(normalizedSql.contains("credentials_updated_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '凭证更新时间'"));
        assertTrue(normalizedSql.contains("INDEX idx_user_session_version (id, session_version)"));
        assertFalse(Pattern.compile("\\b(drop\\s+database|drop\\s+table|truncate|delete\\s+from)\\b",
                        Pattern.CASE_INSENSITIVE)
                .matcher(patchSql)
                .find());
    }

    /**
     * 验证审计日志包含结构化对象和风险等级字段，支持高风险动作按对象追踪。
     */
    @Test
    void shouldPersistStructuredAuditObjectFields() throws IOException {
        String auditLogDefinition = auditLogDefinition();

        assertTrue(Pattern.compile("object_type\\s+VARCHAR\\(32\\)\\s+NULL\\s+COMMENT\\s+'审计对象类型'",
                        Pattern.CASE_INSENSITIVE)
                .matcher(auditLogDefinition)
                .find());
        assertTrue(Pattern.compile("object_id\\s+BIGINT\\s+NULL\\s+COMMENT\\s+'审计对象ID'",
                        Pattern.CASE_INSENSITIVE)
                .matcher(auditLogDefinition)
                .find());
        assertTrue(Pattern.compile("risk_level\\s+VARCHAR\\(16\\)\\s+NOT\\s+NULL\\s+DEFAULT\\s+'normal'",
                        Pattern.CASE_INSENSITIVE)
                .matcher(auditLogDefinition)
                .find());
        assertTrue(Pattern.compile("INDEX\\s+idx_audit_object\\s+\\(tenant_id,\\s*object_type,\\s*object_id,\\s*created_at\\)",
                        Pattern.CASE_INSENSITIVE)
                .matcher(auditLogDefinition)
                .find());
    }

    /**
     * 验证旧库审计日志补丁包含对象和风险字段，避免增量环境缺列导致登录失败审计写入异常。
     */
    @Test
    void shouldPatchStructuredAuditObjectFieldsForExistingDatabase() throws IOException {
        String patchSql = resourceSql("db/audit_log_structured_schema_patch.sql");
        String normalizedSql = normalizedSql(patchSql);

        assertTrue(patchSql.contains("CALL add_column_if_missing('audit_log', 'object_type'"));
        assertTrue(patchSql.contains("CALL add_column_if_missing('audit_log', 'object_id'"));
        assertTrue(patchSql.contains("CALL add_column_if_missing('audit_log', 'risk_level'"));
        assertTrue(patchSql.contains("CALL add_index_if_missing('audit_log', 'idx_audit_object'"));
        assertTrue(normalizedSql.contains("object_type VARCHAR(32) NULL COMMENT '审计对象类型'"));
        assertTrue(normalizedSql.contains("object_id BIGINT NULL COMMENT '审计对象ID'"));
        assertTrue(normalizedSql.contains("risk_level VARCHAR(16) NOT NULL DEFAULT 'normal'"));
        assertTrue(normalizedSql.contains("INDEX idx_audit_object (tenant_id, object_type, object_id, created_at)"));
    }

    /**
     * 验证 CRM 扩展治理结构补丁覆盖旧库缺失的表和字段，避免销售后台菜单因实体字段缺失批量报错。
     */
    @Test
    void shouldPatchCrmExtendedGovernanceSchemaForExistingDatabase() throws IOException {
        String patchSql = resourceSql("db/crm_extended_governance_schema_patch.sql");
        String normalizedSql = normalizedSql(patchSql);

        assertTrue(patchSql.contains("CREATE TABLE IF NOT EXISTS crm_custom_field_definition"));
        assertTrue(patchSql.contains("CREATE TABLE IF NOT EXISTS crm_custom_field_value"));
        assertTrue(patchSql.contains("CREATE TABLE IF NOT EXISTS crm_customer_collaborator"));
        assertTrue(patchSql.contains("CREATE TABLE IF NOT EXISTS crm_object_sharing"));
        assertTrue(patchSql.contains("CALL add_column_if_missing('tenant_department', 'manager_user_id'"));
        assertTrue(patchSql.contains("CALL add_index_if_missing('tenant_department', 'idx_tenant_manager'"));
        assertTrue(normalizedSql.contains("manager_user_id BIGINT NULL COMMENT '部门负责人用户ID'"));
        assertTrue(normalizedSql.contains("sort_order INT NOT NULL DEFAULT 0 COMMENT '排序号'"));
        assertTrue(patchSql.contains("CREATE TABLE IF NOT EXISTS crm_object_tag"));
        assertTrue(patchSql.contains("CREATE TABLE IF NOT EXISTS crm_recycle_bin_record"));
        assertTrue(patchSql.contains("CREATE TABLE IF NOT EXISTS crm_tag"));
        assertTrue(patchSql.contains("CREATE TABLE IF NOT EXISTS crm_user_view_preference"));
        assertTrue(patchSql.contains("CREATE TABLE IF NOT EXISTS platform_usage_event"));
        assertTrue(patchSql.contains("'crm_member_sales_target'"));
        assertTrue(patchSql.contains("'target_period_type'"));
        assertTrue(patchSql.contains("'target_period_key'"));
        assertTrue(patchSql.contains("'crm_opportunity'"));
        assertTrue(patchSql.contains("'lost_competitor'"));
        assertTrue(patchSql.contains("'lost_review'"));
        assertTrue(patchSql.contains("'lost_next_step'"));
        assertFalse(Pattern.compile("\\b(drop\\s+database|drop\\s+table|truncate|delete\\s+from)\\b",
                        Pattern.CASE_INSENSITIVE)
                .matcher(patchSql)
                .find());
    }

    /**
     * 验证商机关闭复盘补丁只新增结构化关闭字段，旧库可无损升级到输赢单复盘口径。
     */
    @Test
    void shouldPatchOpportunityCloseReviewSchemaForExistingDatabase() throws IOException {
        String patchSql = resourceSql("db/crm_opportunity_close_review_schema_patch.sql");
        String normalizedSql = normalizedSql(patchSql);

        assertTrue(patchSql.contains("'crm_opportunity'"));
        assertTrue(patchSql.contains("'crm_opportunity_stage_history'"));
        assertTrue(patchSql.contains("'close_type'"));
        assertTrue(patchSql.contains("'close_reason'"));
        assertTrue(patchSql.contains("'close_next_step'"));
        assertTrue(normalizedSql.contains("close_type VARCHAR(32) NULL COMMENT '关闭类型：won赢单，lost输单，invalid无效关闭'"));
        assertTrue(normalizedSql.contains("close_next_step VARCHAR(500) NULL COMMENT '关闭下一步动作'"));
        assertFalse(Pattern.compile("\\b(drop\\s+database|drop\\s+table|truncate|delete\\s+from)\\b",
                        Pattern.CASE_INSENSITIVE)
                .matcher(patchSql)
                .find());
    }

    /**
     * 验证商机预测提交和快照表持久化提交范围、金额区间、修正链路和商机预测明细。
     */
    @Test
    void shouldCreateOpportunityForecastCommitAndSnapshotTables() throws IOException {
        String commitDefinition = tableDefinition("crm_opportunity_forecast_commit", "商机预测提交表");
        String snapshotDefinition = tableDefinition("crm_opportunity_forecast_snapshot", "商机预测快照表");
        String normalizedCommit = normalizedSql(commitDefinition);
        String normalizedSnapshot = normalizedSql(snapshotDefinition);

        assertTrue(normalizedCommit.contains("period_type VARCHAR(16) NOT NULL COMMENT '预测周期类型：month月，quarter季，year年'"));
        assertTrue(normalizedCommit.contains("period_key VARCHAR(16) NOT NULL COMMENT '预测周期键，如2026-06、2026-Q2或2026'"));
        assertTrue(normalizedCommit.contains("scope_type VARCHAR(16) NOT NULL COMMENT '提交范围：owner个人，department部门，tenant租户'"));
        assertTrue(normalizedCommit.contains("commit_amount_cent BIGINT NOT NULL DEFAULT 0 COMMENT '提交承诺金额，单位分'"));
        assertTrue(normalizedCommit.contains("best_case_amount_cent BIGINT NOT NULL DEFAULT 0 COMMENT '最佳预测金额，单位分'"));
        assertTrue(normalizedCommit.contains("conservative_amount_cent BIGINT NOT NULL DEFAULT 0 COMMENT '保守预测金额，单位分'"));
        assertTrue(normalizedCommit.contains("revision_status VARCHAR(16) NOT NULL DEFAULT 'current' COMMENT '修正状态：current当前，revised已修正'"));
        assertTrue(Pattern.compile("INDEX\\s+idx_forecast_commit_scope\\s+\\(tenant_id,\\s*period_type,\\s*period_key,\\s*scope_type,\\s*owner_user_id,\\s*department_id\\)",
                        Pattern.CASE_INSENSITIVE)
                .matcher(commitDefinition)
                .find());
        assertTrue(Pattern.compile("INDEX\\s+idx_forecast_commit_submitter\\s+\\(tenant_id,\\s*submitted_by,\\s*submitted_at\\)",
                        Pattern.CASE_INSENSITIVE)
                .matcher(commitDefinition)
                .find());

        assertTrue(normalizedSnapshot.contains("forecast_commit_id BIGINT NOT NULL COMMENT '预测提交ID'"));
        assertTrue(normalizedSnapshot.contains("opportunity_id BIGINT NOT NULL COMMENT '商机ID'"));
        assertTrue(normalizedSnapshot.contains("win_probability INT NOT NULL DEFAULT 0 COMMENT '提交时阶段赢率百分比'"));
        assertTrue(normalizedSnapshot.contains("forecast_amount_cent BIGINT NOT NULL DEFAULT 0 COMMENT '提交时预测金额，单位分'"));
        assertTrue(Pattern.compile("INDEX\\s+idx_forecast_snapshot_commit\\s+\\(forecast_commit_id,\\s*opportunity_id\\)",
                        Pattern.CASE_INSENSITIVE)
                .matcher(snapshotDefinition)
                .find());
        assertTrue(Pattern.compile("INDEX\\s+idx_forecast_snapshot_tenant_period\\s+\\(tenant_id,\\s*period_type,\\s*period_key,\\s*owner_user_id\\)",
                        Pattern.CASE_INSENSITIVE)
                .matcher(snapshotDefinition)
                .find());
    }

    /**
     * 验证商机预测提交补丁可幂等创建新表，并且不包含清空或删除数据的危险语句。
     */
    @Test
    void shouldPatchOpportunityForecastSchemaForExistingDatabase() throws IOException {
        String patchSql = resourceSql("db/crm_opportunity_forecast_schema_patch.sql");
        String normalizedSql = normalizedSql(patchSql);

        assertTrue(patchSql.contains("CREATE TABLE IF NOT EXISTS crm_opportunity_forecast_commit"));
        assertTrue(patchSql.contains("CREATE TABLE IF NOT EXISTS crm_opportunity_forecast_snapshot"));
        assertTrue(normalizedSql.contains("revision_status VARCHAR(16) NOT NULL DEFAULT 'current' COMMENT '修正状态：current当前，revised已修正'"));
        assertTrue(normalizedSql.contains("forecast_amount_cent BIGINT NOT NULL DEFAULT 0 COMMENT '提交时预测金额，单位分'"));
        assertTrue(patchSql.contains("INDEX idx_forecast_commit_scope"));
        assertTrue(patchSql.contains("INDEX idx_forecast_snapshot_commit"));
        assertFalse(Pattern.compile("\\b(drop\\s+database|drop\\s+table|truncate|delete\\s+from)\\b",
                        Pattern.CASE_INSENSITIVE)
                .matcher(patchSql)
                .find());
    }

    /**
     * 验证 CRM 联系人表在数据库层限制同一租户同一客户只能有一个主联系人，同时允许多个非主联系人。
     */
    @Test
    void shouldProtectSinglePrimaryContactPerTenantCustomerInDatabase() throws IOException {
        String contactDefinition = tableDefinition("crm_contact", "CRM联系人表");

        assertTrue(Pattern.compile("primary_customer_id\\s+BIGINT\\s+GENERATED\\s+ALWAYS\\s+AS\\s+\\(\\s*CASE\\s+WHEN\\s+is_primary\\s*=\\s*1\\s+THEN\\s+customer_id\\s+ELSE\\s+NULL\\s+END\\s*\\)\\s+STORED\\s+COMMENT\\s+'主联系人客户ID'",
                        Pattern.CASE_INSENSITIVE)
                .matcher(contactDefinition)
                .find());
        assertTrue(Pattern.compile("UNIQUE\\s+KEY\\s+uk_tenant_primary_contact\\s+\\(tenant_id,\\s*primary_customer_id\\)",
                        Pattern.CASE_INSENSITIVE)
                .matcher(contactDefinition)
                .find());
    }

    /**
     * 验证客户表持久化客户画像字段，客户列表、详情和导出才能使用统一数据来源。
     */
    @Test
    void shouldPersistCustomerProfileFields() throws IOException {
        String customerDefinition = tableDefinition("crm_customer", "CRM客户表");

        assertTrue(Pattern.compile("parent_customer_id\\s+BIGINT\\s+NULL\\s+COMMENT\\s+'上级客户ID'", Pattern.CASE_INSENSITIVE)
                .matcher(customerDefinition)
                .find());
        assertTrue(Pattern.compile("industry\\s+VARCHAR\\(64\\)\\s+NULL\\s+COMMENT\\s+'客户行业'", Pattern.CASE_INSENSITIVE)
                .matcher(customerDefinition)
                .find());
        assertTrue(Pattern.compile("region\\s+VARCHAR\\(64\\)\\s+NULL\\s+COMMENT\\s+'客户地区'", Pattern.CASE_INSENSITIVE)
                .matcher(customerDefinition)
                .find());
        assertTrue(Pattern.compile("company_size\\s+VARCHAR\\(64\\)\\s+NULL\\s+COMMENT\\s+'客户规模'", Pattern.CASE_INSENSITIVE)
                .matcher(customerDefinition)
                .find());
        assertTrue(Pattern.compile("customer_type\\s+VARCHAR\\(32\\)\\s+NULL\\s+COMMENT\\s+'客户类型'", Pattern.CASE_INSENSITIVE)
                .matcher(customerDefinition)
                .find());
        assertTrue(Pattern.compile("lifecycle_stage\\s+VARCHAR\\(32\\)\\s+NULL\\s+COMMENT\\s+'生命周期阶段'", Pattern.CASE_INSENSITIVE)
                .matcher(customerDefinition)
                .find());
        assertTrue(Pattern.compile("source\\s+VARCHAR\\(64\\)\\s+NULL\\s+COMMENT\\s+'客户来源'", Pattern.CASE_INSENSITIVE)
                .matcher(customerDefinition)
                .find());
        assertTrue(Pattern.compile("last_deal_at\\s+DATETIME\\s+NULL\\s+COMMENT\\s+'最近成交时间'", Pattern.CASE_INSENSITIVE)
                .matcher(customerDefinition)
                .find());
        assertTrue(Pattern.compile("health_status\\s+VARCHAR\\(32\\)\\s+NULL\\s+COMMENT\\s+'客户健康状态'", Pattern.CASE_INSENSITIVE)
                .matcher(customerDefinition)
                .find());
        assertTrue(Pattern.compile("address\\s+VARCHAR\\(255\\)\\s+NULL\\s+COMMENT\\s+'客户地址'", Pattern.CASE_INSENSITIVE)
                .matcher(customerDefinition)
                .find());
        assertTrue(Pattern.compile("INDEX\\s+idx_tenant_lifecycle\\s+\\(tenant_id,\\s*lifecycle_stage\\)", Pattern.CASE_INSENSITIVE)
                .matcher(customerDefinition)
                .find());
        assertTrue(Pattern.compile("INDEX\\s+idx_tenant_parent_customer\\s+\\(tenant_id,\\s*parent_customer_id\\)", Pattern.CASE_INSENSITIVE)
                .matcher(customerDefinition)
                .find());
    }

    /**
     * 验证高级报表和客户关系网络结构存在，支撑交叉分析、快照、集团客户和决策链。
     */
    @Test
    void shouldPersistAdvancedReportAndRelationshipTables() throws IOException {
        String customerRelationshipDefinition = tableDefinition("crm_customer_relationship", "CRM客户关系表");
        String contactRelationshipDefinition = tableDefinition("crm_contact_relationship", "CRM联系人关系表");
        String reportSnapshotDefinition = tableDefinition("crm_report_snapshot", "CRM报表快照表");

        assertTrue(customerRelationshipDefinition.contains("from_customer_id BIGINT NOT NULL COMMENT '来源客户ID'"));
        assertTrue(customerRelationshipDefinition.contains("to_customer_id BIGINT NOT NULL COMMENT '目标客户ID'"));
        assertTrue(customerRelationshipDefinition.contains("relation_type VARCHAR(32) NOT NULL COMMENT '关系类型"));
        assertTrue(contactRelationshipDefinition.contains("from_contact_id BIGINT NOT NULL COMMENT '来源联系人ID'"));
        assertTrue(contactRelationshipDefinition.contains("to_contact_id BIGINT NOT NULL COMMENT '目标联系人ID'"));
        assertTrue(contactRelationshipDefinition.contains("relation_type VARCHAR(32) NOT NULL COMMENT '关系类型"));
        assertTrue(reportSnapshotDefinition.contains("metric_result_json TEXT NULL COMMENT '指标结果JSON'"));
        assertTrue(reportSnapshotDefinition.contains("period_type VARCHAR(16) NOT NULL DEFAULT 'month' COMMENT '快照周期类型：day日，week周，month月'"));
        assertTrue(reportSnapshotDefinition.contains("period_key VARCHAR(16) NOT NULL DEFAULT '' COMMENT '快照周期键'"));
        assertTrue(reportSnapshotDefinition.contains("metric_code VARCHAR(64) NOT NULL DEFAULT 'manual' COMMENT '指标编码'"));
        assertTrue(reportSnapshotDefinition.contains("calc_version VARCHAR(32) NOT NULL DEFAULT 'p2-v1' COMMENT '计算口径版本'"));
        assertTrue(reportSnapshotDefinition.contains("snapshot_status VARCHAR(32) NOT NULL DEFAULT 'generated' COMMENT '快照状态：generated已生成，failed失败'"));
        assertTrue(reportSnapshotDefinition.contains("generation_type VARCHAR(32) NOT NULL DEFAULT 'manual' COMMENT '生成方式：manual站内手动，scheduled站内调度'"));
        assertTrue(reportSnapshotDefinition.contains("safe_summary VARCHAR(500) NULL COMMENT '安全摘要'"));
        assertTrue(reportSnapshotDefinition.contains("INDEX idx_tenant_snapshot_generated (tenant_id, report_type, generated_at)"));
        assertTrue(reportSnapshotDefinition.contains("INDEX idx_report_snapshot_period (tenant_id, period_type, period_key, metric_code)"));
        assertTrue(reportSnapshotDefinition.contains("INDEX idx_report_snapshot_status (tenant_id, snapshot_status, generated_at)"));
    }

    /**
     * 验证高级报表和客户关系补丁只做结构增补，不包含高风险清空或删除语句。
     */
    @Test
    void shouldKeepAdvancedReportRelationshipPatchDataSafe() throws IOException {
        String patchSql = resourceSql("db/crm_advanced_report_relationship_schema_patch.sql");

        assertTrue(patchSql.contains("CALL add_column_if_missing('crm_customer', 'parent_customer_id'"));
        assertTrue(patchSql.contains("CALL add_column_if_missing('crm_customer', 'address'"));
        assertTrue(patchSql.contains("CREATE TABLE IF NOT EXISTS crm_customer_relationship"));
        assertTrue(patchSql.contains("CREATE TABLE IF NOT EXISTS crm_contact_relationship"));
        assertTrue(patchSql.contains("CREATE TABLE IF NOT EXISTS crm_report_snapshot"));
        assertTrue(patchSql.contains("CREATE TABLE IF NOT EXISTS crm_visit_plan"));
        assertTrue(patchSql.contains("CREATE TABLE IF NOT EXISTS crm_visit_checkin"));
        assertTrue(patchSql.contains("CREATE TABLE IF NOT EXISTS crm_visit_result"));
        assertTrue(patchSql.contains("CREATE TABLE IF NOT EXISTS integration_api_key"));
        assertTrue(patchSql.contains("CREATE TABLE IF NOT EXISTS integration_webhook_subscription"));
        assertFalse(Pattern.compile("\\b(drop\\s+database|drop\\s+table|truncate|delete\\s+from)\\b",
                        Pattern.CASE_INSENSITIVE)
                .matcher(patchSql)
                .find());
    }

    /**
     * 验证 P2 指标快照补丁只增补字段和索引，不清空或删除旧快照数据。
     */
    @Test
    void shouldKeepReportSnapshotP2SchemaPatchDataSafe() throws IOException {
        String patchSql = resourceSql("db/crm_report_snapshot_p2_schema_patch.sql");
        String normalizedSql = normalizedSql(patchSql);

        assertTrue(patchSql.contains("CALL add_column_if_missing('crm_report_snapshot', 'period_type'"));
        assertTrue(patchSql.contains("CALL add_column_if_missing('crm_report_snapshot', 'period_key'"));
        assertTrue(patchSql.contains("CALL add_column_if_missing('crm_report_snapshot', 'metric_code'"));
        assertTrue(patchSql.contains("CALL add_column_if_missing('crm_report_snapshot', 'calc_version'"));
        assertTrue(patchSql.contains("CALL add_column_if_missing('crm_report_snapshot', 'snapshot_status'"));
        assertTrue(patchSql.contains("CALL add_column_if_missing('crm_report_snapshot', 'generation_type'"));
        assertTrue(patchSql.contains("CALL add_column_if_missing('crm_report_snapshot', 'safe_summary'"));
        assertTrue(normalizedSql.contains("period_type VARCHAR(16) NOT NULL DEFAULT 'month' COMMENT '快照周期类型：day日，week周，month月'"));
        assertTrue(normalizedSql.contains("period_key VARCHAR(16) NOT NULL DEFAULT '' COMMENT '快照周期键'"));
        assertTrue(normalizedSql.contains("metric_code VARCHAR(64) NOT NULL DEFAULT 'manual' COMMENT '指标编码'"));
        assertTrue(normalizedSql.contains("calc_version VARCHAR(32) NOT NULL DEFAULT 'p2-v1' COMMENT '计算口径版本'"));
        assertTrue(patchSql.contains("CALL add_index_if_missing('crm_report_snapshot', 'idx_report_snapshot_period'"));
        assertTrue(patchSql.contains("CALL add_index_if_missing('crm_report_snapshot', 'idx_report_snapshot_status'"));
        assertFalse(Pattern.compile("\\b(drop\\s+database|drop\\s+table|truncate|delete\\s+from)\\b",
                        Pattern.CASE_INSENSITIVE)
                .matcher(patchSql)
                .find());
    }

    /**
     * 验证离线草稿模型保存对象、来源、状态和失败原因，支持移动端表单后续恢复与重试。
     */
    @Test
    void shouldPersistOfflineDraftModelForMobileForms() throws IOException {
        String draftDefinition = tableDefinition("crm_offline_draft", "CRM离线草稿表");

        assertTrue(draftDefinition.contains("tenant_id BIGINT NOT NULL COMMENT '租户ID'"));
        assertTrue(draftDefinition.contains("user_id BIGINT NOT NULL COMMENT '用户ID'"));
        assertTrue(draftDefinition.contains("object_type VARCHAR(32) NOT NULL COMMENT '草稿对象类型：lead客户线索，customer客户，opportunity商机，visit拜访，follow跟进'"));
        assertTrue(draftDefinition.contains("object_id BIGINT NULL COMMENT '关联对象ID，新建对象可为空'"));
        assertTrue(draftDefinition.contains("source_page VARCHAR(128) NOT NULL COMMENT '来源页面'"));
        assertTrue(draftDefinition.contains("draft_content_json TEXT NOT NULL COMMENT '草稿业务内容JSON'"));
        assertTrue(draftDefinition.contains("submit_status VARCHAR(32) NOT NULL DEFAULT 'draft' COMMENT '提交状态：draft草稿，submitting提交中，failed失败，submitted已提交，discarded已放弃'"));
        assertTrue(draftDefinition.contains("failure_reason VARCHAR(500) NULL COMMENT '失败原因摘要'"));
        assertTrue(draftDefinition.contains("last_edited_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '最后编辑时间'"));
        assertTrue(draftDefinition.contains("INDEX idx_offline_draft_tenant_user_status (tenant_id, user_id, submit_status, last_edited_at)"));
        assertTrue(draftDefinition.contains("INDEX idx_offline_draft_object (tenant_id, object_type, object_id, submit_status)"));
    }

    /**
     * 验证离线草稿补丁只创建草稿表，不包含清空或删除业务数据的高风险语句。
     */
    @Test
    void shouldKeepOfflineDraftSchemaPatchDataSafe() throws IOException {
        String sql = resourceSql("db/crm_offline_draft_schema_patch.sql");

        assertTrue(sql.contains("CREATE TABLE IF NOT EXISTS crm_offline_draft"));
        assertTrue(sql.contains("INDEX idx_offline_draft_tenant_user_status (tenant_id, user_id, submit_status, last_edited_at)"));
        assertTrue(sql.contains("INDEX idx_offline_draft_object (tenant_id, object_type, object_id, submit_status)"));
        assertFalse(Pattern.compile("\\b(drop\\s+database|drop\\s+table|truncate|delete\\s+from)\\b",
                        Pattern.CASE_INSENSITIVE)
                .matcher(sql)
                .find());
    }

    /**
     * 验证移动外勤拜访计划和签到结构存在，支撑移动 Web 外勤销售场景。
     */
    @Test
    void shouldPersistVisitPlanAndCheckinTables() throws IOException {
        String planDefinition = tableDefinition("crm_visit_plan", "CRM拜访计划表");
        String checkinDefinition = tableDefinition("crm_visit_checkin", "CRM拜访签到表");

        assertTrue(planDefinition.contains("customer_id BIGINT NOT NULL COMMENT '客户ID'"));
        assertTrue(planDefinition.contains("planned_at DATETIME NOT NULL COMMENT '计划拜访时间'"));
        assertTrue(planDefinition.contains("INDEX idx_tenant_visit_owner_day (tenant_id, owner_user_id, planned_at)"));
        assertTrue(checkinDefinition.contains("visit_plan_id BIGINT NOT NULL COMMENT '拜访计划ID'"));
        assertTrue(checkinDefinition.contains("location_text VARCHAR(255) NOT NULL COMMENT '位置文本'"));
        assertTrue(checkinDefinition.contains("attachment_meta TEXT NULL COMMENT '附件元数据JSON'"));
        assertTrue(checkinDefinition.contains("INDEX idx_tenant_visit_checkin_customer (tenant_id, customer_id, checked_in_at)"));
    }

    /**
     * 验证拜访结果和开放集成底座表存在，支撑移动外勤收口和开放 API。
     */
    @Test
    void shouldPersistVisitResultAndIntegrationTables() throws IOException {
        String resultDefinition = tableDefinition("crm_visit_result", "CRM拜访结果表");
        String apiKeyDefinition = tableDefinition("integration_api_key", "集成API密钥表");
        String usageDefinition = tableDefinition("integration_api_usage_log", "集成API调用日志表");
        String webhookDefinition = tableDefinition("integration_webhook_subscription", "集成Webhook订阅表");
        String deliveryDefinition = tableDefinition("integration_webhook_delivery_log", "集成Webhook投递日志表");

        assertTrue(resultDefinition.contains("result_summary VARCHAR(1000) NOT NULL COMMENT '拜访结果摘要'"));
        assertTrue(apiKeyDefinition.contains("key_hash VARCHAR(128) NOT NULL COMMENT '密钥哈希'"));
        assertTrue(apiKeyDefinition.contains("UNIQUE KEY uk_api_key_hash (key_hash)"));
        assertTrue(usageDefinition.contains("error_message VARCHAR(500) NULL COMMENT '脱敏错误信息'"));
        assertTrue(usageDefinition.contains("INDEX idx_tenant_api_usage (tenant_id, api_key_id, created_at)"));
        assertTrue(webhookDefinition.contains("event_code VARCHAR(64) NOT NULL COMMENT '事件编码'"));
        assertTrue(deliveryDefinition.contains("payload_json TEXT NULL COMMENT '投递载荷JSON'"));
    }

    /**
     * 验证 CRM 跟进任务独立成表，任务必须绑定租户、负责人、截止时间和完成状态。
     */
    @Test
    void shouldPersistCrmFollowTaskTableWithTenantOwnerAndStatus() throws IOException {
        String followTaskDefinition = tableDefinition("crm_follow_task", "CRM跟进任务表");

        assertTrue(Pattern.compile("tenant_id\\s+BIGINT\\s+NOT\\s+NULL\\s+COMMENT\\s+'租户ID'", Pattern.CASE_INSENSITIVE)
                .matcher(followTaskDefinition)
                .find());
        assertTrue(Pattern.compile("owner_user_id\\s+BIGINT\\s+NOT\\s+NULL\\s+COMMENT\\s+'负责人用户ID'", Pattern.CASE_INSENSITIVE)
                .matcher(followTaskDefinition)
                .find());
        assertTrue(Pattern.compile("source_type\\s+VARCHAR\\(32\\)\\s+NOT\\s+NULL\\s+COMMENT\\s+'来源对象类型：lead线索，customer客户，opportunity商机，manual手动'", Pattern.CASE_INSENSITIVE)
                .matcher(followTaskDefinition)
                .find());
        assertTrue(Pattern.compile("due_at\\s+DATETIME\\s+NOT\\s+NULL\\s+COMMENT\\s+'截止时间'", Pattern.CASE_INSENSITIVE)
                .matcher(followTaskDefinition)
                .find());
        assertTrue(Pattern.compile("status\\s+VARCHAR\\(32\\)\\s+NOT\\s+NULL\\s+DEFAULT\\s+'pending'\\s+COMMENT\\s+'状态：pending待完成，completed已完成，closed已关闭'", Pattern.CASE_INSENSITIVE)
                .matcher(followTaskDefinition)
                .find());
        assertTrue(Pattern.compile("completed_at\\s+DATETIME\\s+NULL\\s+COMMENT\\s+'完成时间'", Pattern.CASE_INSENSITIVE)
                .matcher(followTaskDefinition)
                .find());
        assertTrue(Pattern.compile("INDEX\\s+idx_tenant_owner_status_due\\s+\\(tenant_id,\\s*owner_user_id,\\s*status,\\s*due_at\\)", Pattern.CASE_INSENSITIVE)
                .matcher(followTaskDefinition)
                .find());
    }

    /**
     * 验证 CRM 统一活动表和关联对象表存在，后续今日行动、逾期和对象时间线都基于同一活动读模型。
     */
    @Test
    void shouldPersistCrmActivityTablesWithOwnerStatusSourceAndRelations() throws IOException {
        String activityDefinition = tableDefinition("crm_activity", "CRM统一活动表");
        String relationDefinition = tableDefinition("crm_activity_relation", "CRM活动关联对象表");

        assertTrue(activityDefinition.contains("activity_type VARCHAR(64) NOT NULL COMMENT '活动类型'"));
        assertTrue(activityDefinition.contains("primary_object_type VARCHAR(32) NOT NULL COMMENT '主对象类型'"));
        assertTrue(activityDefinition.contains("owner_user_id BIGINT NOT NULL COMMENT '活动负责人用户ID'"));
        assertTrue(activityDefinition.contains("occurred_at DATETIME NULL COMMENT '实际发生时间'"));
        assertTrue(activityDefinition.contains("due_at DATETIME NULL COMMENT '计划或截止时间'"));
        assertTrue(activityDefinition.contains("activity_status VARCHAR(32) NOT NULL DEFAULT 'pending' COMMENT '活动状态：pending待处理，completed已完成，closed已关闭，cancelled已取消'"));
        assertTrue(activityDefinition.contains("source_event_key VARCHAR(128) NOT NULL COMMENT '来源事件幂等键'"));
        assertTrue(activityDefinition.contains("UNIQUE KEY uk_tenant_activity_source_event (tenant_id, source_event_key)"));
        assertTrue(activityDefinition.contains("INDEX idx_tenant_owner_status_due (tenant_id, owner_user_id, activity_status, due_at)"));
        assertTrue(activityDefinition.contains("INDEX idx_tenant_customer_time (tenant_id, customer_id, occurred_at, due_at)"));

        assertTrue(relationDefinition.contains("activity_id BIGINT NOT NULL COMMENT '活动ID'"));
        assertTrue(relationDefinition.contains("object_type VARCHAR(32) NOT NULL COMMENT '关联对象类型'"));
        assertTrue(relationDefinition.contains("relation_role VARCHAR(32) NOT NULL COMMENT '关系角色：primary主对象，customer客户，source来源，context上下文'"));
        assertTrue(relationDefinition.contains("INDEX idx_tenant_activity_relation (tenant_id, activity_id)"));
        assertTrue(relationDefinition.contains("INDEX idx_tenant_object_activity (tenant_id, object_type, object_id, activity_id)"));
        assertTrue(relationDefinition.contains("UNIQUE KEY uk_tenant_activity_object_role (tenant_id, activity_id, object_type, object_id, relation_role)"));
    }

    /**
     * 验证 CRM 活动表补丁只创建活动结构，不包含清空或删除业务数据的高风险语句。
     */
    @Test
    void shouldKeepCrmActivitySchemaPatchDataSafe() throws IOException {
        String sql = resourceSql("db/crm_activity_schema_patch.sql");

        assertTrue(sql.contains("CREATE TABLE IF NOT EXISTS crm_activity"));
        assertTrue(sql.contains("CREATE TABLE IF NOT EXISTS crm_activity_relation"));
        assertTrue(sql.contains("UNIQUE KEY uk_tenant_activity_source_event (tenant_id, source_event_key)"));
        assertTrue(sql.contains("INDEX idx_tenant_owner_status_due (tenant_id, owner_user_id, activity_status, due_at)"));
        assertTrue(sql.contains("INDEX idx_tenant_object_activity (tenant_id, object_type, object_id, activity_id)"));
        assertFalse(Pattern.compile("\\b(drop\\s+database|drop\\s+table|truncate|delete\\s+from)\\b",
                        Pattern.CASE_INSENSITIVE)
                .matcher(sql)
                .find());
    }

    /**
     * 验证租户站内通知表包含接收人、已读状态和来源对象字段，通知中心只能按租户和用户读取。
     */
    @Test
    void shouldPersistTenantNotificationTableWithRecipientReadAndSourceFields() throws IOException {
        String definition = tableDefinition("tenant_notification", "租户站内通知表");

        assertTrue(Pattern.compile("tenant_id\\s+BIGINT\\s+NOT\\s+NULL\\s+COMMENT\\s+'租户ID'",
                        Pattern.CASE_INSENSITIVE)
                .matcher(definition)
                .find());
        assertTrue(Pattern.compile("recipient_user_id\\s+BIGINT\\s+NOT\\s+NULL\\s+COMMENT\\s+'接收人用户ID'",
                        Pattern.CASE_INSENSITIVE)
                .matcher(definition)
                .find());
        assertTrue(Pattern.compile("notification_type\\s+VARCHAR\\(64\\)\\s+NOT\\s+NULL\\s+COMMENT\\s+'通知类型'",
                        Pattern.CASE_INSENSITIVE)
                .matcher(definition)
                .find());
        assertTrue(Pattern.compile("title\\s+VARCHAR\\(128\\)\\s+NOT\\s+NULL\\s+COMMENT\\s+'通知标题'",
                        Pattern.CASE_INSENSITIVE)
                .matcher(definition)
                .find());
        assertTrue(Pattern.compile("content\\s+VARCHAR\\(1000\\)\\s+NULL\\s+COMMENT\\s+'通知内容'",
                        Pattern.CASE_INSENSITIVE)
                .matcher(definition)
                .find());
        assertTrue(Pattern.compile("read_status\\s+VARCHAR\\(32\\)\\s+NOT\\s+NULL\\s+DEFAULT\\s+'unread'\\s+COMMENT\\s+'已读状态：unread未读，read已读'",
                        Pattern.CASE_INSENSITIVE)
                .matcher(definition)
                .find());
        assertTrue(Pattern.compile("source_type\\s+VARCHAR\\(32\\)\\s+NULL\\s+COMMENT\\s+'来源对象类型'",
                        Pattern.CASE_INSENSITIVE)
                .matcher(definition)
                .find());
        assertTrue(Pattern.compile("source_id\\s+BIGINT\\s+NULL\\s+COMMENT\\s+'来源对象ID'",
                        Pattern.CASE_INSENSITIVE)
                .matcher(definition)
                .find());
        assertTrue(Pattern.compile("read_at\\s+DATETIME\\s+NULL\\s+COMMENT\\s+'已读时间'",
                        Pattern.CASE_INSENSITIVE)
                .matcher(definition)
                .find());
        assertTrue(Pattern.compile("INDEX\\s+idx_tenant_recipient_status_created\\s+\\(tenant_id,\\s*recipient_user_id,\\s*read_status,\\s*created_at\\)",
                        Pattern.CASE_INSENSITIVE)
                .matcher(definition)
                .find());
    }

    /**
     * 验证自定义字段定义表按租户和对象类型约束字段编码唯一。
     */
    @Test
    void shouldPersistCustomFieldDefinitionTable() throws IOException {
        String definition = tableDefinition("crm_custom_field_definition", "CRM自定义字段定义表");

        assertTrue(Pattern.compile("tenant_id\\s+BIGINT\\s+NOT\\s+NULL\\s+COMMENT\\s+'租户ID'",
                        Pattern.CASE_INSENSITIVE)
                .matcher(definition)
                .find());
        assertTrue(Pattern.compile("object_type\\s+VARCHAR\\(32\\)\\s+NOT\\s+NULL\\s+COMMENT\\s+'对象类型：customer客户，lead线索，opportunity商机'",
                        Pattern.CASE_INSENSITIVE)
                .matcher(definition)
                .find());
        assertTrue(Pattern.compile("field_code\\s+VARCHAR\\(64\\)\\s+NOT\\s+NULL\\s+COMMENT\\s+'字段编码'",
                        Pattern.CASE_INSENSITIVE)
                .matcher(definition)
                .find());
        assertTrue(Pattern.compile("field_type\\s+VARCHAR\\(32\\)\\s+NOT\\s+NULL\\s+COMMENT\\s+'字段类型：text文本，number数字，date日期，select单选'",
                        Pattern.CASE_INSENSITIVE)
                .matcher(definition)
                .find());
        assertTrue(Pattern.compile("UNIQUE\\s+KEY\\s+uk_tenant_object_field\\s+\\(tenant_id,\\s*object_type,\\s*field_code\\)",
                        Pattern.CASE_INSENSITIVE)
                .matcher(definition)
                .find());
    }

    /**
     * 验证自定义字段值表按租户、对象和字段定义隔离字段值。
     */
    @Test
    void shouldPersistCustomFieldValueTable() throws IOException {
        String definition = tableDefinition("crm_custom_field_value", "CRM自定义字段值表");

        assertTrue(Pattern.compile("tenant_id\\s+BIGINT\\s+NOT\\s+NULL\\s+COMMENT\\s+'租户ID'",
                        Pattern.CASE_INSENSITIVE)
                .matcher(definition)
                .find());
        assertTrue(Pattern.compile("object_type\\s+VARCHAR\\(32\\)\\s+NOT\\s+NULL\\s+COMMENT\\s+'对象类型'",
                        Pattern.CASE_INSENSITIVE)
                .matcher(definition)
                .find());
        assertTrue(Pattern.compile("object_id\\s+BIGINT\\s+NOT\\s+NULL\\s+COMMENT\\s+'对象ID'",
                        Pattern.CASE_INSENSITIVE)
                .matcher(definition)
                .find());
        assertTrue(Pattern.compile("field_definition_id\\s+BIGINT\\s+NOT\\s+NULL\\s+COMMENT\\s+'字段定义ID'",
                        Pattern.CASE_INSENSITIVE)
                .matcher(definition)
                .find());
        assertTrue(Pattern.compile("UNIQUE\\s+KEY\\s+uk_tenant_object_field_value\\s+\\(tenant_id,\\s*object_type,\\s*object_id,\\s*field_definition_id\\)",
                        Pattern.CASE_INSENSITIVE)
                .matcher(definition)
                .find());
    }

    /**
     * 验证 CRM 标签表按租户和标签名称约束唯一，删除标签只通过状态字段软删除。
     */
    @Test
    void shouldPersistCrmTagTable() throws IOException {
        String definition = tableDefinition("crm_tag", "CRM标签表");

        assertTrue(Pattern.compile("tenant_id\\s+BIGINT\\s+NOT\\s+NULL\\s+COMMENT\\s+'租户ID'",
                        Pattern.CASE_INSENSITIVE)
                .matcher(definition)
                .find());
        assertTrue(Pattern.compile("tag_name\\s+VARCHAR\\(64\\)\\s+NOT\\s+NULL\\s+COMMENT\\s+'标签名称'",
                        Pattern.CASE_INSENSITIVE)
                .matcher(definition)
                .find());
        assertTrue(Pattern.compile("status\\s+VARCHAR\\(32\\)\\s+NOT\\s+NULL\\s+DEFAULT\\s+'active'\\s+COMMENT\\s+'状态：active启用，deleted已删除'",
                        Pattern.CASE_INSENSITIVE)
                .matcher(definition)
                .find());
        assertTrue(Pattern.compile("UNIQUE\\s+KEY\\s+uk_tenant_tag_name\\s+\\(tenant_id,\\s*tag_name\\)",
                        Pattern.CASE_INSENSITIVE)
                .matcher(definition)
                .find());
    }

    /**
     * 验证对象标签关系表支持客户、线索和商机多标签绑定，并按租户对象筛选。
     */
    @Test
    void shouldPersistCrmObjectTagTable() throws IOException {
        String definition = tableDefinition("crm_object_tag", "CRM对象标签关系表");

        assertTrue(Pattern.compile("object_type\\s+VARCHAR\\(32\\)\\s+NOT\\s+NULL\\s+COMMENT\\s+'对象类型：customer客户，lead线索，opportunity商机'",
                        Pattern.CASE_INSENSITIVE)
                .matcher(definition)
                .find());
        assertTrue(Pattern.compile("tag_id\\s+BIGINT\\s+NOT\\s+NULL\\s+COMMENT\\s+'标签ID'",
                        Pattern.CASE_INSENSITIVE)
                .matcher(definition)
                .find());
        assertTrue(Pattern.compile("UNIQUE\\s+KEY\\s+uk_tenant_object_tag\\s+\\(tenant_id,\\s*object_type,\\s*object_id,\\s*tag_id\\)",
                        Pattern.CASE_INSENSITIVE)
                .matcher(definition)
                .find());
        assertTrue(Pattern.compile("INDEX\\s+idx_tenant_tag_object\\s+\\(tenant_id,\\s*tag_id,\\s*object_type\\)",
                        Pattern.CASE_INSENSITIVE)
                .matcher(definition)
                .find());
    }

    /**
     * 验证用户视图偏好表按租户、用户、对象和视图名保存个人筛选与列配置。
     */
    @Test
    void shouldPersistUserViewPreferenceTable() throws IOException {
        String definition = tableDefinition("crm_user_view_preference", "CRM用户视图偏好表");

        assertTrue(Pattern.compile("user_id\\s+BIGINT\\s+NOT\\s+NULL\\s+COMMENT\\s+'用户ID'",
                        Pattern.CASE_INSENSITIVE)
                .matcher(definition)
                .find());
        assertTrue(Pattern.compile("filter_config\\s+TEXT\\s+NULL\\s+COMMENT\\s+'筛选配置JSON'",
                        Pattern.CASE_INSENSITIVE)
                .matcher(definition)
                .find());
        assertTrue(Pattern.compile("column_config\\s+TEXT\\s+NULL\\s+COMMENT\\s+'列配置JSON'",
                        Pattern.CASE_INSENSITIVE)
                .matcher(definition)
                .find());
        assertTrue(Pattern.compile("sort_config\\s+TEXT\\s+NULL\\s+COMMENT\\s+'排序配置JSON'",
                        Pattern.CASE_INSENSITIVE)
                .matcher(definition)
                .find());
        assertTrue(Pattern.compile("column_width_config\\s+TEXT\\s+NULL\\s+COMMENT\\s+'列宽配置JSON'",
                        Pattern.CASE_INSENSITIVE)
                .matcher(definition)
                .find());
        assertTrue(Pattern.compile("shared\\s+TINYINT\\(1\\)\\s+NOT\\s+NULL\\s+DEFAULT\\s+0",
                        Pattern.CASE_INSENSITIVE)
                .matcher(definition)
                .find());
        assertTrue(Pattern.compile("UNIQUE\\s+KEY\\s+uk_tenant_user_object_view\\s+\\(tenant_id,\\s*user_id,\\s*object_type,\\s*view_name\\)",
                        Pattern.CASE_INSENSITIVE)
                .matcher(definition)
                .find());
    }

    /**
     * 验证行业模板、报表视图和自定义指标表具备核心配置字段。
     */
    @Test
    void shouldPersistIndustryTemplateAndReportConfigTables() throws IOException {
        String template = tableDefinition("crm_industry_template", "CRM行业模板表");
        String view = tableDefinition("crm_report_view", "CRM报表视图表");
        String metric = tableDefinition("crm_report_metric", "CRM报表指标配置表");

        assertTrue(Pattern.compile("template_code\\s+VARCHAR\\(64\\)\\s+NOT\\s+NULL\\s+COMMENT\\s+'模板编码'",
                        Pattern.CASE_INSENSITIVE).matcher(template).find());
        assertTrue(Pattern.compile("sales_stage_config\\s+TEXT\\s+NOT\\s+NULL\\s+COMMENT\\s+'销售阶段配置JSON'",
                        Pattern.CASE_INSENSITIVE).matcher(template).find());
        assertTrue(Pattern.compile("filter_config\\s+TEXT\\s+NULL\\s+COMMENT\\s+'筛选配置JSON'",
                        Pattern.CASE_INSENSITIVE).matcher(view).find());
        assertTrue(Pattern.compile("group_config\\s+TEXT\\s+NULL\\s+COMMENT\\s+'分组配置JSON'",
                        Pattern.CASE_INSENSITIVE).matcher(view).find());
        assertTrue(Pattern.compile("field_config\\s+TEXT\\s+NULL\\s+COMMENT\\s+'字段偏好JSON'",
                        Pattern.CASE_INSENSITIVE).matcher(view).find());
        assertTrue(Pattern.compile("dimension_config\\s+TEXT\\s+NULL\\s+COMMENT\\s+'维度配置JSON'",
                        Pattern.CASE_INSENSITIVE).matcher(view).find());
        assertTrue(Pattern.compile("metric_config\\s+TEXT\\s+NULL\\s+COMMENT\\s+'指标配置JSON'",
                        Pattern.CASE_INSENSITIVE).matcher(view).find());
        assertTrue(Pattern.compile("column_config\\s+TEXT\\s+NULL\\s+COMMENT\\s+'列配置JSON'",
                        Pattern.CASE_INSENSITIVE).matcher(view).find());
        assertTrue(Pattern.compile("share_scope\\s+VARCHAR\\(32\\)\\s+NOT\\s+NULL\\s+DEFAULT\\s+'private'\\s+COMMENT\\s+'共享范围：private个人，team团队，tenant全租户'",
                        Pattern.CASE_INSENSITIVE).matcher(view).find());
        assertTrue(Pattern.compile("default_view\\s+TINYINT\\(1\\)\\s+NOT\\s+NULL\\s+DEFAULT\\s+0\\s+COMMENT\\s+'是否默认视图'",
                        Pattern.CASE_INSENSITIVE).matcher(view).find());
        assertTrue(Pattern.compile("copied_from_view_id\\s+BIGINT\\s+NULL\\s+COMMENT\\s+'复制来源视图ID'",
                        Pattern.CASE_INSENSITIVE).matcher(view).find());
        assertTrue(Pattern.compile("INDEX\\s+idx_report_view_tenant_user_type\\s+\\(tenant_id,\\s*user_id,\\s*report_type,\\s*default_view\\)",
                        Pattern.CASE_INSENSITIVE).matcher(view).find());
        assertTrue(Pattern.compile("INDEX\\s+idx_report_view_scope\\s+\\(tenant_id,\\s*report_type,\\s*share_scope,\\s*updated_at\\)",
                        Pattern.CASE_INSENSITIVE).matcher(view).find());
        assertTrue(Pattern.compile("INDEX\\s+idx_report_view_copy_source\\s+\\(tenant_id,\\s*copied_from_view_id\\)",
                        Pattern.CASE_INSENSITIVE).matcher(view).find());
        assertTrue(Pattern.compile("calc_type\\s+VARCHAR\\(32\\)\\s+NOT\\s+NULL\\s+COMMENT\\s+'计算类型'",
                        Pattern.CASE_INSENSITIVE).matcher(metric).find());
        assertTrue(Pattern.compile("field_code\\s+VARCHAR\\(128\\)\\s+NOT\\s+NULL\\s+COMMENT\\s+'指标字段编码'",
                        Pattern.CASE_INSENSITIVE).matcher(metric).find());
    }

    /**
     * 验证报表视图字段偏好补丁只补列，不包含清空或删除数据的高风险语句。
     */
    @Test
    void shouldPatchReportViewFieldConfigWithoutDataLoss() throws IOException {
        String patchSql = resourceSql("db/report_view_field_config_schema_patch.sql");
        String normalizedSql = normalizedSql(patchSql);

        assertTrue(patchSql.contains("CALL add_column_if_missing('crm_report_view', 'field_config'"));
        assertTrue(normalizedSql.contains("field_config TEXT NULL COMMENT '字段偏好JSON'"));
        assertFalse(Pattern.compile("\\b(drop\\s+database|drop\\s+table|truncate|delete\\s+from)\\b",
                        Pattern.CASE_INSENSITIVE)
                .matcher(patchSql)
                .find());
    }

    /**
     * 验证 P2 报表视图模型补丁只增补字段和索引，不清空或删除旧库业务数据。
     */
    @Test
    void shouldPatchReportViewP2ModelWithoutDataLoss() throws IOException {
        String patchSql = resourceSql("db/crm_report_view_p2_schema_patch.sql");
        String normalizedSql = normalizedSql(patchSql);

        assertTrue(patchSql.contains("CALL add_column_if_missing('crm_report_view', 'dimension_config'"));
        assertTrue(patchSql.contains("CALL add_column_if_missing('crm_report_view', 'metric_config'"));
        assertTrue(patchSql.contains("CALL add_column_if_missing('crm_report_view', 'column_config'"));
        assertTrue(patchSql.contains("CALL add_column_if_missing('crm_report_view', 'share_scope'"));
        assertTrue(patchSql.contains("CALL add_column_if_missing('crm_report_view', 'default_view'"));
        assertTrue(patchSql.contains("CALL add_column_if_missing('crm_report_view', 'copied_from_view_id'"));
        assertTrue(normalizedSql.contains("dimension_config TEXT NULL COMMENT '维度配置JSON'"));
        assertTrue(normalizedSql.contains("metric_config TEXT NULL COMMENT '指标配置JSON'"));
        assertTrue(normalizedSql.contains("column_config TEXT NULL COMMENT '列配置JSON'"));
        assertTrue(normalizedSql.contains("share_scope VARCHAR(32) NOT NULL DEFAULT 'private' COMMENT '共享范围：private个人，team团队，tenant全租户'"));
        assertTrue(normalizedSql.contains("default_view TINYINT(1) NOT NULL DEFAULT 0 COMMENT '是否默认视图'"));
        assertTrue(normalizedSql.contains("copied_from_view_id BIGINT NULL COMMENT '复制来源视图ID'"));
        assertTrue(patchSql.contains("CALL add_index_if_missing('crm_report_view', 'idx_report_view_tenant_user_type'"));
        assertTrue(patchSql.contains("CALL add_index_if_missing('crm_report_view', 'idx_report_view_scope'"));
        assertTrue(patchSql.contains("CALL add_index_if_missing('crm_report_view', 'idx_report_view_copy_source'"));
        assertFalse(Pattern.compile("\\b(drop\\s+database|drop\\s+table|truncate|delete\\s+from)\\b",
                        Pattern.CASE_INSENSITIVE)
                .matcher(patchSql)
                .find());
    }

    /**
     * 验证经营目标表持久化租户、周期、指标、维度、目标值、创建人和状态，并限制同维度有效目标重复。
     */
    @Test
    void shouldPersistBusinessGoalTableWithUniqueActiveDimension() throws IOException {
        String definition = tableDefinition("crm_business_goal", "CRM经营目标表");

        assertTrue(definition.contains("tenant_id BIGINT NOT NULL COMMENT '租户ID'"));
        assertTrue(definition.contains("metric_code VARCHAR(64) NOT NULL COMMENT '目标指标编码'"));
        assertTrue(definition.contains("period_type VARCHAR(16) NOT NULL COMMENT '周期类型：month月度，quarter季度'"));
        assertTrue(definition.contains("period_key VARCHAR(16) NOT NULL COMMENT '周期键，如2026-06或2026-Q2'"));
        assertTrue(definition.contains("dimension_type VARCHAR(16) NOT NULL COMMENT '目标维度：tenant租户，department部门，owner负责人'"));
        assertTrue(definition.contains("department_id BIGINT NULL COMMENT '部门ID'"));
        assertTrue(definition.contains("owner_user_id BIGINT NULL COMMENT '负责人用户ID'"));
        assertTrue(definition.contains("target_value BIGINT NOT NULL DEFAULT 0 COMMENT '目标值，金额用分，数量用个，比例用百分比整数'"));
        assertTrue(definition.contains("status VARCHAR(16) NOT NULL DEFAULT 'active' COMMENT '状态：active有效，disabled停用'"));
        assertTrue(definition.contains("created_by BIGINT NOT NULL COMMENT '创建人用户ID'"));
        assertTrue(definition.contains("UNIQUE KEY uk_business_goal_active (tenant_id, metric_code, period_type, period_key, dimension_type, department_id, owner_user_id, status)"));
    }

    /**
     * 验证经营目标表补丁只创建结构和索引，不包含清空或删除数据的高风险语句。
     */
    @Test
    void shouldPatchBusinessGoalSchemaWithoutDataLoss() throws IOException {
        String patchSql = resourceSql("db/business_goal_schema_patch.sql");

        assertTrue(patchSql.contains("CREATE TABLE IF NOT EXISTS crm_business_goal"));
        assertTrue(patchSql.contains("UNIQUE KEY uk_business_goal_active"));
        assertFalse(Pattern.compile("\\b(drop\\s+database|drop\\s+table|truncate|delete\\s+from)\\b",
                        Pattern.CASE_INSENSITIVE)
                .matcher(patchSql)
                .find());
    }

    /**
     * 验证回收站记录表保留对象快照、删除人和恢复人，支持租户内恢复。
     */
    @Test
    void shouldPersistRecycleBinRecordTable() throws IOException {
        String definition = tableDefinition("crm_recycle_bin_record", "CRM回收站记录表");

        assertTrue(Pattern.compile("snapshot_json\\s+TEXT\\s+NULL\\s+COMMENT\\s+'对象快照JSON'",
                        Pattern.CASE_INSENSITIVE)
                .matcher(definition)
                .find());
        assertTrue(Pattern.compile("status\\s+VARCHAR\\(32\\)\\s+NOT\\s+NULL\\s+DEFAULT\\s+'deleted'\\s+COMMENT\\s+'状态：deleted已删除，restored已恢复'",
                        Pattern.CASE_INSENSITIVE)
                .matcher(definition)
                .find());
        assertTrue(Pattern.compile("restored_by\\s+BIGINT\\s+NULL\\s+COMMENT\\s+'恢复人用户ID'",
                        Pattern.CASE_INSENSITIVE)
                .matcher(definition)
                .find());
        assertTrue(Pattern.compile("INDEX\\s+idx_tenant_status_deleted\\s+\\(tenant_id,\\s*status,\\s*deleted_at\\)",
                        Pattern.CASE_INSENSITIVE)
                .matcher(definition)
                .find());
    }

    /**
     * 验证平台功能使用事件表只保存租户、功能编码、次数和发生时间等非敏感统计字段。
     */
    @Test
    void shouldPersistPlatformUsageEventTable() throws IOException {
        String definition = tableDefinition("platform_usage_event", "平台功能使用事件表");

        assertTrue(Pattern.compile("tenant_id\\s+BIGINT\\s+NOT\\s+NULL\\s+COMMENT\\s+'租户ID'",
                        Pattern.CASE_INSENSITIVE)
                .matcher(definition)
                .find());
        assertTrue(Pattern.compile("feature_code\\s+VARCHAR\\(128\\)\\s+NOT\\s+NULL\\s+COMMENT\\s+'功能编码'",
                        Pattern.CASE_INSENSITIVE)
                .matcher(definition)
                .find());
        assertTrue(Pattern.compile("usage_count\\s+INT\\s+NOT\\s+NULL\\s+DEFAULT\\s+1\\s+COMMENT\\s+'使用次数'",
                        Pattern.CASE_INSENSITIVE)
                .matcher(definition)
                .find());
        assertTrue(Pattern.compile("INDEX\\s+idx_tenant_feature_occurred\\s+\\(tenant_id,\\s*feature_code,\\s*occurred_at\\)",
                        Pattern.CASE_INSENSITIVE)
                .matcher(definition)
                .find());
    }

    /**
     * 验证客户负责人变更历史独立成表，客户时间线可稳定展示负责人交接过程。
     */
    @Test
    void shouldPersistCrmCustomerOwnerHistoryTable() throws IOException {
        String historyDefinition = tableDefinition("crm_customer_owner_history", "客户负责人变更历史表");

        assertTrue(Pattern.compile("tenant_id\\s+BIGINT\\s+NOT\\s+NULL\\s+COMMENT\\s+'租户ID'", Pattern.CASE_INSENSITIVE)
                .matcher(historyDefinition)
                .find());
        assertTrue(Pattern.compile("customer_id\\s+BIGINT\\s+NOT\\s+NULL\\s+COMMENT\\s+'客户ID'", Pattern.CASE_INSENSITIVE)
                .matcher(historyDefinition)
                .find());
        assertTrue(Pattern.compile("from_owner_user_id\\s+BIGINT\\s+NULL\\s+COMMENT\\s+'原负责人用户ID'", Pattern.CASE_INSENSITIVE)
                .matcher(historyDefinition)
                .find());
        assertTrue(Pattern.compile("to_owner_user_id\\s+BIGINT\\s+NULL\\s+COMMENT\\s+'新负责人用户ID'", Pattern.CASE_INSENSITIVE)
                .matcher(historyDefinition)
                .find());
        assertTrue(Pattern.compile("actor_user_id\\s+BIGINT\\s+NOT\\s+NULL\\s+COMMENT\\s+'操作人用户ID'", Pattern.CASE_INSENSITIVE)
                .matcher(historyDefinition)
                .find());
        assertTrue(Pattern.compile("transfer_reason\\s+VARCHAR\\(255\\)\\s+NULL\\s+COMMENT\\s+'转移原因'", Pattern.CASE_INSENSITIVE)
                .matcher(historyDefinition)
                .find());
        assertTrue(Pattern.compile("changed_at\\s+DATETIME\\s+NOT\\s+NULL\\s+DEFAULT\\s+CURRENT_TIMESTAMP\\s+COMMENT\\s+'变更时间'", Pattern.CASE_INSENSITIVE)
                .matcher(historyDefinition)
                .find());
        assertTrue(Pattern.compile("INDEX\\s+idx_tenant_customer_changed\\s+\\(tenant_id,\\s*customer_id,\\s*changed_at\\)", Pattern.CASE_INSENSITIVE)
                .matcher(historyDefinition)
                .find());
    }

    /**
     * 验证客户内部备注独立成表，协作内容必须绑定租户、客户和操作人。
     */
    @Test
    void shouldPersistCrmCustomerNoteTable() throws IOException {
        String noteDefinition = tableDefinition("crm_customer_note", "客户内部备注表");

        assertTrue(Pattern.compile("tenant_id\\s+BIGINT\\s+NOT\\s+NULL\\s+COMMENT\\s+'租户ID'", Pattern.CASE_INSENSITIVE)
                .matcher(noteDefinition)
                .find());
        assertTrue(Pattern.compile("customer_id\\s+BIGINT\\s+NOT\\s+NULL\\s+COMMENT\\s+'客户ID'", Pattern.CASE_INSENSITIVE)
                .matcher(noteDefinition)
                .find());
        assertTrue(Pattern.compile("actor_user_id\\s+BIGINT\\s+NOT\\s+NULL\\s+COMMENT\\s+'操作人用户ID'", Pattern.CASE_INSENSITIVE)
                .matcher(noteDefinition)
                .find());
        assertTrue(Pattern.compile("content\\s+VARCHAR\\(1000\\)\\s+NOT\\s+NULL\\s+COMMENT\\s+'备注内容'", Pattern.CASE_INSENSITIVE)
                .matcher(noteDefinition)
                .find());
        assertTrue(Pattern.compile("deleted\\s+TINYINT\\(1\\)\\s+NOT\\s+NULL\\s+DEFAULT\\s+0\\s+COMMENT\\s+'是否软删除'", Pattern.CASE_INSENSITIVE)
                .matcher(noteDefinition)
                .find());
        assertTrue(Pattern.compile("deleted_at\\s+DATETIME\\s+NULL\\s+COMMENT\\s+'软删除时间'", Pattern.CASE_INSENSITIVE)
                .matcher(noteDefinition)
                .find());
        assertTrue(Pattern.compile("deleted_by\\s+BIGINT\\s+NULL\\s+COMMENT\\s+'删除人用户ID'", Pattern.CASE_INSENSITIVE)
                .matcher(noteDefinition)
                .find());
        assertTrue(Pattern.compile("INDEX\\s+idx_tenant_customer_deleted_created\\s+\\(tenant_id,\\s*customer_id,\\s*deleted,\\s*created_at\\)", Pattern.CASE_INSENSITIVE)
                .matcher(noteDefinition)
                .find());
    }

    /**
     * 验证客户附件元数据独立成表，附件只保存业务元信息和外部存储键。
     */
    @Test
    void shouldPersistCrmCustomerAttachmentMetadataTable() throws IOException {
        String attachmentDefinition = tableDefinition("crm_customer_attachment", "客户附件元数据表");

        assertTrue(Pattern.compile("tenant_id\\s+BIGINT\\s+NOT\\s+NULL\\s+COMMENT\\s+'租户ID'", Pattern.CASE_INSENSITIVE)
                .matcher(attachmentDefinition)
                .find());
        assertTrue(Pattern.compile("customer_id\\s+BIGINT\\s+NOT\\s+NULL\\s+COMMENT\\s+'客户ID'", Pattern.CASE_INSENSITIVE)
                .matcher(attachmentDefinition)
                .find());
        assertTrue(Pattern.compile("file_name\\s+VARCHAR\\(255\\)\\s+NOT\\s+NULL\\s+COMMENT\\s+'文件名'", Pattern.CASE_INSENSITIVE)
                .matcher(attachmentDefinition)
                .find());
        assertTrue(Pattern.compile("content_type\\s+VARCHAR\\(128\\)\\s+NULL\\s+COMMENT\\s+'文件类型'", Pattern.CASE_INSENSITIVE)
                .matcher(attachmentDefinition)
                .find());
        assertTrue(Pattern.compile("file_size\\s+BIGINT\\s+NOT\\s+NULL\\s+DEFAULT\\s+0\\s+COMMENT\\s+'文件大小字节'", Pattern.CASE_INSENSITIVE)
                .matcher(attachmentDefinition)
                .find());
        assertTrue(Pattern.compile("storage_key\\s+VARCHAR\\(255\\)\\s+NOT\\s+NULL\\s+COMMENT\\s+'外部存储键'", Pattern.CASE_INSENSITIVE)
                .matcher(attachmentDefinition)
                .find());
        assertTrue(Pattern.compile("uploaded_by_user_id\\s+BIGINT\\s+NOT\\s+NULL\\s+COMMENT\\s+'上传人用户ID'", Pattern.CASE_INSENSITIVE)
                .matcher(attachmentDefinition)
                .find());
        assertTrue(Pattern.compile("INDEX\\s+idx_tenant_customer_created\\s+\\(tenant_id,\\s*customer_id,\\s*created_at\\)", Pattern.CASE_INSENSITIVE)
                .matcher(attachmentDefinition)
                .find());
    }

    /**
     * 验证通用附件表统一保存客户、合同、工单和拜访资料的元数据，不保存本地绝对路径。
     */
    @Test
    void shouldPersistUnifiedCrmAttachmentMetadataTable() throws IOException {
        String attachmentDefinition = tableDefinition("crm_attachment", "CRM通用附件元数据表");

        assertTrue(attachmentDefinition.contains("tenant_id BIGINT NOT NULL COMMENT '租户ID'"));
        assertTrue(attachmentDefinition.contains("object_type VARCHAR(32) NOT NULL COMMENT '对象类型：customer客户，contract合同，ticket工单，visit_checkin拜访签到，visit_result拜访结果'"));
        assertTrue(attachmentDefinition.contains("object_id BIGINT NOT NULL COMMENT '对象ID'"));
        assertTrue(attachmentDefinition.contains("customer_id BIGINT NULL COMMENT '所属客户ID'"));
        assertTrue(attachmentDefinition.contains("file_name VARCHAR(255) NOT NULL COMMENT '文件名'"));
        assertTrue(attachmentDefinition.contains("content_type VARCHAR(128) NULL COMMENT '文件类型'"));
        assertTrue(attachmentDefinition.contains("file_size BIGINT NOT NULL DEFAULT 0 COMMENT '文件大小字节'"));
        assertTrue(attachmentDefinition.contains("storage_key VARCHAR(255) NOT NULL COMMENT '相对存储键'"));
        assertTrue(attachmentDefinition.contains("uploaded_by_user_id BIGINT NOT NULL COMMENT '上传人用户ID'"));
        assertTrue(attachmentDefinition.contains("deleted TINYINT(1) NOT NULL DEFAULT 0 COMMENT '是否软删除'"));
        assertTrue(attachmentDefinition.contains("deleted_at DATETIME NULL COMMENT '软删除时间'"));
        assertTrue(attachmentDefinition.contains("INDEX idx_tenant_object_attachment (tenant_id, object_type, object_id, deleted, created_at)"));
        assertTrue(attachmentDefinition.contains("INDEX idx_tenant_customer_attachment (tenant_id, customer_id, deleted, created_at)"));
    }

    /**
     * 验证通用附件补丁只做结构补齐，不包含删除或清空数据的高风险语句。
     */
    @Test
    void shouldPatchUnifiedCrmAttachmentMetadataTableSafely() throws IOException {
        String patchSql = resourceSql("db/crm_attachment_schema_patch.sql");

        assertTrue(patchSql.contains("CREATE TABLE IF NOT EXISTS crm_attachment"));
        assertTrue(patchSql.contains("object_type VARCHAR(32) NOT NULL"));
        assertTrue(patchSql.contains("storage_key VARCHAR(255) NOT NULL"));
        assertTrue(patchSql.contains("deleted TINYINT(1) NOT NULL DEFAULT 0"));
        assertFalse(Pattern.compile("\\b(drop\\s+database|drop\\s+table|truncate|delete\\s+from)\\b",
                        Pattern.CASE_INSENSITIVE)
                .matcher(patchSql)
                .find());
    }

    /**
     * 验证客户业务记录独立成表，合同金额、周期、状态和关联商机都必须绑定当前租户客户。
     */
    @Test
    void shouldPersistCrmCustomerBusinessRecordTable() throws IOException {
        String definition = tableDefinition("crm_customer_business_record", "客户业务记录表");

        assertTrue(Pattern.compile("tenant_id\\s+BIGINT\\s+NOT\\s+NULL\\s+COMMENT\\s+'租户ID'", Pattern.CASE_INSENSITIVE)
                .matcher(definition)
                .find());
        assertTrue(Pattern.compile("customer_id\\s+BIGINT\\s+NOT\\s+NULL\\s+COMMENT\\s+'客户ID'", Pattern.CASE_INSENSITIVE)
                .matcher(definition)
                .find());
        assertTrue(Pattern.compile("opportunity_id\\s+BIGINT\\s+NULL\\s+COMMENT\\s+'关联商机ID'", Pattern.CASE_INSENSITIVE)
                .matcher(definition)
                .find());
        assertTrue(Pattern.compile("record_name\\s+VARCHAR\\(128\\)\\s+NOT\\s+NULL\\s+COMMENT\\s+'业务记录名称'", Pattern.CASE_INSENSITIVE)
                .matcher(definition)
                .find());
        assertTrue(Pattern.compile("amount_cent\\s+BIGINT\\s+NOT\\s+NULL\\s+DEFAULT\\s+0\\s+COMMENT\\s+'金额分'", Pattern.CASE_INSENSITIVE)
                .matcher(definition)
                .find());
        assertTrue(Pattern.compile("record_status\\s+VARCHAR\\(32\\)\\s+NOT\\s+NULL\\s+COMMENT\\s+'业务状态'", Pattern.CASE_INSENSITIVE)
                .matcher(definition)
                .find());
        assertTrue(Pattern.compile("INDEX\\s+idx_tenant_customer_business\\s+\\(tenant_id,\\s*customer_id,\\s*created_at\\)", Pattern.CASE_INSENSITIVE)
                .matcher(definition)
                .find());
    }

    /**
     * 验证产品、商机明细、报价和合同闭环所需表结构存在。
     */
    @Test
    void shouldPersistProductQuoteAndContractTables() throws IOException {
        String product = tableDefinition("crm_product", "CRM产品服务目录表");
        String productVersion = tableDefinition("crm_product_price_version", "CRM产品价格版本表");
        String productBundle = tableDefinition("crm_product_bundle_item", "CRM产品组合明细表");
        String productStatusHistory = tableDefinition("crm_product_status_history", "CRM产品启停历史表");
        String lineItem = tableDefinition("crm_opportunity_line_item", "商机产品明细表");
        String quote = tableDefinition("crm_quote", "CRM报价单表");
        String quoteLine = tableDefinition("crm_quote_line_item", "报价单明细表");
        String quoteStatusHistory = tableDefinition("crm_quote_status_history", "CRM报价状态历史表");
        String contract = tableDefinition("crm_contract", "CRM合同记录表");
        String contractStatusHistory = tableDefinition("crm_contract_status_history", "CRM合同状态历史表");

        assertTrue(Pattern.compile("product_code\\s+VARCHAR\\(64\\)\\s+NOT\\s+NULL\\s+COMMENT\\s+'产品编码'", Pattern.CASE_INSENSITIVE)
                .matcher(product).find());
        assertTrue(Pattern.compile("standard_price_cent\\s+BIGINT\\s+NOT\\s+NULL\\s+DEFAULT\\s+0\\s+COMMENT\\s+'标准价分'", Pattern.CASE_INSENSITIVE)
                .matcher(product).find());
        assertTrue(Pattern.compile("version_no\\s+INT\\s+NOT\\s+NULL\\s+COMMENT\\s+'价格版本号'", Pattern.CASE_INSENSITIVE)
                .matcher(productVersion).find());
        assertTrue(Pattern.compile("effective_date\\s+DATE\\s+NULL\\s+COMMENT\\s+'生效日期'", Pattern.CASE_INSENSITIVE)
                .matcher(productVersion).find());
        assertTrue(Pattern.compile("component_product_id\\s+BIGINT\\s+NOT\\s+NULL\\s+COMMENT\\s+'组合成员产品ID'", Pattern.CASE_INSENSITIVE)
                .matcher(productBundle).find());
        assertTrue(Pattern.compile("from_status\\s+VARCHAR\\(32\\)\\s+NULL\\s+COMMENT\\s+'变更前状态'", Pattern.CASE_INSENSITIVE)
                .matcher(productStatusHistory).find());
        assertTrue(Pattern.compile("UNIQUE\\s+KEY\\s+uk_tenant_product_version\\s+\\(tenant_id,\\s*product_id,\\s*version_no\\)", Pattern.CASE_INSENSITIVE)
                .matcher(productVersion).find());
        assertTrue(Pattern.compile("opportunity_id\\s+BIGINT\\s+NOT\\s+NULL\\s+COMMENT\\s+'商机ID'", Pattern.CASE_INSENSITIVE)
                .matcher(lineItem).find());
        assertTrue(Pattern.compile("amount_cent\\s+BIGINT\\s+NOT\\s+NULL\\s+DEFAULT\\s+0\\s+COMMENT\\s+'明细金额分'", Pattern.CASE_INSENSITIVE)
                .matcher(lineItem).find());
        assertTrue(Pattern.compile("quote_no\\s+VARCHAR\\(64\\)\\s+NOT\\s+NULL\\s+COMMENT\\s+'报价单编号'", Pattern.CASE_INSENSITIVE)
                .matcher(quote).find());
        assertTrue(Pattern.compile("quote_status\\s+VARCHAR\\(32\\)\\s+NOT\\s+NULL\\s+COMMENT\\s+'报价状态'", Pattern.CASE_INSENSITIVE)
                .matcher(quote).find());
        assertTrue(Pattern.compile("version_no\\s+INT\\s+NOT\\s+NULL\\s+DEFAULT\\s+1\\s+COMMENT\\s+'报价版本号'", Pattern.CASE_INSENSITIVE)
                .matcher(quote).find());
        assertTrue(Pattern.compile("source_quote_id\\s+BIGINT\\s+NULL\\s+COMMENT\\s+'来源报价ID'", Pattern.CASE_INSENSITIVE)
                .matcher(quote).find());
        assertTrue(Pattern.compile("valid_until\\s+DATE\\s+NULL\\s+COMMENT\\s+'报价有效期'", Pattern.CASE_INSENSITIVE)
                .matcher(quote).find());
        assertTrue(Pattern.compile("discount_reason\\s+VARCHAR\\(500\\)\\s+NULL\\s+COMMENT\\s+'折扣原因'", Pattern.CASE_INSENSITIVE)
                .matcher(quote).find());
        assertTrue(Pattern.compile("quote_id\\s+BIGINT\\s+NOT\\s+NULL\\s+COMMENT\\s+'报价单ID'", Pattern.CASE_INSENSITIVE)
                .matcher(quoteLine).find());
        assertTrue(Pattern.compile("source_line_item_id\\s+BIGINT\\s+NULL\\s+COMMENT\\s+'来源报价明细ID'", Pattern.CASE_INSENSITIVE)
                .matcher(quoteLine).find());
        assertTrue(Pattern.compile("from_status\\s+VARCHAR\\(32\\)\\s+NULL\\s+COMMENT\\s+'变更前状态'", Pattern.CASE_INSENSITIVE)
                .matcher(quoteStatusHistory).find());
        assertTrue(Pattern.compile("INDEX\\s+idx_tenant_quote_status_history\\s+\\(tenant_id,\\s*quote_id,\\s*created_at\\)", Pattern.CASE_INSENSITIVE)
                .matcher(quoteStatusHistory).find());
        assertTrue(Pattern.compile("contract_no\\s+VARCHAR\\(64\\)\\s+NOT\\s+NULL\\s+COMMENT\\s+'合同编号'", Pattern.CASE_INSENSITIVE)
                .matcher(contract).find());
        assertTrue(Pattern.compile("expire_date\\s+DATE\\s+NULL\\s+COMMENT\\s+'到期日期'", Pattern.CASE_INSENSITIVE)
                .matcher(contract).find());
        assertTrue(Pattern.compile("version_no\\s+INT\\s+NOT\\s+NULL\\s+DEFAULT\\s+1\\s+COMMENT\\s+'合同版本号'", Pattern.CASE_INSENSITIVE)
                .matcher(contract).find());
        assertTrue(Pattern.compile("source_contract_id\\s+BIGINT\\s+NULL\\s+COMMENT\\s+'来源合同ID'", Pattern.CASE_INSENSITIVE)
                .matcher(contract).find());
        assertTrue(Pattern.compile("change_type\\s+VARCHAR\\(32\\)\\s+NULL\\s+COMMENT\\s+'合同版本类型：new新签，change变更，renewal续签'", Pattern.CASE_INSENSITIVE)
                .matcher(contract).find());
        assertTrue(Pattern.compile("approval_status\\s+VARCHAR\\(32\\)\\s+NULL\\s+COMMENT\\s+'合同审批状态'", Pattern.CASE_INSENSITIVE)
                .matcher(contract).find());
        assertTrue(Pattern.compile("attachment_template_code\\s+VARCHAR\\(64\\)\\s+NULL\\s+COMMENT\\s+'合同附件模板编码'", Pattern.CASE_INSENSITIVE)
                .matcher(contract).find());
        assertTrue(Pattern.compile("from_status\\s+VARCHAR\\(32\\)\\s+NULL\\s+COMMENT\\s+'变更前状态'", Pattern.CASE_INSENSITIVE)
                .matcher(contractStatusHistory).find());
        assertTrue(Pattern.compile("INDEX\\s+idx_tenant_contract_status_history\\s+\\(tenant_id,\\s*contract_id,\\s*created_at\\)", Pattern.CASE_INSENSITIVE)
                .matcher(contractStatusHistory).find());
    }

    /**
     * 验证 CRM 审批流表覆盖定义、实例、节点和操作记录，关键业务对象审批必须可追溯。
     */
    @Test
    void shouldPersistCrmApprovalWorkflowTables() throws IOException {
        String definition = tableDefinition("crm_approval_definition", "CRM审批定义表");
        String instance = tableDefinition("crm_approval_instance", "CRM审批实例表");
        String node = tableDefinition("crm_approval_node", "CRM审批节点表");
        String action = tableDefinition("crm_approval_action_record", "CRM审批操作记录表");

        assertTrue(Pattern.compile("object_type\\s+VARCHAR\\(32\\)\\s+NOT\\s+NULL\\s+COMMENT\\s+'审批对象类型：quote报价，contract合同，contract_void合同作废，customer_transfer客户转移，handover_review交接复核，quote_discount折扣，bulk_operation批量操作'", Pattern.CASE_INSENSITIVE)
                .matcher(definition).find());
        assertTrue(Pattern.compile("approver_role_code\\s+VARCHAR\\(64\\)\\s+NOT\\s+NULL\\s+COMMENT\\s+'审批角色编码'", Pattern.CASE_INSENSITIVE)
                .matcher(definition).find());
        assertTrue(Pattern.compile("current_approver_role_code\\s+VARCHAR\\(64\\)\\s+NOT\\s+NULL\\s+COMMENT\\s+'当前审批角色编码'", Pattern.CASE_INSENSITIVE)
                .matcher(instance).find());
        assertTrue(Pattern.compile("INDEX\\s+idx_tenant_object_approval\\s+\\(tenant_id,\\s*object_type,\\s*object_id,\\s*instance_status\\)", Pattern.CASE_INSENSITIVE)
                .matcher(instance).find());
        assertTrue(Pattern.compile("node_status\\s+VARCHAR\\(32\\)\\s+NOT\\s+NULL\\s+COMMENT\\s+'节点状态'", Pattern.CASE_INSENSITIVE)
                .matcher(node).find());
        assertTrue(Pattern.compile("action_type\\s+VARCHAR\\(32\\)\\s+NOT\\s+NULL\\s+COMMENT\\s+'操作类型：submit提交，approve通过，reject拒绝'", Pattern.CASE_INSENSITIVE)
                .matcher(action).find());
    }

    /**
     * 验证审批阈值规则表保存报价折扣、合同金额和审批角色。
     */
    @Test
    void shouldPersistCrmApprovalRuleTable() throws IOException {
        String definition = tableDefinition("crm_approval_rule", "CRM审批阈值规则表");

        assertTrue(Pattern.compile("quote_discount_threshold_rate\\s+INT\\s+NOT\\s+NULL\\s+DEFAULT\\s+80", Pattern.CASE_INSENSITIVE)
                .matcher(definition).find());
        assertTrue(Pattern.compile("contract_amount_threshold_cent\\s+BIGINT\\s+NOT\\s+NULL\\s+DEFAULT\\s+0", Pattern.CASE_INSENSITIVE)
                .matcher(definition).find());
        assertTrue(Pattern.compile("approver_role_code\\s+VARCHAR\\(64\\)\\s+NOT\\s+NULL", Pattern.CASE_INSENSITIVE)
                .matcher(definition).find());
    }

    /**
     * 验证客户工单、处理记录和 SLA 规则表具备租户边界与状态字段。
     */
    @Test
    void shouldPersistCrmTicketTables() throws IOException {
        String ticket = tableDefinition("crm_ticket", "CRM客户工单表");
        String record = tableDefinition("crm_ticket_record", "CRM工单处理记录表");
        String sla = tableDefinition("crm_ticket_sla_rule", "CRM工单SLA规则表");

        assertTrue(Pattern.compile("customer_id\\s+BIGINT\\s+NOT\\s+NULL\\s+COMMENT\\s+'客户ID'", Pattern.CASE_INSENSITIVE)
                .matcher(ticket).find());
        assertTrue(Pattern.compile("ticket_status\\s+VARCHAR\\(32\\)\\s+NOT\\s+NULL\\s+COMMENT\\s+'工单状态'", Pattern.CASE_INSENSITIVE)
                .matcher(ticket).find());
        assertTrue(Pattern.compile("resolve_due_at\\s+DATETIME\\s+NULL\\s+COMMENT\\s+'解决截止时间'", Pattern.CASE_INSENSITIVE)
                .matcher(ticket).find());
        assertTrue(Pattern.compile("action_type\\s+VARCHAR\\(32\\)\\s+NOT\\s+NULL\\s+COMMENT\\s+'处理动作'", Pattern.CASE_INSENSITIVE)
                .matcher(record).find());
        assertTrue(Pattern.compile("priority\\s+VARCHAR\\(32\\)\\s+NOT\\s+NULL\\s+COMMENT\\s+'工单优先级'", Pattern.CASE_INSENSITIVE)
                .matcher(sla).find());
    }

    /**
     * 验证客户成功回访、对象布局和字段规则表具备租户边界和核心配置字段。
     */
    @Test
    void shouldPersistCustomerSuccessLayoutAndFieldRuleTables() throws IOException {
        String visit = tableDefinition("crm_customer_success_visit", "CRM客户成功回访记录表");
        String layout = tableDefinition("crm_object_layout", "CRM对象布局配置表");
        String rule = tableDefinition("crm_field_rule", "CRM字段规则配置表");

        assertTrue(Pattern.compile("satisfaction_score\\s+INT\\s+NOT\\s+NULL\\s+COMMENT\\s+'满意度评分1到5'", Pattern.CASE_INSENSITIVE)
                .matcher(visit).find());
        assertTrue(Pattern.compile("INDEX\\s+idx_tenant_customer_visit\\s+\\(tenant_id,\\s*customer_id,\\s*visited_at\\)", Pattern.CASE_INSENSITIVE)
                .matcher(visit).find());
        assertTrue(Pattern.compile("field_groups\\s+TEXT\\s+NOT\\s+NULL\\s+COMMENT\\s+'字段分组配置JSON'", Pattern.CASE_INSENSITIVE)
                .matcher(layout).find());
        assertTrue(Pattern.compile("rule_type\\s+VARCHAR\\(32\\)\\s+NOT\\s+NULL\\s+COMMENT\\s+'规则类型'", Pattern.CASE_INSENSITIVE)
                .matcher(rule).find());
        assertTrue(Pattern.compile("condition_stage\\s+VARCHAR\\(64\\)\\s+NULL\\s+COMMENT\\s+'生效阶段条件'", Pattern.CASE_INSENSITIVE)
                .matcher(rule).find());
    }

    /**
     * 验证导入字段映射模板独立成表，并按租户和对象类型建立查询索引。
     */
    @Test
    void shouldPersistImportMappingTemplateTable() throws IOException {
        String definition = tableDefinition("crm_import_mapping_template", "CRM导入字段映射模板表");

        assertTrue(Pattern.compile("tenant_id\\s+BIGINT\\s+NOT\\s+NULL\\s+COMMENT\\s+'租户ID'", Pattern.CASE_INSENSITIVE)
                .matcher(definition)
                .find());
        assertTrue(Pattern.compile("object_type\\s+VARCHAR\\(32\\)\\s+NOT\\s+NULL", Pattern.CASE_INSENSITIVE)
                .matcher(definition)
                .find());
        assertTrue(Pattern.compile("field_mapping_json\\s+TEXT\\s+NOT\\s+NULL", Pattern.CASE_INSENSITIVE)
                .matcher(definition)
                .find());
        assertTrue(Pattern.compile("INDEX\\s+idx_import_template_tenant_object\\s+\\(tenant_id,\\s*object_type\\)", Pattern.CASE_INSENSITIVE)
                .matcher(definition)
                .find());
    }

    /**
     * 验证导入任务和导入批次表记录租户、对象、文件摘要、状态和结果 JSON，后续预检和回滚都以批次为边界。
     */
    @Test
    void shouldPersistTenantImportJobAndBatchTables() throws IOException {
        String jobDefinition = tableDefinition("crm_import_job", "CRM导入任务表");
        String batchDefinition = tableDefinition("crm_import_batch", "CRM导入批次表");

        assertTrue(Pattern.compile("tenant_id\\s+BIGINT\\s+NOT\\s+NULL\\s+COMMENT\\s+'租户ID'", Pattern.CASE_INSENSITIVE)
                .matcher(jobDefinition)
                .find());
        assertTrue(Pattern.compile("object_type\\s+VARCHAR\\(32\\)\\s+NOT\\s+NULL", Pattern.CASE_INSENSITIVE)
                .matcher(jobDefinition)
                .find());
        assertTrue(Pattern.compile("file_name\\s+VARCHAR\\(255\\)\\s+NOT\\s+NULL", Pattern.CASE_INSENSITIVE)
                .matcher(jobDefinition)
                .find());
        assertTrue(Pattern.compile("file_size\\s+BIGINT\\s+NOT\\s+NULL\\s+DEFAULT\\s+0", Pattern.CASE_INSENSITIVE)
                .matcher(jobDefinition)
                .find());
        assertTrue(Pattern.compile("preview_result_json\\s+TEXT\\s+NULL", Pattern.CASE_INSENSITIVE)
                .matcher(jobDefinition)
                .find());
        assertTrue(Pattern.compile("import_result_json\\s+TEXT\\s+NULL", Pattern.CASE_INSENSITIVE)
                .matcher(jobDefinition)
                .find());
        assertTrue(jobDefinition.contains("retry_created已创建重试"));
        assertTrue(jobDefinition.contains("rollback_preview回滚预览"));
        assertTrue(jobDefinition.contains("non_rollbackable不可回滚"));
        assertTrue(Pattern.compile("INDEX\\s+idx_import_job_tenant_status\\s+\\(tenant_id,\\s*status,\\s*created_at\\)", Pattern.CASE_INSENSITIVE)
                .matcher(jobDefinition)
                .find());
        assertTrue(Pattern.compile("job_id\\s+BIGINT\\s+NOT\\s+NULL\\s+COMMENT\\s+'导入任务ID'", Pattern.CASE_INSENSITIVE)
                .matcher(batchDefinition)
                .find());
        assertTrue(Pattern.compile("batch_no\\s+VARCHAR\\(64\\)\\s+NOT\\s+NULL\\s+COMMENT\\s+'批次编号'", Pattern.CASE_INSENSITIVE)
                .matcher(batchDefinition)
                .find());
        assertTrue(Pattern.compile("success_count\\s+INT\\s+NOT\\s+NULL\\s+DEFAULT\\s+0", Pattern.CASE_INSENSITIVE)
                .matcher(batchDefinition)
                .find());
        assertTrue(batchDefinition.contains("retry_created已创建重试"));
        assertTrue(batchDefinition.contains("rollback_preview回滚预览"));
        assertTrue(batchDefinition.contains("non_rollbackable不可回滚"));
        assertTrue(Pattern.compile("UNIQUE\\s+KEY\\s+uk_import_batch_no\\s+\\(tenant_id,\\s*batch_no\\)", Pattern.CASE_INSENSITIVE)
                .matcher(batchDefinition)
                .find());
        assertTrue(Pattern.compile("UNIQUE\\s+KEY\\s+uk_import_job_tenant_id\\s+\\(tenant_id,\\s*id\\)",
                        Pattern.CASE_INSENSITIVE)
                .matcher(jobDefinition)
                .find());
        assertTrue(Pattern.compile("CONSTRAINT\\s+fk_import_batch_job\\s+FOREIGN\\s+KEY\\s+\\(tenant_id,\\s*job_id\\)"
                                + "\\s+REFERENCES\\s+crm_import_job\\s*\\(tenant_id,\\s*id\\)",
                        Pattern.CASE_INSENSITIVE)
                .matcher(batchDefinition)
                .find());
        String patchSql = resourceSql("db/crm_import_consistency_schema_patch.sql");
        assertTrue(patchSql.contains("uk_import_job_tenant_id"));
        assertTrue(patchSql.contains("fk_import_batch_job"));
    }

    /**
     * 验证导入数据质量任务具备租户隔离、幂等、状态处理和导入任务查询索引。
     */
    @Test
    void shouldPersistImportQualityTaskTable() throws IOException {
        String definition = tableDefinition("crm_import_quality_task", "CRM导入数据质量任务表");

        assertTrue(Pattern.compile("tenant_id\\s+BIGINT\\s+NOT\\s+NULL", Pattern.CASE_INSENSITIVE)
                .matcher(definition).find());
        assertTrue(Pattern.compile("import_job_id\\s+BIGINT\\s+NOT\\s+NULL", Pattern.CASE_INSENSITIVE)
                .matcher(definition).find());
        assertTrue(Pattern.compile("task_key\\s+VARCHAR\\(160\\)\\s+NOT\\s+NULL", Pattern.CASE_INSENSITIVE)
                .matcher(definition).find());
        assertTrue(Pattern.compile("issue_type\\s+VARCHAR\\(32\\)\\s+NOT\\s+NULL", Pattern.CASE_INSENSITIVE)
                .matcher(definition).find());
        assertTrue(Pattern.compile("status\\s+VARCHAR\\(16\\)\\s+NOT\\s+NULL\\s+DEFAULT\\s+'pending'", Pattern.CASE_INSENSITIVE)
                .matcher(definition).find());
        assertTrue(Pattern.compile("resolved_by_user_id\\s+BIGINT\\s+NULL", Pattern.CASE_INSENSITIVE)
                .matcher(definition).find());
        assertTrue(Pattern.compile("UNIQUE\\s+KEY\\s+uk_import_quality_task\\s+\\(tenant_id,\\s*import_job_id,\\s*task_key\\)", Pattern.CASE_INSENSITIVE)
                .matcher(definition).find());
        assertTrue(Pattern.compile("INDEX\\s+idx_import_quality_job_status\\s+\\(tenant_id,\\s*import_job_id,\\s*status\\)", Pattern.CASE_INSENSITIVE)
                .matcher(definition).find());
    }

    /**
     * 验证租户部门和成员部门归属字段存在，后续数据权限可基于组织结构计算。
     */
    @Test
    void shouldPersistTenantDepartmentAndMemberDepartment() throws IOException {
        String departmentDefinition = tableDefinition("tenant_department", "租户部门表");
        String memberDefinition = tableDefinition("tenant_member", "企业成员表");

        assertTrue(Pattern.compile("parent_id\\s+BIGINT\\s+NULL\\s+COMMENT\\s+'上级部门ID'", Pattern.CASE_INSENSITIVE)
                .matcher(departmentDefinition)
                .find());
        assertTrue(Pattern.compile("department_name\\s+VARCHAR\\(128\\)\\s+NOT\\s+NULL\\s+COMMENT\\s+'部门名称'", Pattern.CASE_INSENSITIVE)
                .matcher(departmentDefinition)
                .find());
        assertTrue(Pattern.compile("manager_user_id\\s+BIGINT\\s+NULL\\s+COMMENT\\s+'部门负责人用户ID'", Pattern.CASE_INSENSITIVE)
                .matcher(departmentDefinition)
                .find());
        assertTrue(Pattern.compile("sort_order\\s+INT\\s+NOT\\s+NULL\\s+DEFAULT\\s+0\\s+COMMENT\\s+'排序号'", Pattern.CASE_INSENSITIVE)
                .matcher(departmentDefinition)
                .find());
        assertTrue(Pattern.compile("INDEX\\s+idx_tenant_manager\\s+\\(tenant_id,\\s*manager_user_id\\)", Pattern.CASE_INSENSITIVE)
                .matcher(departmentDefinition)
                .find());
        assertTrue(Pattern.compile("department_id\\s+BIGINT\\s+NULL\\s+COMMENT\\s+'所属部门ID'", Pattern.CASE_INSENSITIVE)
                .matcher(memberDefinition)
                .find());
    }

    /**
     * 验证通用对象协作人表支持客户、商机、合同和工单显式共享，并按租户、对象和协作人唯一。
     */
    @Test
    void shouldPersistCrmObjectSharingTable() throws IOException {
        String sharingDefinition = tableDefinition("crm_object_sharing", "CRM对象协作人表");

        assertTrue(sharingDefinition.contains("tenant_id BIGINT NOT NULL COMMENT '租户ID'"));
        assertTrue(sharingDefinition.contains("object_type VARCHAR(32) NOT NULL COMMENT '对象类型：customer客户，opportunity商机，contract合同，ticket工单'"));
        assertTrue(sharingDefinition.contains("object_id BIGINT NOT NULL COMMENT '对象ID'"));
        assertTrue(sharingDefinition.contains("shared_user_id BIGINT NOT NULL COMMENT '协作成员用户ID'"));
        assertTrue(sharingDefinition.contains("permission VARCHAR(32) NOT NULL DEFAULT 'read' COMMENT '协作权限：read查看，follow跟进，edit编辑'"));
        assertTrue(sharingDefinition.contains("UNIQUE KEY uk_tenant_object_shared_user (tenant_id, object_type, object_id, shared_user_id)"));
        assertTrue(sharingDefinition.contains("INDEX idx_tenant_shared_user (tenant_id, shared_user_id, object_type, status)"));
    }

    /**
     * 验证客户沟通记录独立成表，沟通类型和发生时间必须可进入客户时间线。
     */
    @Test
    void shouldPersistCrmCustomerCommunicationTable() throws IOException {
        String communicationDefinition = tableDefinition("crm_customer_communication", "客户沟通记录表");

        assertTrue(Pattern.compile("tenant_id\\s+BIGINT\\s+NOT\\s+NULL\\s+COMMENT\\s+'租户ID'", Pattern.CASE_INSENSITIVE)
                .matcher(communicationDefinition)
                .find());
        assertTrue(Pattern.compile("customer_id\\s+BIGINT\\s+NOT\\s+NULL\\s+COMMENT\\s+'客户ID'", Pattern.CASE_INSENSITIVE)
                .matcher(communicationDefinition)
                .find());
        assertTrue(Pattern.compile("communication_type\\s+VARCHAR\\(32\\)\\s+NOT\\s+NULL\\s+COMMENT\\s+'沟通类型：phone电话，email邮件，meeting会议，im即时消息，other其他'", Pattern.CASE_INSENSITIVE)
                .matcher(communicationDefinition)
                .find());
        assertTrue(Pattern.compile("content\\s+VARCHAR\\(1000\\)\\s+NOT\\s+NULL\\s+COMMENT\\s+'沟通内容'", Pattern.CASE_INSENSITIVE)
                .matcher(communicationDefinition)
                .find());
        assertTrue(Pattern.compile("communicated_at\\s+DATETIME\\s+NOT\\s+NULL\\s+COMMENT\\s+'沟通时间'", Pattern.CASE_INSENSITIVE)
                .matcher(communicationDefinition)
                .find());
        assertTrue(Pattern.compile("INDEX\\s+idx_tenant_customer_communicated\\s+\\(tenant_id,\\s*customer_id,\\s*communicated_at\\)", Pattern.CASE_INSENSITIVE)
                .matcher(communicationDefinition)
                .find());
    }

    /**
     * 验证客户评分变化历史独立成表，评分过程必须绑定租户和客户并可进入客户时间线。
     */
    @Test
    void shouldPersistCrmCustomerScoreHistoryTable() throws IOException {
        String historyDefinition = tableDefinition("crm_customer_score_history", "客户评分变化历史表");

        assertTrue(Pattern.compile("tenant_id\\s+BIGINT\\s+NOT\\s+NULL\\s+COMMENT\\s+'租户ID'", Pattern.CASE_INSENSITIVE)
                .matcher(historyDefinition)
                .find());
        assertTrue(Pattern.compile("customer_id\\s+BIGINT\\s+NOT\\s+NULL\\s+COMMENT\\s+'客户ID'", Pattern.CASE_INSENSITIVE)
                .matcher(historyDefinition)
                .find());
        assertTrue(Pattern.compile("old_score\\s+INT\\s+NOT\\s+NULL\\s+COMMENT\\s+'变更前评分'", Pattern.CASE_INSENSITIVE)
                .matcher(historyDefinition)
                .find());
        assertTrue(Pattern.compile("new_score\\s+INT\\s+NOT\\s+NULL\\s+COMMENT\\s+'变更后评分'", Pattern.CASE_INSENSITIVE)
                .matcher(historyDefinition)
                .find());
        assertTrue(Pattern.compile("old_level\\s+VARCHAR\\(32\\)\\s+NOT\\s+NULL\\s+COMMENT\\s+'变更前等级'", Pattern.CASE_INSENSITIVE)
                .matcher(historyDefinition)
                .find());
        assertTrue(Pattern.compile("new_level\\s+VARCHAR\\(32\\)\\s+NOT\\s+NULL\\s+COMMENT\\s+'变更后等级'", Pattern.CASE_INSENSITIVE)
                .matcher(historyDefinition)
                .find());
        assertTrue(Pattern.compile("change_reason\\s+VARCHAR\\(255\\)\\s+NOT\\s+NULL\\s+COMMENT\\s+'变化原因'", Pattern.CASE_INSENSITIVE)
                .matcher(historyDefinition)
                .find());
        assertTrue(Pattern.compile("actor_user_id\\s+BIGINT\\s+NOT\\s+NULL\\s+COMMENT\\s+'操作人用户ID'", Pattern.CASE_INSENSITIVE)
                .matcher(historyDefinition)
                .find());
        assertTrue(Pattern.compile("INDEX\\s+idx_tenant_customer_changed\\s+\\(tenant_id,\\s*customer_id,\\s*changed_at\\)", Pattern.CASE_INSENSITIVE)
                .matcher(historyDefinition)
                .find());
    }

    /**
     * 验证商机阶段历史独立成表，客户时间线可展示商机推进、赢单和输单过程。
     */
    @Test
    void shouldPersistCrmOpportunityStageHistoryTable() throws IOException {
        String historyDefinition = tableDefinition("crm_opportunity_stage_history", "商机阶段变更历史表");

        assertTrue(Pattern.compile("tenant_id\\s+BIGINT\\s+NOT\\s+NULL\\s+COMMENT\\s+'租户ID'", Pattern.CASE_INSENSITIVE)
                .matcher(historyDefinition)
                .find());
        assertTrue(Pattern.compile("customer_id\\s+BIGINT\\s+NOT\\s+NULL\\s+COMMENT\\s+'客户ID'", Pattern.CASE_INSENSITIVE)
                .matcher(historyDefinition)
                .find());
        assertTrue(Pattern.compile("opportunity_id\\s+BIGINT\\s+NOT\\s+NULL\\s+COMMENT\\s+'商机ID'", Pattern.CASE_INSENSITIVE)
                .matcher(historyDefinition)
                .find());
        assertTrue(Pattern.compile("from_stage\\s+VARCHAR\\(32\\)\\s+NULL\\s+COMMENT\\s+'原阶段'", Pattern.CASE_INSENSITIVE)
                .matcher(historyDefinition)
                .find());
        assertTrue(Pattern.compile("to_stage\\s+VARCHAR\\(32\\)\\s+NOT\\s+NULL\\s+COMMENT\\s+'新阶段'", Pattern.CASE_INSENSITIVE)
                .matcher(historyDefinition)
                .find());
        assertTrue(Pattern.compile("actor_user_id\\s+BIGINT\\s+NOT\\s+NULL\\s+COMMENT\\s+'操作人用户ID'", Pattern.CASE_INSENSITIVE)
                .matcher(historyDefinition)
                .find());
        assertTrue(Pattern.compile("close_type\\s+VARCHAR\\(32\\)\\s+NULL\\s+COMMENT\\s+'关闭类型：won赢单，lost输单，invalid无效关闭'", Pattern.CASE_INSENSITIVE)
                .matcher(historyDefinition)
                .find());
        assertTrue(Pattern.compile("close_reason\\s+VARCHAR\\(255\\)\\s+NULL\\s+COMMENT\\s+'关闭原因'", Pattern.CASE_INSENSITIVE)
                .matcher(historyDefinition)
                .find());
        assertTrue(Pattern.compile("close_competitor\\s+VARCHAR\\(128\\)\\s+NULL\\s+COMMENT\\s+'关闭相关竞品'", Pattern.CASE_INSENSITIVE)
                .matcher(historyDefinition)
                .find());
        assertTrue(Pattern.compile("close_review\\s+VARCHAR\\(500\\)\\s+NULL\\s+COMMENT\\s+'关闭复盘说明'", Pattern.CASE_INSENSITIVE)
                .matcher(historyDefinition)
                .find());
        assertTrue(Pattern.compile("close_next_step\\s+VARCHAR\\(500\\)\\s+NULL\\s+COMMENT\\s+'关闭下一步动作'", Pattern.CASE_INSENSITIVE)
                .matcher(historyDefinition)
                .find());
        assertTrue(Pattern.compile("changed_at\\s+DATETIME\\s+NOT\\s+NULL\\s+DEFAULT\\s+CURRENT_TIMESTAMP\\s+COMMENT\\s+'变更时间'", Pattern.CASE_INSENSITIVE)
                .matcher(historyDefinition)
                .find());
        assertTrue(Pattern.compile("INDEX\\s+idx_tenant_customer_changed\\s+\\(tenant_id,\\s*customer_id,\\s*changed_at\\)", Pattern.CASE_INSENSITIVE)
                .matcher(historyDefinition)
                .find());
    }

    /**
     * 验证商机表具备输单原因字段，老板看板可基于结构化字段做流失归因统计。
     */
    @Test
    void shouldPersistOpportunityLossReason() throws IOException {
        String opportunityDefinition = tableDefinition("crm_opportunity", "CRM销售商机表");

        assertTrue(Pattern.compile("loss_reason\\s+VARCHAR\\(255\\)\\s+NULL\\s+COMMENT\\s+'输单原因'", Pattern.CASE_INSENSITIVE)
                .matcher(opportunityDefinition)
                .find());
        assertTrue(Pattern.compile("lost_competitor\\s+VARCHAR\\(128\\)\\s+NULL\\s+COMMENT\\s+'输单竞争对手'", Pattern.CASE_INSENSITIVE)
                .matcher(opportunityDefinition)
                .find());
        assertTrue(Pattern.compile("lost_review\\s+VARCHAR\\(500\\)\\s+NULL\\s+COMMENT\\s+'输单复盘说明'", Pattern.CASE_INSENSITIVE)
                .matcher(opportunityDefinition)
                .find());
        assertTrue(Pattern.compile("lost_next_step\\s+VARCHAR\\(500\\)\\s+NULL\\s+COMMENT\\s+'输单下一步建议'", Pattern.CASE_INSENSITIVE)
                .matcher(opportunityDefinition)
                .find());
        assertTrue(Pattern.compile("close_type\\s+VARCHAR\\(32\\)\\s+NULL\\s+COMMENT\\s+'关闭类型：won赢单，lost输单，invalid无效关闭'", Pattern.CASE_INSENSITIVE)
                .matcher(opportunityDefinition)
                .find());
        assertTrue(Pattern.compile("close_reason\\s+VARCHAR\\(255\\)\\s+NULL\\s+COMMENT\\s+'关闭原因'", Pattern.CASE_INSENSITIVE)
                .matcher(opportunityDefinition)
                .find());
        assertTrue(Pattern.compile("close_competitor\\s+VARCHAR\\(128\\)\\s+NULL\\s+COMMENT\\s+'关闭相关竞品'", Pattern.CASE_INSENSITIVE)
                .matcher(opportunityDefinition)
                .find());
        assertTrue(Pattern.compile("close_review\\s+VARCHAR\\(500\\)\\s+NULL\\s+COMMENT\\s+'关闭复盘说明'", Pattern.CASE_INSENSITIVE)
                .matcher(opportunityDefinition)
                .find());
        assertTrue(Pattern.compile("close_next_step\\s+VARCHAR\\(500\\)\\s+NULL\\s+COMMENT\\s+'关闭下一步动作'", Pattern.CASE_INSENSITIVE)
                .matcher(opportunityDefinition)
                .find());
        assertTrue(Pattern.compile("source_contract_id\\s+BIGINT\\s+NULL\\s+COMMENT\\s+'续约来源合同ID'", Pattern.CASE_INSENSITIVE)
                .matcher(opportunityDefinition)
                .find());
        assertTrue(Pattern.compile("source_customer_id\\s+BIGINT\\s+NULL\\s+COMMENT\\s+'续约来源客户ID'", Pattern.CASE_INSENSITIVE)
                .matcher(opportunityDefinition)
                .find());
        assertTrue(Pattern.compile("suggestion_reason\\s+VARCHAR\\(255\\)\\s+NULL\\s+COMMENT\\s+'续约商机建议原因'", Pattern.CASE_INSENSITIVE)
                .matcher(opportunityDefinition)
                .find());
        assertTrue(Pattern.compile("source\\s+VARCHAR\\(64\\)\\s+NULL\\s+COMMENT\\s+'商机来源编码'", Pattern.CASE_INSENSITIVE)
                .matcher(opportunityDefinition)
                .find());
        assertTrue(Pattern.compile("remark\\s+VARCHAR\\(500\\)\\s+NULL\\s+COMMENT\\s+'商机备注'", Pattern.CASE_INSENSITIVE)
                .matcher(opportunityDefinition)
                .find());
        assertTrue(Pattern.compile("INDEX\\s+idx_tenant_source_contract\\s+\\(tenant_id,\\s*source_contract_id\\)", Pattern.CASE_INSENSITIVE)
                .matcher(opportunityDefinition)
                .find());
    }

    /**
     * 验证旧库商机导入画像字段有受控补丁，避免来源和备注只能停留在导入模板中。
     */
    @Test
    void shouldPatchOpportunityImportProfileColumns() throws IOException {
        String patchSql = resourceSql("db/crm_opportunity_import_profile_schema_patch.sql");
        String normalizedSql = normalizedSql(patchSql);

        assertTrue(patchSql.contains("CALL add_column_if_missing('crm_opportunity', 'source'"));
        assertTrue(patchSql.contains("CALL add_column_if_missing('crm_opportunity', 'remark'"));
        assertTrue(normalizedSql.contains("source VARCHAR(64) NULL COMMENT '商机来源编码'"));
        assertTrue(normalizedSql.contains("remark VARCHAR(500) NULL COMMENT '商机备注'"));
    }

    /**
     * 验证旧库商机负责人阶段索引有受控补丁升级到包含销售管道，避免多管道商机查询继续复用旧索引口径。
     */
    @Test
    void shouldPatchOpportunityOwnerStageIndexWithPipelineCode() throws IOException {
        String patchSql = resourceSql("db/crm_opportunity_owner_stage_index_schema_patch.sql");

        assertTrue(Pattern.compile("DROP\\s+INDEX\\s+idx_tenant_owner_stage", Pattern.CASE_INSENSITIVE)
                .matcher(patchSql)
                .find());
        assertTrue(Pattern.compile("ADD\\s+INDEX\\s+idx_tenant_owner_stage\\s+\\(tenant_id,\\s*owner_user_id,\\s*pipeline_code,\\s*stage\\)",
                        Pattern.CASE_INSENSITIVE)
                .matcher(patchSql)
                .find());
    }

    /**
     * 验证续约风险处理记录表按租户、客户和风险窗口持久化人工处理状态。
     */
    @Test
    void shouldPersistRenewalRiskHandleRecordTable() throws IOException {
        String table = tableDefinition("crm_renewal_risk_handle_record", "CRM续约风险处理记录表");

        assertTrue(Pattern.compile("risk_window_key\\s+VARCHAR\\(64\\)\\s+NOT\\s+NULL\\s+COMMENT\\s+'风险窗口标识'",
                        Pattern.CASE_INSENSITIVE)
                .matcher(table)
                .find());
        assertTrue(Pattern.compile("status\\s+VARCHAR\\(32\\)\\s+NOT\\s+NULL\\s+COMMENT\\s+'处理状态：processing处理中，resolved已处理，ignored暂不处理'",
                        Pattern.CASE_INSENSITIVE)
                .matcher(table)
                .find());
        assertTrue(Pattern.compile("handled_by_user_id\\s+BIGINT\\s+NOT\\s+NULL\\s+COMMENT\\s+'处理人用户ID'",
                        Pattern.CASE_INSENSITIVE)
                .matcher(table)
                .find());
        assertTrue(Pattern.compile("UNIQUE\\s+KEY\\s+uk_tenant_customer_window\\s+\\(tenant_id,\\s*customer_id,\\s*risk_window_key\\)",
                        Pattern.CASE_INSENSITIVE)
                .matcher(table)
                .find());
    }

    /**
     * 验证销售流程配置独立成表，并在商机表持久化所属销售管道，避免阶段配置只能硬编码在代码中。
     */
    @Test
    void shouldPersistTenantSalesProcessConfigurationTables() throws IOException {
        String pipelineDefinition = tableDefinition("crm_sales_pipeline", "租户销售管道表");
        String stageDefinition = tableDefinition("crm_sales_stage", "租户销售阶段表");
        String lossReasonDefinition = tableDefinition("crm_loss_reason", "租户输单原因表");
        String opportunityDefinition = tableDefinition("crm_opportunity", "CRM销售商机表");

        assertTrue(Pattern.compile("tenant_id\\s+BIGINT\\s+NOT\\s+NULL\\s+COMMENT\\s+'租户ID'",
                        Pattern.CASE_INSENSITIVE)
                .matcher(pipelineDefinition)
                .find());
        assertTrue(Pattern.compile("pipeline_code\\s+VARCHAR\\(64\\)\\s+NOT\\s+NULL\\s+COMMENT\\s+'管道编码'",
                        Pattern.CASE_INSENSITIVE)
                .matcher(pipelineDefinition)
                .find());
        assertTrue(Pattern.compile("UNIQUE\\s+KEY\\s+uk_tenant_pipeline\\s+\\(tenant_id,\\s*pipeline_code\\)",
                        Pattern.CASE_INSENSITIVE)
                .matcher(pipelineDefinition)
                .find());
        assertTrue(Pattern.compile("stage_code\\s+VARCHAR\\(64\\)\\s+NOT\\s+NULL\\s+COMMENT\\s+'阶段编码'",
                        Pattern.CASE_INSENSITIVE)
                .matcher(stageDefinition)
                .find());
        assertTrue(Pattern.compile("stage_type\\s+VARCHAR\\(32\\)\\s+NOT\\s+NULL\\s+DEFAULT\\s+'open'\\s+COMMENT\\s+'阶段类型：open推进中，won赢单，lost输单'",
                        Pattern.CASE_INSENSITIVE)
                .matcher(stageDefinition)
                .find());
        assertTrue(Pattern.compile("win_probability\\s+INT\\s+NOT\\s+NULL\\s+DEFAULT\\s+0\\s+COMMENT\\s+'阶段赢率百分比'",
                        Pattern.CASE_INSENSITIVE)
                .matcher(stageDefinition)
                .find());
        assertTrue(Pattern.compile("stay_limit_days\\s+INT\\s+NOT\\s+NULL\\s+DEFAULT\\s+14\\s+COMMENT\\s+'建议停留天数'",
                        Pattern.CASE_INSENSITIVE)
                .matcher(stageDefinition)
                .find());
        assertTrue(Pattern.compile("required_fields\\s+VARCHAR\\(255\\)\\s+NOT\\s+NULL\\s+DEFAULT\\s+''\\s+COMMENT\\s+'阶段推进必填字段'",
                        Pattern.CASE_INSENSITIVE)
                .matcher(stageDefinition)
                .find());
        assertTrue(Pattern.compile("sort_order\\s+INT\\s+NOT\\s+NULL\\s+DEFAULT\\s+0\\s+COMMENT\\s+'阶段排序'",
                        Pattern.CASE_INSENSITIVE)
                .matcher(stageDefinition)
                .find());
        assertTrue(Pattern.compile("UNIQUE\\s+KEY\\s+uk_tenant_pipeline_stage\\s+\\(tenant_id,\\s*pipeline_code,\\s*stage_code\\)",
                        Pattern.CASE_INSENSITIVE)
                .matcher(stageDefinition)
                .find());
        assertTrue(Pattern.compile("reason_code\\s+VARCHAR\\(64\\)\\s+NOT\\s+NULL\\s+COMMENT\\s+'输单原因编码'",
                        Pattern.CASE_INSENSITIVE)
                .matcher(lossReasonDefinition)
                .find());
        assertTrue(Pattern.compile("UNIQUE\\s+KEY\\s+uk_tenant_loss_reason\\s+\\(tenant_id,\\s*reason_code\\)",
                        Pattern.CASE_INSENSITIVE)
                .matcher(lossReasonDefinition)
                .find());
        assertTrue(Pattern.compile("pipeline_code\\s+VARCHAR\\(64\\)\\s+NOT\\s+NULL\\s+DEFAULT\\s+'default'\\s+COMMENT\\s+'销售管道编码'",
                        Pattern.CASE_INSENSITIVE)
                .matcher(opportunityDefinition)
                .find());
    }

    /**
     * 验证线索表具备电话和邮箱字段，为后续联系方式维度重复识别提供结构化基础。
     */
    @Test
    void shouldPersistLeadPhoneAndEmailFields() throws IOException {
        String leadDefinition = tableDefinition("crm_lead", "CRM线索表");

        assertTrue(Pattern.compile("phone\\s+VARCHAR\\(32\\)\\s+NULL\\s+COMMENT\\s+'联系电话'", Pattern.CASE_INSENSITIVE)
                .matcher(leadDefinition)
                .find());
        assertTrue(Pattern.compile("email\\s+VARCHAR\\(128\\)\\s+NULL\\s+COMMENT\\s+'联系邮箱'", Pattern.CASE_INSENSITIVE)
                .matcher(leadDefinition)
                .find());
        assertTrue(Pattern.compile("company\\s+VARCHAR\\(128\\)\\s+NULL\\s+COMMENT\\s+'线索公司'", Pattern.CASE_INSENSITIVE)
                .matcher(leadDefinition)
                .find());
        assertTrue(Pattern.compile("remark\\s+VARCHAR\\(500\\)\\s+NULL\\s+COMMENT\\s+'线索备注'", Pattern.CASE_INSENSITIVE)
                .matcher(leadDefinition)
                .find());
        assertTrue(Pattern.compile("INDEX\\s+idx_tenant_phone\\s+\\(tenant_id,\\s*phone\\)", Pattern.CASE_INSENSITIVE)
                .matcher(leadDefinition)
                .find());
        assertTrue(Pattern.compile("INDEX\\s+idx_tenant_email\\s+\\(tenant_id,\\s*email\\)", Pattern.CASE_INSENSITIVE)
                .matcher(leadDefinition)
                .find());
    }

    /**
     * 验证线索表具备渠道归因字段，公开表单和导入线索可保留活动及 UTM 来源。
     */
    @Test
    void shouldPersistLeadAttributionFields() throws IOException {
        String leadDefinition = tableDefinition("crm_lead", "CRM线索表");

        assertTrue(Pattern.compile("channel\\s+VARCHAR\\(64\\)\\s+NULL\\s+COMMENT\\s+'获客渠道'", Pattern.CASE_INSENSITIVE)
                .matcher(leadDefinition)
                .find());
        assertTrue(Pattern.compile("campaign\\s+VARCHAR\\(128\\)\\s+NULL\\s+COMMENT\\s+'营销活动'", Pattern.CASE_INSENSITIVE)
                .matcher(leadDefinition)
                .find());
        assertTrue(Pattern.compile("utm_source\\s+VARCHAR\\(128\\)\\s+NULL\\s+COMMENT\\s+'UTM来源'", Pattern.CASE_INSENSITIVE)
                .matcher(leadDefinition)
                .find());
        assertTrue(Pattern.compile("utm_medium\\s+VARCHAR\\(128\\)\\s+NULL\\s+COMMENT\\s+'UTM媒介'", Pattern.CASE_INSENSITIVE)
                .matcher(leadDefinition)
                .find());
        assertTrue(Pattern.compile("utm_campaign\\s+VARCHAR\\(128\\)\\s+NULL\\s+COMMENT\\s+'UTM活动'", Pattern.CASE_INSENSITIVE)
                .matcher(leadDefinition)
                .find());
        assertTrue(Pattern.compile("utm_content\\s+VARCHAR\\(128\\)\\s+NULL\\s+COMMENT\\s+'UTM内容'", Pattern.CASE_INSENSITIVE)
                .matcher(leadDefinition)
                .find());
        assertTrue(Pattern.compile("utm_term\\s+VARCHAR\\(128\\)\\s+NULL\\s+COMMENT\\s+'UTM关键词'", Pattern.CASE_INSENSITIVE)
                .matcher(leadDefinition)
                .find());
        assertTrue(Pattern.compile("INDEX\\s+idx_tenant_channel\\s+\\(tenant_id,\\s*channel\\)", Pattern.CASE_INSENSITIVE)
                .matcher(leadDefinition)
                .find());
    }

    /**
     * 验证站内 Campaign 对象具备租户隔离、负责人、预算、状态和时间窗口字段，为线索归因对象化提供基础。
     */
    @Test
    void shouldPersistCrmCampaignTableWithTenantOwnerAndStatusIndexes() throws IOException {
        String definition = tableDefinition("crm_campaign", "CRM营销活动表");

        assertTrue(Pattern.compile("tenant_id\\s+BIGINT\\s+NOT\\s+NULL\\s+COMMENT\\s+'租户ID'", Pattern.CASE_INSENSITIVE)
                .matcher(definition).find());
        assertTrue(Pattern.compile("campaign_code\\s+VARCHAR\\(64\\)\\s+NOT\\s+NULL\\s+COMMENT\\s+'活动编码'", Pattern.CASE_INSENSITIVE)
                .matcher(definition).find());
        assertTrue(Pattern.compile("campaign_name\\s+VARCHAR\\(128\\)\\s+NOT\\s+NULL\\s+COMMENT\\s+'活动名称'", Pattern.CASE_INSENSITIVE)
                .matcher(definition).find());
        assertTrue(Pattern.compile("source\\s+VARCHAR\\(64\\)\\s+NULL\\s+COMMENT\\s+'来源分类'", Pattern.CASE_INSENSITIVE)
                .matcher(definition).find());
        assertTrue(Pattern.compile("channel\\s+VARCHAR\\(64\\)\\s+NULL\\s+COMMENT\\s+'获客渠道'", Pattern.CASE_INSENSITIVE)
                .matcher(definition).find());
        assertTrue(Pattern.compile("batch_code\\s+VARCHAR\\(64\\)\\s+NULL\\s+COMMENT\\s+'活动批次编码'", Pattern.CASE_INSENSITIVE)
                .matcher(definition).find());
        assertTrue(Pattern.compile("owner_user_id\\s+BIGINT\\s+NULL\\s+COMMENT\\s+'负责人用户ID'", Pattern.CASE_INSENSITIVE)
                .matcher(definition).find());
        assertTrue(Pattern.compile("budget_cent\\s+BIGINT\\s+NOT\\s+NULL\\s+DEFAULT\\s+0\\s+COMMENT\\s+'预算金额\\(分\\)'", Pattern.CASE_INSENSITIVE)
                .matcher(definition).find());
        assertTrue(Pattern.compile("budget_type\\s+VARCHAR\\(32\\)\\s+NOT\\s+NULL\\s+DEFAULT\\s+'manual'\\s+COMMENT\\s+'预算口径'", Pattern.CASE_INSENSITIVE)
                .matcher(definition).find());
        assertTrue(Pattern.compile("status\\s+VARCHAR\\(32\\)\\s+NOT\\s+NULL\\s+DEFAULT\\s+'draft'\\s+COMMENT\\s+'状态'", Pattern.CASE_INSENSITIVE)
                .matcher(definition).find());
        assertTrue(Pattern.compile("start_at\\s+DATETIME\\s+NULL\\s+COMMENT\\s+'开始时间'", Pattern.CASE_INSENSITIVE)
                .matcher(definition).find());
        assertTrue(Pattern.compile("end_at\\s+DATETIME\\s+NULL\\s+COMMENT\\s+'结束时间'", Pattern.CASE_INSENSITIVE)
                .matcher(definition).find());
        assertTrue(Pattern.compile("UNIQUE\\s+KEY\\s+uk_campaign_tenant_code\\s+\\(tenant_id,\\s*campaign_code\\)", Pattern.CASE_INSENSITIVE)
                .matcher(definition).find());
        assertTrue(Pattern.compile("INDEX\\s+idx_campaign_tenant_status\\s+\\(tenant_id,\\s*status,\\s*start_at\\)", Pattern.CASE_INSENSITIVE)
                .matcher(definition).find());
        assertTrue(Pattern.compile("INDEX\\s+idx_campaign_tenant_owner\\s+\\(tenant_id,\\s*owner_user_id,\\s*status\\)", Pattern.CASE_INSENSITIVE)
                .matcher(definition).find());
        assertTrue(Pattern.compile("INDEX\\s+idx_campaign_tenant_batch\\s+\\(tenant_id,\\s*batch_code,\\s*status\\)", Pattern.CASE_INSENSITIVE)
                .matcher(definition).find());

        String patchSql = resourceSql("db/crm_campaign_schema_patch.sql");
        assertTrue(patchSql.contains("CREATE TABLE IF NOT EXISTS crm_campaign"));
        assertTrue(patchSql.contains("uk_campaign_tenant_code"));
        assertTrue(patchSql.contains("idx_campaign_tenant_owner"));
        assertTrue(patchSql.contains("idx_campaign_tenant_batch"));
    }

    /**
     * 验证线索表保存结构化 Campaign 关联和培育字段，保留旧文本 Campaign 的同时支撑评分、SLA 和无效原因。
     */
    @Test
    void shouldPersistLeadCampaignNurtureFieldsAndIndexes() throws IOException {
        String leadDefinition = tableDefinition("crm_lead", "CRM线索表");

        assertTrue(Pattern.compile("campaign_id\\s+BIGINT\\s+NULL\\s+COMMENT\\s+'关联Campaign ID'", Pattern.CASE_INSENSITIVE)
                .matcher(leadDefinition).find());
        assertTrue(Pattern.compile("nurture_stage\\s+VARCHAR\\(32\\)\\s+NOT\\s+NULL\\s+DEFAULT\\s+'new'\\s+COMMENT\\s+'培育阶段：new新线索，nurturing培育中，qualified已合格，invalid无效'", Pattern.CASE_INSENSITIVE)
                .matcher(leadDefinition).find());
        assertTrue(Pattern.compile("lead_score\\s+INT\\s+NOT\\s+NULL\\s+DEFAULT\\s+0\\s+COMMENT\\s+'线索评分'", Pattern.CASE_INSENSITIVE)
                .matcher(leadDefinition).find());
        assertTrue(Pattern.compile("sla_deadline_at\\s+DATETIME\\s+NULL\\s+COMMENT\\s+'首次响应SLA截止时间'", Pattern.CASE_INSENSITIVE)
                .matcher(leadDefinition).find());
        assertTrue(Pattern.compile("first_response_at\\s+DATETIME\\s+NULL\\s+COMMENT\\s+'首次响应时间'", Pattern.CASE_INSENSITIVE)
                .matcher(leadDefinition).find());
        assertTrue(Pattern.compile("invalid_reason\\s+VARCHAR\\(255\\)\\s+NULL\\s+COMMENT\\s+'无效原因'", Pattern.CASE_INSENSITIVE)
                .matcher(leadDefinition).find());
        assertTrue(Pattern.compile("INDEX\\s+idx_tenant_campaign\\s+\\(tenant_id,\\s*campaign_id\\)", Pattern.CASE_INSENSITIVE)
                .matcher(leadDefinition).find());
        assertTrue(Pattern.compile("INDEX\\s+idx_tenant_nurture_stage\\s+\\(tenant_id,\\s*nurture_stage,\\s*sla_deadline_at\\)", Pattern.CASE_INSENSITIVE)
                .matcher(leadDefinition).find());
    }

    /**
     * 验证线索培育补丁为幂等结构补丁且不包含清空或删除业务数据的高风险语句。
     */
    @Test
    void shouldKeepLeadCampaignNurtureSchemaPatchDataSafe() throws IOException {
        String sql = resourceSql("db/crm_lead_campaign_nurture_schema_patch.sql");
        String normalizedSql = normalizedSql(sql);

        assertTrue(sql.contains("CALL add_column_if_missing('crm_lead', 'campaign_id'"));
        assertTrue(normalizedSql.contains("nurture_stage VARCHAR(32) NOT NULL DEFAULT 'new' COMMENT '培育阶段"));
        assertTrue(sql.contains("CALL add_index_if_missing('crm_lead', 'idx_tenant_campaign'"));
        assertTrue(sql.contains("CALL add_index_if_missing('crm_lead', 'idx_tenant_nurture_stage'"));
        assertFalse(Pattern.compile("\\b(drop\\s+database|drop\\s+table|truncate|delete\\s+from)\\b",
                        Pattern.CASE_INSENSITIVE)
                .matcher(sql)
                .find());
    }

    /**
     * 验证销售区域、线索队列和队列成员容量表具备租户隔离、启停状态、优先级和容量索引。
     */
    @Test
    void shouldPersistSalesRegionLeadQueueAndQueueMemberTables() throws IOException {
        String regionDefinition = tableDefinition("crm_sales_region", "CRM销售区域表");
        String queueDefinition = tableDefinition("crm_lead_queue", "CRM线索队列表");
        String memberDefinition = tableDefinition("crm_queue_member", "CRM队列成员容量表");

        assertTrue(Pattern.compile("tenant_id\\s+BIGINT\\s+NOT\\s+NULL\\s+COMMENT\\s+'租户ID'", Pattern.CASE_INSENSITIVE)
                .matcher(regionDefinition).find());
        assertTrue(Pattern.compile("region_code\\s+VARCHAR\\(64\\)\\s+NOT\\s+NULL\\s+COMMENT\\s+'区域编码'", Pattern.CASE_INSENSITIVE)
                .matcher(regionDefinition).find());
        assertTrue(Pattern.compile("region_name\\s+VARCHAR\\(128\\)\\s+NOT\\s+NULL\\s+COMMENT\\s+'区域名称'", Pattern.CASE_INSENSITIVE)
                .matcher(regionDefinition).find());
        assertTrue(Pattern.compile("owner_user_id\\s+BIGINT\\s+NULL\\s+COMMENT\\s+'区域负责人用户ID'", Pattern.CASE_INSENSITIVE)
                .matcher(regionDefinition).find());
        assertTrue(Pattern.compile("status\\s+VARCHAR\\(32\\)\\s+NOT\\s+NULL\\s+DEFAULT\\s+'active'\\s+COMMENT\\s+'状态：active启用，disabled停用'", Pattern.CASE_INSENSITIVE)
                .matcher(regionDefinition).find());
        assertTrue(Pattern.compile("UNIQUE\\s+KEY\\s+uk_sales_region_tenant_code\\s+\\(tenant_id,\\s*region_code\\)", Pattern.CASE_INSENSITIVE)
                .matcher(regionDefinition).find());
        assertTrue(Pattern.compile("INDEX\\s+idx_sales_region_tenant_status\\s+\\(tenant_id,\\s*status\\)", Pattern.CASE_INSENSITIVE)
                .matcher(regionDefinition).find());
        assertTrue(Pattern.compile("INDEX\\s+idx_sales_region_tenant_owner\\s+\\(tenant_id,\\s*owner_user_id,\\s*status\\)", Pattern.CASE_INSENSITIVE)
                .matcher(regionDefinition).find());

        assertTrue(Pattern.compile("queue_code\\s+VARCHAR\\(64\\)\\s+NOT\\s+NULL\\s+COMMENT\\s+'队列编码'", Pattern.CASE_INSENSITIVE)
                .matcher(queueDefinition).find());
        assertTrue(Pattern.compile("region_id\\s+BIGINT\\s+NULL\\s+COMMENT\\s+'所属销售区域ID'", Pattern.CASE_INSENSITIVE)
                .matcher(queueDefinition).find());
        assertTrue(Pattern.compile("object_scope\\s+VARCHAR\\(32\\)\\s+NOT\\s+NULL\\s+DEFAULT\\s+'lead'\\s+COMMENT\\s+'适用对象：lead线索，customer客户'", Pattern.CASE_INSENSITIVE)
                .matcher(queueDefinition).find());
        assertTrue(Pattern.compile("priority\\s+INT\\s+NOT\\s+NULL\\s+DEFAULT\\s+100\\s+COMMENT\\s+'规则优先级，数字越小越优先'", Pattern.CASE_INSENSITIVE)
                .matcher(queueDefinition).find());
        assertTrue(Pattern.compile("default_capacity\\s+INT\\s+NOT\\s+NULL\\s+DEFAULT\\s+50\\s+COMMENT\\s+'默认成员容量'", Pattern.CASE_INSENSITIVE)
                .matcher(queueDefinition).find());
        assertTrue(Pattern.compile("claim_limit\\s+INT\\s+NOT\\s+NULL\\s+DEFAULT\\s+20\\s+COMMENT\\s+'单成员领取上限'", Pattern.CASE_INSENSITIVE)
                .matcher(queueDefinition).find());
        assertTrue(Pattern.compile("UNIQUE\\s+KEY\\s+uk_lead_queue_tenant_code\\s+\\(tenant_id,\\s*queue_code\\)", Pattern.CASE_INSENSITIVE)
                .matcher(queueDefinition).find());
        assertTrue(Pattern.compile("INDEX\\s+idx_lead_queue_tenant_status_priority\\s+\\(tenant_id,\\s*status,\\s*priority\\)", Pattern.CASE_INSENSITIVE)
                .matcher(queueDefinition).find());
        assertTrue(Pattern.compile("INDEX\\s+idx_lead_queue_tenant_region\\s+\\(tenant_id,\\s*region_id,\\s*status\\)", Pattern.CASE_INSENSITIVE)
                .matcher(queueDefinition).find());

        assertTrue(Pattern.compile("queue_id\\s+BIGINT\\s+NOT\\s+NULL\\s+COMMENT\\s+'队列ID'", Pattern.CASE_INSENSITIVE)
                .matcher(memberDefinition).find());
        assertTrue(Pattern.compile("member_user_id\\s+BIGINT\\s+NOT\\s+NULL\\s+COMMENT\\s+'成员用户ID'", Pattern.CASE_INSENSITIVE)
                .matcher(memberDefinition).find());
        assertTrue(Pattern.compile("capacity\\s+INT\\s+NOT\\s+NULL\\s+DEFAULT\\s+50\\s+COMMENT\\s+'成员容量上限'", Pattern.CASE_INSENSITIVE)
                .matcher(memberDefinition).find());
        assertTrue(Pattern.compile("current_load\\s+INT\\s+NOT\\s+NULL\\s+DEFAULT\\s+0\\s+COMMENT\\s+'当前分配负载'", Pattern.CASE_INSENSITIVE)
                .matcher(memberDefinition).find());
        assertTrue(Pattern.compile("round_robin_weight\\s+INT\\s+NOT\\s+NULL\\s+DEFAULT\\s+1\\s+COMMENT\\s+'轮询权重'", Pattern.CASE_INSENSITIVE)
                .matcher(memberDefinition).find());
        assertTrue(Pattern.compile("UNIQUE\\s+KEY\\s+uk_queue_member_tenant_user\\s+\\(tenant_id,\\s*queue_id,\\s*member_user_id\\)", Pattern.CASE_INSENSITIVE)
                .matcher(memberDefinition).find());
        assertTrue(Pattern.compile("INDEX\\s+idx_queue_member_tenant_user\\s+\\(tenant_id,\\s*member_user_id,\\s*status\\)", Pattern.CASE_INSENSITIVE)
                .matcher(memberDefinition).find());
        assertTrue(Pattern.compile("INDEX\\s+idx_queue_member_tenant_queue\\s+\\(tenant_id,\\s*queue_id,\\s*status\\)", Pattern.CASE_INSENSITIVE)
                .matcher(memberDefinition).find());
    }

    /**
     * 验证区域队列补丁只做幂等建表，避免清空或删除现有业务数据。
     */
    @Test
    void shouldKeepAssignmentRegionQueueSchemaPatchDataSafe() throws IOException {
        String sql = resourceSql("db/crm_assignment_region_queue_schema_patch.sql");

        assertTrue(sql.contains("CREATE TABLE IF NOT EXISTS crm_sales_region"));
        assertTrue(sql.contains("CREATE TABLE IF NOT EXISTS crm_lead_queue"));
        assertTrue(sql.contains("CREATE TABLE IF NOT EXISTS crm_queue_member"));
        assertTrue(sql.contains("uk_sales_region_tenant_code"));
        assertTrue(sql.contains("uk_lead_queue_tenant_code"));
        assertTrue(sql.contains("uk_queue_member_tenant_user"));
        assertFalse(Pattern.compile("\\b(drop\\s+database|drop\\s+table|truncate|delete\\s+from)\\b",
                        Pattern.CASE_INSENSITIVE)
                .matcher(sql)
                .find());
    }

    /**
     * 验证线索表具备队列归属、队列状态和经理复核字段，为后续分配与领取流程留痕。
     */
    @Test
    void shouldPersistLeadQueueAssignmentAndReviewFields() throws IOException {
        String leadDefinition = tableDefinition("crm_lead", "CRM线索表");

        assertTrue(Pattern.compile("queue_id\\s+BIGINT\\s+NULL\\s+COMMENT\\s+'所属线索队列ID'", Pattern.CASE_INSENSITIVE)
                .matcher(leadDefinition).find());
        assertTrue(Pattern.compile("queue_status\\s+VARCHAR\\(32\\)\\s+NOT\\s+NULL\\s+DEFAULT\\s+'unqueued'\\s+COMMENT\\s+'队列状态：unqueued未入队，queued排队中，assigned已分配，review_pending待复核'", Pattern.CASE_INSENSITIVE)
                .matcher(leadDefinition).find());
        assertTrue(Pattern.compile("assignment_review_status\\s+VARCHAR\\(32\\)\\s+NOT\\s+NULL\\s+DEFAULT\\s+'none'\\s+COMMENT\\s+'分配复核状态：none无需复核，pending待复核，approved已通过，rejected已退回'", Pattern.CASE_INSENSITIVE)
                .matcher(leadDefinition).find());
        assertTrue(Pattern.compile("assignment_reviewed_by_user_id\\s+BIGINT\\s+NULL\\s+COMMENT\\s+'分配复核人用户ID'", Pattern.CASE_INSENSITIVE)
                .matcher(leadDefinition).find());
        assertTrue(Pattern.compile("assignment_reviewed_at\\s+DATETIME\\s+NULL\\s+COMMENT\\s+'分配复核时间'", Pattern.CASE_INSENSITIVE)
                .matcher(leadDefinition).find());
        assertTrue(Pattern.compile("assignment_review_remark\\s+VARCHAR\\(500\\)\\s+NULL\\s+COMMENT\\s+'分配复核备注'", Pattern.CASE_INSENSITIVE)
                .matcher(leadDefinition).find());
        assertTrue(Pattern.compile("INDEX\\s+idx_tenant_queue_status\\s+\\(tenant_id,\\s*queue_id,\\s*queue_status\\)", Pattern.CASE_INSENSITIVE)
                .matcher(leadDefinition).find());
        assertTrue(Pattern.compile("INDEX\\s+idx_tenant_assignment_review\\s+\\(tenant_id,\\s*assignment_review_status\\)", Pattern.CASE_INSENSITIVE)
                .matcher(leadDefinition).find());
    }

    /**
     * 验证线索队列分配补丁为幂等结构补丁，不清空或删除现有线索数据。
     */
    @Test
    void shouldKeepLeadQueueAssignmentSchemaPatchDataSafe() throws IOException {
        String sql = resourceSql("db/crm_lead_assignment_queue_schema_patch.sql");
        String normalizedSql = normalizedSql(sql);

        assertTrue(sql.contains("CALL add_column_if_missing('crm_lead', 'queue_id'"));
        assertTrue(sql.contains("CALL add_column_if_missing('crm_lead', 'queue_status'"));
        assertTrue(sql.contains("CALL add_column_if_missing('crm_lead', 'assignment_review_status'"));
        assertTrue(sql.contains("CALL add_index_if_missing('crm_lead', 'idx_tenant_queue_status'"));
        assertTrue(normalizedSql.contains("assignment_review_remark VARCHAR(500) NULL COMMENT '分配复核备注'"));
        assertFalse(Pattern.compile("\\b(drop\\s+database|drop\\s+table|truncate|delete\\s+from)\\b",
                        Pattern.CASE_INSENSITIVE)
                .matcher(sql)
                .find());
    }

    /**
     * 验证线索和客户负责人允许为空，为未分配线索池和客户池提供数据库结构基础。
     */
    @Test
    void shouldAllowUnassignedLeadAndCustomerPoolOwners() throws IOException {
        String leadDefinition = tableDefinition("crm_lead", "CRM线索表");
        String customerDefinition = tableDefinition("crm_customer", "CRM客户表");

        assertTrue(Pattern.compile("owner_user_id\\s+BIGINT\\s+NULL\\s+COMMENT\\s+'负责人用户ID'", Pattern.CASE_INSENSITIVE)
                .matcher(leadDefinition)
                .find());
        assertTrue(Pattern.compile("owner_user_id\\s+BIGINT\\s+NULL\\s+COMMENT\\s+'负责人用户ID'", Pattern.CASE_INSENSITIVE)
                .matcher(customerDefinition)
                .find());
    }

    /**
     * 验证客户表具备公海规则结构字段，回收、保留、到期提醒和经理复核都能被站内查询。
     */
    @Test
    void shouldPersistCustomerPublicPoolRuleFields() throws IOException {
        String customerDefinition = tableDefinition("crm_customer", "CRM客户表");

        assertTrue(Pattern.compile("public_pool_status\\s+VARCHAR\\(32\\)\\s+NOT\\s+NULL\\s+DEFAULT\\s+'owned'\\s+COMMENT\\s+'公海状态：owned已分配，public_pool公海中，pending_recycle待回收，review_pending待复核'", Pattern.CASE_INSENSITIVE)
                .matcher(customerDefinition)
                .find());
        assertTrue(Pattern.compile("public_pool_reason\\s+VARCHAR\\(255\\)\\s+NULL\\s+COMMENT\\s+'公海回收原因'", Pattern.CASE_INSENSITIVE)
                .matcher(customerDefinition)
                .find());
        assertTrue(Pattern.compile("public_pool_retain_until\\s+DATETIME\\s+NULL\\s+COMMENT\\s+'公海保留截止时间'", Pattern.CASE_INSENSITIVE)
                .matcher(customerDefinition)
                .find());
        assertTrue(Pattern.compile("public_pool_due_at\\s+DATETIME\\s+NULL\\s+COMMENT\\s+'公海到期提醒时间'", Pattern.CASE_INSENSITIVE)
                .matcher(customerDefinition)
                .find());
        assertTrue(Pattern.compile("public_pool_review_status\\s+VARCHAR\\(32\\)\\s+NOT\\s+NULL\\s+DEFAULT\\s+'none'\\s+COMMENT\\s+'公海复核状态：none无需复核，pending待复核，approved已通过，rejected已退回'", Pattern.CASE_INSENSITIVE)
                .matcher(customerDefinition)
                .find());
        assertTrue(Pattern.compile("public_pool_reviewed_by_user_id\\s+BIGINT\\s+NULL\\s+COMMENT\\s+'公海复核人用户ID'", Pattern.CASE_INSENSITIVE)
                .matcher(customerDefinition)
                .find());
        assertTrue(Pattern.compile("public_pool_reviewed_at\\s+DATETIME\\s+NULL\\s+COMMENT\\s+'公海复核时间'", Pattern.CASE_INSENSITIVE)
                .matcher(customerDefinition)
                .find());
        assertTrue(Pattern.compile("public_pool_review_remark\\s+VARCHAR\\(500\\)\\s+NULL\\s+COMMENT\\s+'公海复核备注'", Pattern.CASE_INSENSITIVE)
                .matcher(customerDefinition)
                .find());
        assertTrue(Pattern.compile("INDEX\\s+idx_tenant_public_pool_status\\s+\\(tenant_id,\\s*public_pool_status,\\s*public_pool_due_at\\)", Pattern.CASE_INSENSITIVE)
                .matcher(customerDefinition)
                .find());
        assertTrue(Pattern.compile("INDEX\\s+idx_tenant_public_pool_review\\s+\\(tenant_id,\\s*public_pool_review_status\\)", Pattern.CASE_INSENSITIVE)
                .matcher(customerDefinition)
                .find());
    }

    /**
     * 验证客户公海规则补丁保持幂等，只补结构字段和索引，不清空现有客户数据。
     */
    @Test
    void shouldKeepCustomerPublicPoolRuleSchemaPatchDataSafe() throws IOException {
        String sql = resourceSql("db/crm_customer_public_pool_rule_schema_patch.sql");
        String normalizedSql = normalizedSql(sql);

        assertTrue(sql.contains("CALL add_column_if_missing('crm_customer', 'public_pool_status'"));
        assertTrue(sql.contains("CALL add_column_if_missing('crm_customer', 'public_pool_reason'"));
        assertTrue(sql.contains("CALL add_column_if_missing('crm_customer', 'public_pool_review_status'"));
        assertTrue(sql.contains("CALL add_index_if_missing('crm_customer', 'idx_tenant_public_pool_status'"));
        assertTrue(normalizedSql.contains("public_pool_review_remark VARCHAR(500) NULL COMMENT '公海复核备注'"));
        assertFalse(Pattern.compile("\\b(drop\\s+database|drop\\s+table|truncate|delete\\s+from)\\b",
                        Pattern.CASE_INSENSITIVE)
                .matcher(sql)
                .find());
    }

    /**
     * 验证客户表具备优先级字段和租户内优先级索引，便于销售识别重点客户。
     */
    @Test
    void shouldPersistCustomerPriorityField() throws IOException {
        String customerDefinition = tableDefinition("crm_customer", "CRM客户表");

        assertTrue(Pattern.compile("priority\\s+VARCHAR\\(32\\)\\s+NOT\\s+NULL\\s+DEFAULT\\s+'normal'\\s+COMMENT\\s+'客户优先级：normal普通，high高，vip重点'",
                        Pattern.CASE_INSENSITIVE)
                .matcher(customerDefinition)
                .find());
        assertTrue(Pattern.compile("INDEX\\s+idx_tenant_priority\\s+\\(tenant_id,\\s*priority\\)",
                        Pattern.CASE_INSENSITIVE)
                .matcher(customerDefinition)
                .find());
    }

    /**
     * 验证租户 CRM 设置表具备长期未跟进阈值和月度销售目标字段。
     */
    @Test
    void shouldPersistTenantCrmSettingTable() throws IOException {
        String settingDefinition = tableDefinition("crm_tenant_setting", "租户CRM设置表");

        assertTrue(Pattern.compile("tenant_id\\s+BIGINT\\s+NOT\\s+NULL\\s+COMMENT\\s+'租户ID'",
                        Pattern.CASE_INSENSITIVE)
                .matcher(settingDefinition)
                .find());
        assertTrue(Pattern.compile("stale_customer_days\\s+INT\\s+NOT\\s+NULL\\s+DEFAULT\\s+30\\s+COMMENT\\s+'长期未跟进客户天数阈值'",
                        Pattern.CASE_INSENSITIVE)
                .matcher(settingDefinition)
                .find());
        assertTrue(Pattern.compile("monthly_sales_goal_cent\\s+BIGINT\\s+NOT\\s+NULL\\s+DEFAULT\\s+0\\s+COMMENT\\s+'月度销售目标金额分'",
                        Pattern.CASE_INSENSITIVE)
                .matcher(settingDefinition)
                .find());
        assertTrue(Pattern.compile("due_soon_task_hours\\s+INT\\s+NOT\\s+NULL\\s+DEFAULT\\s+24\\s+COMMENT\\s+'任务临近截止提醒小时数'",
                        Pattern.CASE_INSENSITIVE)
                .matcher(settingDefinition)
                .find());
        assertTrue(Pattern.compile("opportunity_close_reminder_days\\s+INT\\s+NOT\\s+NULL\\s+DEFAULT\\s+7\\s+COMMENT\\s+'预计成交临近提醒天数'",
                        Pattern.CASE_INSENSITIVE)
                .matcher(settingDefinition)
                .find());
        assertTrue(Pattern.compile("customer_priority_score_weight\\s+INT\\s+NOT\\s+NULL\\s+DEFAULT\\s+65\\s+COMMENT\\s+'客户评分优先级权重'",
                        Pattern.CASE_INSENSITIVE)
                .matcher(settingDefinition)
                .find());
        assertTrue(Pattern.compile("customer_unfollowed_score_weight\\s+INT\\s+NOT\\s+NULL\\s+DEFAULT\\s+20\\s+COMMENT\\s+'客户评分未跟进权重'",
                        Pattern.CASE_INSENSITIVE)
                .matcher(settingDefinition)
                .find());
        assertTrue(Pattern.compile("customer_opportunity_score_weight\\s+INT\\s+NOT\\s+NULL\\s+DEFAULT\\s+35\\s+COMMENT\\s+'客户评分商机金额权重'",
                        Pattern.CASE_INSENSITIVE)
                .matcher(settingDefinition)
                .find());
        assertTrue(Pattern.compile("UNIQUE\\s+KEY\\s+uk_tenant_setting\\s+\\(tenant_id\\)",
                        Pattern.CASE_INSENSITIVE)
                .matcher(settingDefinition)
                .find());
    }

    /**
     * 验证成员月度销售目标独立成表，目标必须绑定租户、成员和目标月份。
     */
    @Test
    void shouldPersistMemberSalesTargetTable() throws IOException {
        String targetDefinition = tableDefinition("crm_member_sales_target", "成员销售目标表");

        assertTrue(Pattern.compile("tenant_id\\s+BIGINT\\s+NOT\\s+NULL\\s+COMMENT\\s+'租户ID'",
                        Pattern.CASE_INSENSITIVE)
                .matcher(targetDefinition)
                .find());
        assertTrue(Pattern.compile("owner_user_id\\s+BIGINT\\s+NOT\\s+NULL\\s+COMMENT\\s+'目标成员用户ID'",
                        Pattern.CASE_INSENSITIVE)
                .matcher(targetDefinition)
                .find());
        assertTrue(Pattern.compile("target_month\\s+CHAR\\(7\\)\\s+NOT\\s+NULL\\s+COMMENT\\s+'目标月份yyyy-MM'",
                        Pattern.CASE_INSENSITIVE)
                .matcher(targetDefinition)
                .find());
        assertTrue(Pattern.compile("target_period_type\\s+VARCHAR\\(16\\)\\s+NOT\\s+NULL\\s+DEFAULT\\s+'month'",
                        Pattern.CASE_INSENSITIVE)
                .matcher(targetDefinition)
                .find());
        assertTrue(Pattern.compile("target_period_key\\s+VARCHAR\\(16\\)\\s+NOT\\s+NULL\\s+COMMENT\\s+'目标周期键'",
                        Pattern.CASE_INSENSITIVE)
                .matcher(targetDefinition)
                .find());
        assertTrue(Pattern.compile("target_amount_cent\\s+BIGINT\\s+NOT\\s+NULL\\s+DEFAULT\\s+0\\s+COMMENT\\s+'目标成交金额分'",
                        Pattern.CASE_INSENSITIVE)
                .matcher(targetDefinition)
                .find());
        assertTrue(Pattern.compile("UNIQUE\\s+KEY\\s+uk_tenant_owner_month\\s+\\(tenant_id,\\s*owner_user_id,\\s*target_month\\)",
                        Pattern.CASE_INSENSITIVE)
                .matcher(targetDefinition)
                .find());
    }

    /**
     * 验证自动化执行日志独立成表，自动生成跟进任务等规则必须可追踪执行结果。
     */
    @Test
    void shouldPersistAutomationExecutionLogTable() throws IOException {
        String logDefinition = tableDefinition("crm_automation_execution_log", "CRM自动化执行日志表");

        assertTrue(Pattern.compile("tenant_id\\s+BIGINT\\s+NOT\\s+NULL\\s+COMMENT\\s+'租户ID'",
                        Pattern.CASE_INSENSITIVE)
                .matcher(logDefinition)
                .find());
        assertTrue(Pattern.compile("rule_code\\s+VARCHAR\\(64\\)\\s+NOT\\s+NULL\\s+COMMENT\\s+'规则编码'",
                        Pattern.CASE_INSENSITIVE)
                .matcher(logDefinition)
                .find());
        assertTrue(Pattern.compile("action_type\\s+VARCHAR\\(64\\)\\s+NULL\\s+COMMENT\\s+'动作类型'",
                        Pattern.CASE_INSENSITIVE)
                .matcher(logDefinition)
                .find());
        assertTrue(Pattern.compile("object_type\\s+VARCHAR\\(32\\)\\s+NULL\\s+COMMENT\\s+'对象类型'",
                        Pattern.CASE_INSENSITIVE)
                .matcher(logDefinition)
                .find());
        assertTrue(Pattern.compile("object_id\\s+BIGINT\\s+NULL\\s+COMMENT\\s+'对象ID'",
                        Pattern.CASE_INSENSITIVE)
                .matcher(logDefinition)
                .find());
        assertTrue(Pattern.compile("target_user_id\\s+BIGINT\\s+NULL\\s+COMMENT\\s+'动作目标用户ID'",
                        Pattern.CASE_INSENSITIVE)
                .matcher(logDefinition)
                .find());
        assertTrue(Pattern.compile("idempotency_key\\s+VARCHAR\\(255\\)\\s+NULL\\s+COMMENT\\s+'原子幂等键'",
                        Pattern.CASE_INSENSITIVE)
                .matcher(logDefinition)
                .find());
        assertTrue(Pattern.compile("status\\s+VARCHAR\\(32\\)\\s+NOT\\s+NULL\\s+COMMENT\\s+'执行状态：success成功，skipped跳过，failed失败'",
                        Pattern.CASE_INSENSITIVE)
                .matcher(logDefinition)
                .find());
        assertTrue(Pattern.compile("created_count\\s+INT\\s+NOT\\s+NULL\\s+DEFAULT\\s+0\\s+COMMENT\\s+'创建数量'",
                        Pattern.CASE_INSENSITIVE)
                .matcher(logDefinition)
                .find());
        assertTrue(Pattern.compile("skipped_count\\s+INT\\s+NOT\\s+NULL\\s+DEFAULT\\s+0\\s+COMMENT\\s+'跳过数量'",
                        Pattern.CASE_INSENSITIVE)
                .matcher(logDefinition)
                .find());
        assertTrue(Pattern.compile("INDEX\\s+idx_tenant_executed_at\\s+\\(tenant_id,\\s*executed_at\\)",
                        Pattern.CASE_INSENSITIVE)
                .matcher(logDefinition)
                .find());
        assertTrue(Pattern.compile("INDEX\\s+idx_tenant_rule\\s+\\(tenant_id,\\s*rule_code\\)",
                        Pattern.CASE_INSENSITIVE)
                .matcher(logDefinition)
                .find());
        assertTrue(Pattern.compile("INDEX\\s+idx_tenant_action_object\\s+\\(tenant_id,\\s*rule_code,\\s*action_type,\\s*object_type,\\s*object_id,\\s*target_user_id,\\s*executed_at\\)",
                        Pattern.CASE_INSENSITIVE)
                .matcher(logDefinition)
                .find());
        assertTrue(Pattern.compile("UNIQUE\\s+KEY\\s+uk_tenant_automation_idempotency\\s+\\(tenant_id,\\s*idempotency_key\\)",
                        Pattern.CASE_INSENSITIVE)
                .matcher(logDefinition)
                .find());
    }

    /**
     * 验证自动化规则表支持结构化配置，规则执行器必须能读取触发、条件、动作和重复保护配置。
     */
    @Test
    void shouldPersistStructuredAutomationRuleTable() throws IOException {
        String ruleDefinition = tableDefinition("crm_automation_rule", "租户自定义自动化规则表");

        assertTrue(Pattern.compile("trigger_config\\s+TEXT\\s+NULL\\s+COMMENT\\s+'触发器配置JSON'",
                        Pattern.CASE_INSENSITIVE)
                .matcher(ruleDefinition)
                .find());
        assertTrue(Pattern.compile("condition_config\\s+TEXT\\s+NULL\\s+COMMENT\\s+'条件配置JSON'",
                        Pattern.CASE_INSENSITIVE)
                .matcher(ruleDefinition)
                .find());
        assertTrue(Pattern.compile("action_config\\s+TEXT\\s+NULL\\s+COMMENT\\s+'动作配置JSON'",
                        Pattern.CASE_INSENSITIVE)
                .matcher(ruleDefinition)
                .find());
        assertTrue(Pattern.compile("enabled\\s+TINYINT\\(1\\)\\s+NOT\\s+NULL\\s+DEFAULT\\s+1\\s+COMMENT\\s+'是否启用'",
                        Pattern.CASE_INSENSITIVE)
                .matcher(ruleDefinition)
                .find());
        assertTrue(Pattern.compile("priority\\s+INT\\s+NOT\\s+NULL\\s+DEFAULT\\s+100\\s+COMMENT\\s+'执行优先级'",
                        Pattern.CASE_INSENSITIVE)
                .matcher(ruleDefinition)
                .find());
        assertTrue(Pattern.compile("repeat_protect_key\\s+VARCHAR\\(128\\)\\s+NULL\\s+COMMENT\\s+'重复保护键'",
                        Pattern.CASE_INSENSITIVE)
                .matcher(ruleDefinition)
                .find());
        assertTrue(Pattern.compile("INDEX\\s+idx_tenant_enabled_priority\\s+\\(tenant_id,\\s*enabled,\\s*priority\\)",
                        Pattern.CASE_INSENSITIVE)
                .matcher(ruleDefinition)
                .find());
    }

    /**
     * 验证线索负责人变更历史表具备租户、线索、原负责人、新负责人和操作者字段。
     */
    @Test
    void shouldPersistLeadAssignmentHistoryTableWithTenantAndLeadIndexes() throws IOException {
        String historyDefinition = tableDefinition("crm_lead_assignment_history", "线索负责人变更历史表");

        assertTrue(Pattern.compile("tenant_id\\s+BIGINT\\s+NOT\\s+NULL\\s+COMMENT\\s+'租户ID'", Pattern.CASE_INSENSITIVE)
                .matcher(historyDefinition)
                .find());
        assertTrue(Pattern.compile("lead_id\\s+BIGINT\\s+NOT\\s+NULL\\s+COMMENT\\s+'线索ID'", Pattern.CASE_INSENSITIVE)
                .matcher(historyDefinition)
                .find());
        assertTrue(Pattern.compile("from_owner_user_id\\s+BIGINT\\s+NULL\\s+COMMENT\\s+'原负责人用户ID'", Pattern.CASE_INSENSITIVE)
                .matcher(historyDefinition)
                .find());
        assertTrue(Pattern.compile("to_owner_user_id\\s+BIGINT\\s+NULL\\s+COMMENT\\s+'新负责人用户ID'", Pattern.CASE_INSENSITIVE)
                .matcher(historyDefinition)
                .find());
        assertTrue(Pattern.compile("actor_user_id\\s+BIGINT\\s+NOT\\s+NULL\\s+COMMENT\\s+'操作人用户ID'", Pattern.CASE_INSENSITIVE)
                .matcher(historyDefinition)
                .find());
        assertTrue(Pattern.compile("INDEX\\s+idx_tenant_lead_assigned\\s+\\(tenant_id,\\s*lead_id,\\s*assigned_at\\)", Pattern.CASE_INSENSITIVE)
                .matcher(historyDefinition)
                .find());
    }

    /**
     * 验证批量交接批次表记录旧负责人、新负责人、操作人和各类对象交接数量。
     */
    @Test
    void shouldPersistCrmHandoverBatchTable() throws IOException {
        String definition = tableDefinition("crm_handover_batch", "CRM批量交接批次表");

        assertTrue(Pattern.compile("from_owner_user_id\\s+BIGINT\\s+NOT\\s+NULL\\s+COMMENT\\s+'原负责人用户ID'", Pattern.CASE_INSENSITIVE)
                .matcher(definition)
                .find());
        assertTrue(Pattern.compile("to_owner_user_id\\s+BIGINT\\s+NOT\\s+NULL\\s+COMMENT\\s+'新负责人用户ID'", Pattern.CASE_INSENSITIVE)
                .matcher(definition)
                .find());
        assertTrue(Pattern.compile("lead_count\\s+INT\\s+NOT\\s+NULL\\s+DEFAULT\\s+0\\s+COMMENT\\s+'交接线索数'", Pattern.CASE_INSENSITIVE)
                .matcher(definition)
                .find());
        assertTrue(Pattern.compile("INDEX\\s+idx_tenant_handover_created\\s+\\(tenant_id,\\s*created_at\\)", Pattern.CASE_INSENSITIVE)
                .matcher(definition)
                .find());
    }

    /**
     * 验证 RBAC 基础表存在角色、权限和角色权限关系，支持后续菜单与按钮权限落库。
     */
    @Test
    void shouldPersistRbacRolePermissionTables() throws IOException {
        String roleDefinition = tableDefinition("sys_role", "角色表");
        String permissionDefinition = tableDefinition("sys_permission", "权限表");
        String rolePermissionDefinition = tableDefinition("sys_role_permission", "角色权限关系表");

        assertTrue(Pattern.compile("role_scope\\s+VARCHAR\\(32\\)\\s+NOT\\s+NULL\\s+COMMENT\\s+'角色范围：tenant租户，platform平台'", Pattern.CASE_INSENSITIVE)
                .matcher(roleDefinition)
                .find());
        assertTrue(Pattern.compile("permission_code\\s+VARCHAR\\(128\\)\\s+NOT\\s+NULL\\s+UNIQUE\\s+COMMENT\\s+'权限编码'", Pattern.CASE_INSENSITIVE)
                .matcher(permissionDefinition)
                .find());
        assertTrue(Pattern.compile("UNIQUE\\s+KEY\\s+uk_role_permission\\s+\\(role_scope,\\s*role_code,\\s*permission_code\\)", Pattern.CASE_INSENSITIVE)
                .matcher(rolePermissionDefinition)
                .find());
    }

    /**
     * 验证初始化脚本内置租户和平台角色权限，避免真实表启用后权限语义与服务兜底不一致。
     */
    @Test
    void shouldSeedBuiltInRbacRolesAndPermissions() throws IOException {
        String dataSql = dataSql();

        assertTrue(dataSql.contains("('owner', '企业所有者', 'tenant', 1, 'all', 'active')"));
        assertTrue(dataSql.contains("('department_manager', '部门主管', 'tenant', 1, 'department_and_children', 'active')"));
        assertTrue(dataSql.contains("('platform_admin', '平台管理员', 'platform', 1, 'all', 'active')"));
        assertTrue(dataSql.contains("('crm.lead.manage', '线索管理', 'crm', 'active')"));
        assertTrue(dataSql.contains("('crm.assignment.manage', '线索分配管理', 'crm', 'active')"));
        assertTrue(dataSql.contains("('billing.manage', '订阅账单管理', 'billing', 'active')"));
        assertTrue(dataSql.contains("('platform.audit.view', '平台审计查看', 'platform', 'active')"));
        assertTrue(dataSql.contains("('platform.rbac.manage', '平台权限管理', 'platform', 'active')"));
        assertTrue(dataSql.contains("('tenant', 'owner', 'billing.manage')"));
        assertTrue(dataSql.contains("('tenant', 'admin', 'crm.assignment.manage')"));
        assertTrue(dataSql.contains("('tenant', 'member', 'crm.follow.manage')"));
        assertTrue(dataSql.contains("('tenant', 'member', 'dashboard.view')"));
        assertTrue(dataSql.contains("('crm.customer.transfer', '客户转移动作', 'crm', 'active')"));
        assertTrue(dataSql.contains("('crm.contract.amount.edit', '合同金额修改动作', 'crm', 'active')"));
        assertTrue(dataSql.contains("('tenant', 'admin', 'crm.customer.transfer')"));
        assertTrue(dataSql.contains("('tenant', 'owner', 'crm.metrics.amount.view')"));
        assertTrue(dataSql.contains("('crm.config.view', '配置中心查看', 'crm', 'active')"));
        assertTrue(dataSql.contains("('crm.config.manage', '配置中心维护', 'crm', 'active')"));
        assertTrue(dataSql.contains("('crm.config.restore', '配置恢复默认值', 'crm', 'active')"));
        assertTrue(dataSql.contains("('tenant', 'owner', 'crm.config.manage')"));
        assertTrue(dataSql.contains("('tenant', 'admin', 'crm.config.restore')"));
        assertTrue(dataSql.contains("('platform', 'platform_operator', 'platform.order.manage')"));
        assertTrue(dataSql.contains("('platform', 'platform_admin', 'platform.rbac.manage')"));
    }

    /**
     * 验证既有环境补丁以幂等方式新增 RBAC 管理权限，且不会错误授予平台运营角色。
     */
    @Test
    void shouldPatchPlatformRbacManagePermissionForExistingDatabases() throws IOException {
        String sql = resourceSql("db/platform_rbac_manage_permission_patch.sql");
        String normalizedSql = normalizedSql(sql);

        assertTrue(normalizedSql.contains(
                "VALUES ('platform.rbac.manage', '平台权限管理', 'platform', 'active')"));
        assertTrue(normalizedSql.contains(
                "VALUES ('platform', 'platform_admin', 'platform.rbac.manage')"));
        assertTrue(normalizedSql.contains("ON DUPLICATE KEY UPDATE"));
        assertFalse(normalizedSql.contains(
                "('platform', 'platform_operator', 'platform.rbac.manage')"));
        assertFalse(Pattern.compile("\\b(drop\\s+database|drop\\s+table|truncate|delete\\s+from)\\b",
                        Pattern.CASE_INSENSITIVE)
                .matcher(sql)
                .find());
    }

    /**
     * 验证内置种子数据使用幂等写法，避免开发库或 CI 重复执行 data.sql 时触发重复键失败。
     */
    @Test
    void shouldUseIdempotentSeedWritesForBuiltInData() throws IOException {
        String dataSql = dataSql();
        Pattern seedInsertPattern = Pattern.compile("\\bINSERT\\s+(IGNORE\\s+)?INTO\\s+(billing_plan|sys_role|sys_permission|sys_role_permission)\\b",
                Pattern.CASE_INSENSITIVE);
        int seedStatementCount = 0;

        for (String statement : dataSql.split(";")) {
            Matcher matcher = seedInsertPattern.matcher(statement);
            if (matcher.find()) {
                seedStatementCount++;
                boolean usesInsertIgnore = matcher.group(1) != null;
                boolean usesDuplicateUpdate = Pattern.compile("\\bON\\s+DUPLICATE\\s+KEY\\s+UPDATE\\b",
                                Pattern.CASE_INSENSITIVE)
                        .matcher(statement)
                        .find();
                assertTrue(usesInsertIgnore || usesDuplicateUpdate,
                        "seed statement must be idempotent: " + matcher.group(2));
            }
        }

        assertTrue(seedStatementCount >= 4);
    }

    /**
     * 验证 M1 真实库验收脚本只包含只读查询，避免试用前验收误改测试库数据。
     */
    @Test
    void shouldKeepM1ReadonlyAcceptanceSqlSafe() throws IOException {
        String sql = resourceSql("db/m1_readonly_acceptance.sql");
        String normalized = sql.toLowerCase();

        assertTrue(normalized.contains("@tenant_id"));
        assertTrue(normalized.contains("from tenant"));
        assertTrue(normalized.contains("from tenant_member"));
        assertTrue(normalized.contains("from crm_customer"));
        assertTrue(normalized.contains("from crm_contact"));
        assertTrue(normalized.contains("from crm_follow_task"));
        assertTrue(normalized.contains("from crm_opportunity"));
        assertTrue(normalized.contains("from billing_subscription"));
        assertFalse(Pattern.compile("\\b(drop|truncate|delete|update|insert|alter|create|replace)\\b",
                        Pattern.CASE_INSENSITIVE)
                .matcher(sql)
                .find());
    }

    /**
     * 验证销售流程结构补丁只补齐缺失结构，不包含清空或删除业务数据的高风险语句。
     */
    @Test
    void shouldKeepSalesProcessSchemaPatchDataSafe() throws IOException {
        String sql = resourceSql("db/crm_sales_process_schema_patch.sql");

        assertTrue(sql.contains("CREATE TABLE IF NOT EXISTS crm_sales_pipeline"));
        assertTrue(sql.contains("CREATE TABLE IF NOT EXISTS crm_sales_stage"));
        assertTrue(sql.contains("CREATE TABLE IF NOT EXISTS crm_loss_reason"));
        assertTrue(sql.contains("'crm_opportunity'"));
        assertTrue(sql.contains("'pipeline_code'"));
        assertTrue(sql.contains("'crm_sales_stage'"));
        assertTrue(sql.contains("'stay_limit_days'"));
        assertTrue(sql.contains("'required_fields'"));
        assertFalse(Pattern.compile("\\b(drop\\s+database|drop\\s+table|truncate|delete\\s+from)\\b",
                        Pattern.CASE_INSENSITIVE)
                .matcher(sql)
                .find());
    }

    /**
     * 验证配置中心结构补丁只补齐表和索引，不包含清空或删除业务数据的高风险语句。
     */
    @Test
    void shouldKeepTenantBusinessConfigSchemaPatchDataSafe() throws IOException {
        String sql = resourceSql("db/crm_tenant_business_config_schema_patch.sql");

        assertTrue(sql.contains("CREATE TABLE IF NOT EXISTS crm_tenant_business_config"));
        assertTrue(sql.contains("CREATE TABLE IF NOT EXISTS crm_tenant_dictionary_item"));
        assertTrue(sql.contains("CREATE TABLE IF NOT EXISTS crm_tenant_stage_config"));
        assertTrue(sql.contains("CREATE TABLE IF NOT EXISTS crm_tenant_field_config"));
        assertFalse(Pattern.compile("\\b(drop\\s+database|drop\\s+table|truncate|delete\\s+from)\\b",
                        Pattern.CASE_INSENSITIVE)
                .matcher(sql)
                .find());
    }

    /**
     * 验证编号规则结构补丁只补齐字段、索引和配置表，不包含清空或删除业务数据的高风险语句。
     */
    @Test
    void shouldKeepTenantNumberingRuleSchemaPatchDataSafe() throws IOException {
        String sql = resourceSql("db/crm_tenant_numbering_rule_schema_patch.sql");
        String normalizedSql = normalizedSql(sql);

        assertTrue(sql.contains("CREATE TABLE IF NOT EXISTS crm_tenant_numbering_rule"));
        assertTrue(sql.contains("CALL add_column_if_missing('crm_customer', 'customer_no'"));
        assertTrue(normalizedSql.contains("customer_no VARCHAR(64) NULL COMMENT '客户编号'"));
        assertTrue(sql.contains("SET customer_no = CONCAT('CUSTHIS', id)"));
        assertTrue(normalizedSql.contains("customer_no VARCHAR(64) NOT NULL COMMENT '客户编号'"));
        assertTrue(sql.contains("CALL add_column_if_missing('crm_ticket', 'ticket_no'"));
        assertTrue(normalizedSql.contains("ticket_no VARCHAR(64) NULL COMMENT '工单编号'"));
        assertTrue(sql.contains("SET ticket_no = CONCAT('TICKETHIS', id)"));
        assertTrue(normalizedSql.contains("ticket_no VARCHAR(64) NOT NULL COMMENT '工单编号'"));
        assertTrue(sql.contains("CALL add_column_if_missing('crm_visit_plan', 'visit_no'"));
        assertTrue(normalizedSql.contains("visit_no VARCHAR(64) NULL COMMENT '拜访计划编号'"));
        assertTrue(sql.contains("SET visit_no = CONCAT('VISITHIS', id)"));
        assertTrue(normalizedSql.contains("visit_no VARCHAR(64) NOT NULL COMMENT '拜访计划编号'"));
        assertTrue(normalizedSql.contains("UNIQUE KEY uk_tenant_customer_no (tenant_id, customer_no)"));
        assertTrue(normalizedSql.contains("UNIQUE KEY uk_tenant_ticket_no (tenant_id, ticket_no)"));
        assertTrue(normalizedSql.contains("UNIQUE KEY uk_tenant_visit_no (tenant_id, visit_no)"));
        assertFalse(Pattern.compile("LPAD\\s*\\(\\s*id\\s*,\\s*8\\s*,",
                        Pattern.CASE_INSENSITIVE)
                .matcher(sql)
                .find());
        assertFalse(Pattern.compile("\\b(drop\\s+database|drop\\s+table|truncate|delete\\s+from)\\b",
                        Pattern.CASE_INSENSITIVE)
                .matcher(sql)
                .find());
    }

    /**
     * 验证租户初始化状态表具备租户唯一状态、模板版本、失败原因和幂等计数字段。
     */
    @Test
    void shouldPersistTenantInitializationStatusTable() throws IOException {
        String definition = tableDefinition("crm_tenant_initialization_status", "租户初始化状态表");

        assertTrue(Pattern.compile("tenant_id\\s+BIGINT\\s+NOT\\s+NULL\\s+COMMENT\\s+'租户ID'",
                        Pattern.CASE_INSENSITIVE)
                .matcher(definition)
                .find());
        assertTrue(Pattern.compile("template_version\\s+VARCHAR\\(32\\)\\s+NOT\\s+NULL\\s+COMMENT\\s+'模板版本'",
                        Pattern.CASE_INSENSITIVE)
                .matcher(definition)
                .find());
        assertTrue(Pattern.compile("status\\s+VARCHAR\\(32\\)\\s+NOT\\s+NULL\\s+DEFAULT\\s+'pending'\\s+COMMENT\\s+'状态：pending待初始化，success成功，failed失败'",
                        Pattern.CASE_INSENSITIVE)
                .matcher(definition)
                .find());
        assertTrue(Pattern.compile("created_count\\s+INT\\s+NOT\\s+NULL\\s+DEFAULT\\s+0\\s+COMMENT\\s+'本次创建配置数量'",
                        Pattern.CASE_INSENSITIVE)
                .matcher(definition)
                .find());
        assertTrue(Pattern.compile("skipped_count\\s+INT\\s+NOT\\s+NULL\\s+DEFAULT\\s+0\\s+COMMENT\\s+'本次跳过配置数量'",
                        Pattern.CASE_INSENSITIVE)
                .matcher(definition)
                .find());
        assertTrue(Pattern.compile("last_error\\s+VARCHAR\\(500\\)\\s+NULL\\s+COMMENT\\s+'最近失败错误摘要'",
                        Pattern.CASE_INSENSITIVE)
                .matcher(definition)
                .find());
        assertTrue(Pattern.compile("UNIQUE\\s+KEY\\s+uk_tenant_initialization_status\\s+\\(tenant_id\\)",
                        Pattern.CASE_INSENSITIVE)
                .matcher(definition)
                .find());
    }

    /**
     * 验证租户配置历史表结构化记录变更前后值、原因、影响范围和操作者。
     */
    @Test
    void shouldPersistTenantConfigHistoryTable() throws IOException {
        String definition = tableDefinition("crm_tenant_config_history", "租户配置历史表");

        assertTrue(Pattern.compile("config_category\\s+VARCHAR\\(64\\)\\s+NOT\\s+NULL\\s+COMMENT\\s+'配置分类'",
                        Pattern.CASE_INSENSITIVE)
                .matcher(definition)
                .find());
        assertTrue(Pattern.compile("config_key\\s+VARCHAR\\(128\\)\\s+NOT\\s+NULL\\s+COMMENT\\s+'配置键'",
                        Pattern.CASE_INSENSITIVE)
                .matcher(definition)
                .find());
        assertTrue(Pattern.compile("change_type\\s+VARCHAR\\(32\\)\\s+NOT\\s+NULL\\s+COMMENT\\s+'变更类型：created创建，updated更新，restored恢复默认'",
                        Pattern.CASE_INSENSITIVE)
                .matcher(definition)
                .find());
        assertTrue(Pattern.compile("before_value\\s+TEXT\\s+NULL\\s+COMMENT\\s+'变更前值'",
                        Pattern.CASE_INSENSITIVE)
                .matcher(definition)
                .find());
        assertTrue(Pattern.compile("after_value\\s+TEXT\\s+NULL\\s+COMMENT\\s+'变更后值'",
                        Pattern.CASE_INSENSITIVE)
                .matcher(definition)
                .find());
        assertTrue(Pattern.compile("impact_scope\\s+VARCHAR\\(500\\)\\s+NOT\\s+NULL\\s+COMMENT\\s+'影响范围'",
                        Pattern.CASE_INSENSITIVE)
                .matcher(definition)
                .find());
        assertTrue(Pattern.compile("INDEX\\s+idx_tenant_config_history\\s+\\(tenant_id,\\s*config_category,\\s*config_key,\\s*created_at\\)",
                        Pattern.CASE_INSENSITIVE)
                .matcher(definition)
                .find());
    }

    /**
     * 验证初始化与配置历史补丁只创建缺失表，不包含清空或删除业务数据的高风险语句。
     */
    @Test
    void shouldKeepTenantInitializationHistorySchemaPatchDataSafe() throws IOException {
        String sql = resourceSql("db/crm_tenant_initialization_history_schema_patch.sql");

        assertTrue(sql.contains("CREATE TABLE IF NOT EXISTS crm_tenant_initialization_status"));
        assertTrue(sql.contains("CREATE TABLE IF NOT EXISTS crm_tenant_config_history"));
        assertTrue(sql.contains("UNIQUE KEY uk_tenant_initialization_status (tenant_id)"));
        assertTrue(sql.contains("INDEX idx_tenant_config_history (tenant_id, config_category, config_key, created_at)"));
        assertFalse(Pattern.compile("\\b(drop\\s+database|drop\\s+table|truncate|delete\\s+from)\\b",
                        Pattern.CASE_INSENSITIVE)
                .matcher(sql)
                .find());
    }

    /**
     * 验证平台租户交付状态表记录当前状态、上一状态、变更人、原因和变更时间。
     */
    @Test
    void shouldPersistPlatformTenantDeliveryStatusTables() throws IOException {
        String statusDefinition = tableDefinition("platform_tenant_delivery_status", "平台租户交付状态表");
        String historyDefinition = tableDefinition("platform_tenant_delivery_status_history", "平台租户交付状态历史表");

        assertTrue(Pattern.compile("tenant_id\\s+BIGINT\\s+NOT\\s+NULL\\s+COMMENT\\s+'租户ID'",
                        Pattern.CASE_INSENSITIVE)
                .matcher(statusDefinition)
                .find());
        assertTrue(Pattern.compile("delivery_status\\s+VARCHAR\\(32\\)\\s+NOT\\s+NULL\\s+DEFAULT\\s+'pending_initialization'\\s+COMMENT\\s+'交付状态：pending_initialization待初始化，initialized已初始化，pending_training待培训，trial试用中，production正式使用，suspended暂停，archived归档'",
                        Pattern.CASE_INSENSITIVE)
                .matcher(statusDefinition)
                .find());
        assertTrue(Pattern.compile("previous_status\\s+VARCHAR\\(32\\)\\s+NULL\\s+COMMENT\\s+'上一交付状态'",
                        Pattern.CASE_INSENSITIVE)
                .matcher(statusDefinition)
                .find());
        assertTrue(Pattern.compile("reason\\s+VARCHAR\\(500\\)\\s+NOT\\s+NULL\\s+COMMENT\\s+'状态变更原因'",
                        Pattern.CASE_INSENSITIVE)
                .matcher(statusDefinition)
                .find());
        assertTrue(Pattern.compile("changed_by_user_id\\s+BIGINT\\s+NOT\\s+NULL\\s+COMMENT\\s+'状态变更人用户ID'",
                        Pattern.CASE_INSENSITIVE)
                .matcher(statusDefinition)
                .find());
        assertTrue(Pattern.compile("changed_at\\s+DATETIME\\s+NOT\\s+NULL\\s+DEFAULT\\s+CURRENT_TIMESTAMP\\s+COMMENT\\s+'状态变更时间'",
                        Pattern.CASE_INSENSITIVE)
                .matcher(statusDefinition)
                .find());
        assertTrue(Pattern.compile("UNIQUE\\s+KEY\\s+uk_platform_tenant_delivery_status\\s+\\(tenant_id\\)",
                        Pattern.CASE_INSENSITIVE)
                .matcher(statusDefinition)
                .find());
        assertTrue(Pattern.compile("INDEX\\s+idx_platform_tenant_delivery_status\\s+\\(delivery_status,\\s*changed_at\\)",
                        Pattern.CASE_INSENSITIVE)
                .matcher(statusDefinition)
                .find());

        assertTrue(Pattern.compile("from_status\\s+VARCHAR\\(32\\)\\s+NULL\\s+COMMENT\\s+'原交付状态'",
                        Pattern.CASE_INSENSITIVE)
                .matcher(historyDefinition)
                .find());
        assertTrue(Pattern.compile("to_status\\s+VARCHAR\\(32\\)\\s+NOT\\s+NULL\\s+COMMENT\\s+'目标交付状态'",
                        Pattern.CASE_INSENSITIVE)
                .matcher(historyDefinition)
                .find());
        assertTrue(Pattern.compile("INDEX\\s+idx_platform_tenant_delivery_history\\s+\\(tenant_id,\\s*changed_at\\)",
                        Pattern.CASE_INSENSITIVE)
                .matcher(historyDefinition)
                .find());
    }

    /**
     * 验证租户交付状态结构补丁只创建平台运营表，不包含清空或删除业务数据的高风险语句。
     */
    @Test
    void shouldKeepTenantDeliveryStatusSchemaPatchDataSafe() throws IOException {
        String sql = resourceSql("db/platform_tenant_delivery_status_schema_patch.sql");

        assertTrue(sql.contains("CREATE TABLE IF NOT EXISTS platform_tenant_delivery_status"));
        assertTrue(sql.contains("CREATE TABLE IF NOT EXISTS platform_tenant_delivery_status_history"));
        assertTrue(sql.contains("UNIQUE KEY uk_platform_tenant_delivery_status (tenant_id)"));
        assertTrue(sql.contains("INDEX idx_platform_tenant_delivery_history (tenant_id, changed_at)"));
        assertFalse(Pattern.compile("\\b(drop\\s+database|drop\\s+table|truncate|delete\\s+from)\\b",
                        Pattern.CASE_INSENSITIVE)
                .matcher(sql)
                .find());
    }

    /**
     * 验证试点发布门禁表记录租户、门禁项、状态、检查人、检查时间、阻塞原因、通过备注和豁免字段。
     */
    @Test
    void shouldPersistPilotReleaseGateTable() throws IOException {
        String definition = tableDefinition("platform_pilot_release_gate", "平台试点发布门禁表");

        assertTrue(Pattern.compile("tenant_id\\s+BIGINT\\s+NOT\\s+NULL\\s+COMMENT\\s+'租户ID'",
                        Pattern.CASE_INSENSITIVE)
                .matcher(definition)
                .find());
        assertTrue(Pattern.compile("gate_item\\s+VARCHAR\\(64\\)\\s+NOT\\s+NULL\\s+COMMENT\\s+'门禁项：tenant_initialization租户初始化，configuration_completion配置完成度，data_import数据导入，permission_assignment权限分配，system_health系统健康，security_ops安全运维，backup_drill_record备份演练记录，core_flow_validation核心流程验证'",
                        Pattern.CASE_INSENSITIVE)
                .matcher(definition)
                .find());
        assertTrue(Pattern.compile("status\\s+VARCHAR\\(32\\)\\s+NOT\\s+NULL\\s+DEFAULT\\s+'unchecked'\\s+COMMENT\\s+'状态：unchecked未检查，passed通过，warning警告，blocked阻塞，waived豁免'",
                        Pattern.CASE_INSENSITIVE)
                .matcher(definition)
                .find());
        assertTrue(Pattern.compile("checked_by_user_id\\s+BIGINT\\s+NULL\\s+COMMENT\\s+'检查人用户ID'",
                        Pattern.CASE_INSENSITIVE)
                .matcher(definition)
                .find());
        assertTrue(Pattern.compile("checked_at\\s+DATETIME\\s+NULL\\s+COMMENT\\s+'检查时间'",
                        Pattern.CASE_INSENSITIVE)
                .matcher(definition)
                .find());
        assertTrue(Pattern.compile("block_reason\\s+VARCHAR\\(500\\)\\s+NULL\\s+COMMENT\\s+'阻塞原因'",
                        Pattern.CASE_INSENSITIVE)
                .matcher(definition)
                .find());
        assertTrue(Pattern.compile("pass_remark\\s+VARCHAR\\(500\\)\\s+NULL\\s+COMMENT\\s+'通过备注'",
                        Pattern.CASE_INSENSITIVE)
                .matcher(definition)
                .find());
        assertTrue(Pattern.compile("waiver_reason\\s+VARCHAR\\(500\\)\\s+NULL\\s+COMMENT\\s+'豁免原因'",
                        Pattern.CASE_INSENSITIVE)
                .matcher(definition)
                .find());
        assertTrue(Pattern.compile("waiver_approved_by_user_id\\s+BIGINT\\s+NULL\\s+COMMENT\\s+'豁免审批人用户ID'",
                        Pattern.CASE_INSENSITIVE)
                .matcher(definition)
                .find());
        assertTrue(Pattern.compile("waiver_valid_until\\s+DATETIME\\s+NULL\\s+COMMENT\\s+'豁免有效期'",
                        Pattern.CASE_INSENSITIVE)
                .matcher(definition)
                .find());
        assertTrue(Pattern.compile("UNIQUE\\s+KEY\\s+uk_platform_pilot_release_gate\\s+\\(tenant_id,\\s*gate_item\\)",
                        Pattern.CASE_INSENSITIVE)
                .matcher(definition)
                .find());
        assertTrue(Pattern.compile("INDEX\\s+idx_platform_pilot_gate_tenant_status\\s+\\(tenant_id,\\s*status,\\s*checked_at\\)",
                        Pattern.CASE_INSENSITIVE)
                .matcher(definition)
                .find());
    }

    /**
     * 验证试点发布门禁结构补丁只创建门禁表，不包含清空或删除业务数据的高风险语句。
     */
    @Test
    void shouldKeepPilotReleaseGateSchemaPatchDataSafe() throws IOException {
        String sql = resourceSql("db/platform_pilot_release_gate_schema_patch.sql");

        assertTrue(sql.contains("CREATE TABLE IF NOT EXISTS platform_pilot_release_gate"));
        assertTrue(sql.contains("UNIQUE KEY uk_platform_pilot_release_gate (tenant_id, gate_item)"));
        assertTrue(sql.contains("INDEX idx_platform_pilot_gate_tenant_status (tenant_id, status, checked_at)"));
        assertFalse(Pattern.compile("\\b(drop\\s+database|drop\\s+table|truncate|delete\\s+from)\\b",
                        Pattern.CASE_INSENSITIVE)
                .matcher(sql)
                .find());
    }

    /**
     * 验证试点发布前检查快照表保存聚合结论、阻塞/警告数量、摘要 JSON 和刷新人。
     */
    @Test
    void shouldPersistPilotReleaseReadinessSnapshotTable() throws IOException {
        String definition = tableDefinition("platform_pilot_release_readiness_snapshot", "平台试点发布前检查快照表");

        assertTrue(Pattern.compile("tenant_id\\s+BIGINT\\s+NOT\\s+NULL\\s+COMMENT\\s+'租户ID'",
                        Pattern.CASE_INSENSITIVE)
                .matcher(definition)
                .find());
        assertTrue(Pattern.compile("readiness_status\\s+VARCHAR\\(32\\)\\s+NOT\\s+NULL\\s+COMMENT\\s+'准入结论：ready可进入，warning有警告，blocked阻塞'",
                        Pattern.CASE_INSENSITIVE)
                .matcher(definition)
                .find());
        assertTrue(Pattern.compile("blocking_count\\s+INT\\s+NOT\\s+NULL\\s+DEFAULT\\s+0\\s+COMMENT\\s+'阻塞项数量'",
                        Pattern.CASE_INSENSITIVE)
                .matcher(definition)
                .find());
        assertTrue(Pattern.compile("warning_count\\s+INT\\s+NOT\\s+NULL\\s+DEFAULT\\s+0\\s+COMMENT\\s+'警告项数量'",
                        Pattern.CASE_INSENSITIVE)
                .matcher(definition)
                .find());
        assertTrue(Pattern.compile("summary_json\\s+TEXT\\s+NOT\\s+NULL\\s+COMMENT\\s+'脱敏聚合摘要JSON'",
                        Pattern.CASE_INSENSITIVE)
                .matcher(definition)
                .find());
        assertTrue(Pattern.compile("refreshed_by_user_id\\s+BIGINT\\s+NOT\\s+NULL\\s+COMMENT\\s+'刷新人用户ID'",
                        Pattern.CASE_INSENSITIVE)
                .matcher(definition)
                .find());
        assertTrue(Pattern.compile("refreshed_at\\s+DATETIME\\s+NOT\\s+NULL\\s+DEFAULT\\s+CURRENT_TIMESTAMP\\s+COMMENT\\s+'刷新时间'",
                        Pattern.CASE_INSENSITIVE)
                .matcher(definition)
                .find());
        assertTrue(Pattern.compile("INDEX\\s+idx_platform_pilot_readiness_tenant_time\\s+\\(tenant_id,\\s*refreshed_at\\)",
                        Pattern.CASE_INSENSITIVE)
                .matcher(definition)
                .find());
        assertTrue(Pattern.compile("INDEX\\s+idx_platform_pilot_readiness_status\\s+\\(readiness_status,\\s*refreshed_at\\)",
                        Pattern.CASE_INSENSITIVE)
                .matcher(definition)
                .find());
    }

    /**
     * 验证试点发布前检查快照补丁只创建快照表，不包含清空或删除业务数据的高风险语句。
     */
    @Test
    void shouldKeepPilotReleaseReadinessSnapshotSchemaPatchDataSafe() throws IOException {
        String sql = resourceSql("db/platform_pilot_release_readiness_snapshot_schema_patch.sql");

        assertTrue(sql.contains("CREATE TABLE IF NOT EXISTS platform_pilot_release_readiness_snapshot"));
        assertTrue(sql.contains("INDEX idx_platform_pilot_readiness_tenant_time (tenant_id, refreshed_at)"));
        assertTrue(sql.contains("INDEX idx_platform_pilot_readiness_status (readiness_status, refreshed_at)"));
        assertFalse(Pattern.compile("\\b(drop\\s+database|drop\\s+table|truncate|delete\\s+from)\\b",
                        Pattern.CASE_INSENSITIVE)
                .matcher(sql)
                .find());
    }

    /**
     * 验证试点版本发布记录、租户当前版本和升级历史三类结构能支撑发布追踪和回退说明。
     */
    @Test
    void shouldPersistPilotReleaseVersionTables() throws IOException {
        String versionDefinition = tableDefinition("platform_pilot_release_version", "平台试点版本发布记录表");
        String stateDefinition = tableDefinition("platform_pilot_tenant_version_state", "平台试点租户当前版本表");
        String historyDefinition = tableDefinition("platform_pilot_tenant_version_history", "平台试点租户版本升级历史表");

        assertTrue(Pattern.compile("version_no\\s+VARCHAR\\(32\\)\\s+NOT\\s+NULL\\s+COMMENT\\s+'版本号，后端校验语义化数字格式'",
                        Pattern.CASE_INSENSITIVE)
                .matcher(versionDefinition)
                .find());
        assertTrue(Pattern.compile("release_date\\s+DATE\\s+NOT\\s+NULL\\s+COMMENT\\s+'发布日期'",
                        Pattern.CASE_INSENSITIVE)
                .matcher(versionDefinition)
                .find());
        assertTrue(Pattern.compile("change_summary\\s+VARCHAR\\(1000\\)\\s+NOT\\s+NULL\\s+COMMENT\\s+'变更摘要，不保存敏感配置或内部堆栈'",
                        Pattern.CASE_INSENSITIVE)
                .matcher(versionDefinition)
                .find());
        assertTrue(Pattern.compile("affected_modules\\s+VARCHAR\\(500\\)\\s+NOT\\s+NULL\\s+COMMENT\\s+'影响模块，逗号分隔'",
                        Pattern.CASE_INSENSITIVE)
                .matcher(versionDefinition)
                .find());
        assertTrue(Pattern.compile("rollback_instruction\\s+VARCHAR\\(1000\\)\\s+NOT\\s+NULL\\s+COMMENT\\s+'回滚说明，不保存连接串或凭据'",
                        Pattern.CASE_INSENSITIVE)
                .matcher(versionDefinition)
                .find());
        assertTrue(Pattern.compile("applicable_tenant_ids\\s+VARCHAR\\(1000\\)\\s+NOT\\s+NULL\\s+COMMENT\\s+'适用试点租户ID列表，逗号分隔'",
                        Pattern.CASE_INSENSITIVE)
                .matcher(versionDefinition)
                .find());
        assertTrue(Pattern.compile("UNIQUE\\s+KEY\\s+uk_platform_pilot_release_version_no\\s+\\(version_no\\)",
                        Pattern.CASE_INSENSITIVE)
                .matcher(versionDefinition)
                .find());

        assertTrue(Pattern.compile("tenant_id\\s+BIGINT\\s+NOT\\s+NULL\\s+COMMENT\\s+'租户ID'",
                        Pattern.CASE_INSENSITIVE)
                .matcher(stateDefinition)
                .find());
        assertTrue(Pattern.compile("current_version_no\\s+VARCHAR\\(32\\)\\s+NOT\\s+NULL\\s+COMMENT\\s+'当前试点版本号'",
                        Pattern.CASE_INSENSITIVE)
                .matcher(stateDefinition)
                .find());
        assertTrue(Pattern.compile("last_release_version_id\\s+BIGINT\\s+NOT\\s+NULL\\s+COMMENT\\s+'最近发布记录ID'",
                        Pattern.CASE_INSENSITIVE)
                .matcher(stateDefinition)
                .find());
        assertTrue(Pattern.compile("UNIQUE\\s+KEY\\s+uk_platform_pilot_tenant_version_state\\s+\\(tenant_id\\)",
                        Pattern.CASE_INSENSITIVE)
                .matcher(stateDefinition)
                .find());

        assertTrue(Pattern.compile("previous_version_no\\s+VARCHAR\\(32\\)\\s+NULL\\s+COMMENT\\s+'升级前版本号'",
                        Pattern.CASE_INSENSITIVE)
                .matcher(historyDefinition)
                .find());
        assertTrue(Pattern.compile("version_no\\s+VARCHAR\\(32\\)\\s+NOT\\s+NULL\\s+COMMENT\\s+'升级后版本号'",
                        Pattern.CASE_INSENSITIVE)
                .matcher(historyDefinition)
                .find());
        assertTrue(Pattern.compile("INDEX\\s+idx_platform_pilot_tenant_version_history\\s+\\(tenant_id,\\s*upgraded_at\\)",
                        Pattern.CASE_INSENSITIVE)
                .matcher(historyDefinition)
                .find());
    }

    /**
     * 验证试点版本发布补丁只创建版本记录结构，不包含清空或删除业务数据的高风险语句。
     */
    @Test
    void shouldKeepPilotReleaseVersionSchemaPatchDataSafe() throws IOException {
        String sql = resourceSql("db/platform_pilot_release_version_schema_patch.sql");

        assertTrue(sql.contains("CREATE TABLE IF NOT EXISTS platform_pilot_release_version"));
        assertTrue(sql.contains("CREATE TABLE IF NOT EXISTS platform_pilot_tenant_version_state"));
        assertTrue(sql.contains("CREATE TABLE IF NOT EXISTS platform_pilot_tenant_version_history"));
        assertTrue(sql.contains("UNIQUE KEY uk_platform_pilot_release_version_no (version_no)"));
        assertTrue(sql.contains("UNIQUE KEY uk_platform_pilot_tenant_version_state (tenant_id)"));
        assertTrue(sql.contains("INDEX idx_platform_pilot_tenant_version_history (tenant_id, upgraded_at)"));
        assertFalse(Pattern.compile("\\b(drop\\s+database|drop\\s+table|truncate|delete\\s+from)\\b",
                        Pattern.CASE_INSENSITIVE)
                .matcher(sql)
                .find());
    }

    /**
     * 验证试点反馈和问题表记录租户、提交人、来源、分类、优先级、严重级别、状态和关联模块。
     */
    @Test
    void shouldPersistPilotFeedbackAndIssueTables() throws IOException {
        String feedbackDefinition = tableDefinition("platform_pilot_feedback", "平台试点客户反馈表");
        String issueDefinition = tableDefinition("platform_pilot_issue", "平台试点问题记录表");
        String historyDefinition = tableDefinition("platform_pilot_issue_history", "平台试点问题处理历史表");

        assertTrue(Pattern.compile("tenant_id\\s+BIGINT\\s+NOT\\s+NULL\\s+COMMENT\\s+'租户ID'",
                        Pattern.CASE_INSENSITIVE)
                .matcher(feedbackDefinition)
                .find());
        assertTrue(Pattern.compile("submitted_by_user_id\\s+BIGINT\\s+NOT\\s+NULL\\s+COMMENT\\s+'提交人用户ID'",
                        Pattern.CASE_INSENSITIVE)
                .matcher(feedbackDefinition)
                .find());
        assertTrue(Pattern.compile("category\\s+VARCHAR\\(32\\)\\s+NOT\\s+NULL\\s+COMMENT\\s+'分类：bug缺陷，requirement需求，configuration配置问题，training培训问题，data数据问题，other其他'",
                        Pattern.CASE_INSENSITIVE)
                .matcher(feedbackDefinition)
                .find());
        assertTrue(Pattern.compile("priority\\s+VARCHAR\\(32\\)\\s+NOT\\s+NULL\\s+COMMENT\\s+'优先级：low低，medium中，high高，urgent紧急'",
                        Pattern.CASE_INSENSITIVE)
                .matcher(feedbackDefinition)
                .find());
        assertTrue(Pattern.compile("severity\\s+VARCHAR\\(32\\)\\s+NOT\\s+NULL\\s+COMMENT\\s+'严重级别：minor轻微，major一般，critical严重，blocker阻塞'",
                        Pattern.CASE_INSENSITIVE)
                .matcher(feedbackDefinition)
                .find());
        assertTrue(Pattern.compile("status\\s+VARCHAR\\(32\\)\\s+NOT\\s+NULL\\s+COMMENT\\s+'状态：new新建，confirmed已确认，processing处理中，pending_customer待客户确认，resolved已解决，closed已关闭，deferred暂不处理'",
                        Pattern.CASE_INSENSITIVE)
                .matcher(feedbackDefinition)
                .find());
        assertTrue(Pattern.compile("INDEX\\s+idx_platform_pilot_feedback_tenant_status\\s+\\(tenant_id,\\s*status,\\s*created_at\\)",
                        Pattern.CASE_INSENSITIVE)
                .matcher(feedbackDefinition)
                .find());

        assertTrue(Pattern.compile("tenant_id\\s+BIGINT\\s+NOT\\s+NULL\\s+COMMENT\\s+'租户ID'",
                        Pattern.CASE_INSENSITIVE)
                .matcher(issueDefinition)
                .find());
        assertTrue(Pattern.compile("title\\s+VARCHAR\\(160\\)\\s+NOT\\s+NULL\\s+COMMENT\\s+'标题，不保存凭据或连接串'",
                        Pattern.CASE_INSENSITIVE)
                .matcher(issueDefinition)
                .find());
        assertTrue(Pattern.compile("description\\s+VARCHAR\\(2000\\)\\s+NOT\\s+NULL\\s+COMMENT\\s+'描述，不保存密码、Token、密钥、连接串或堆栈'",
                        Pattern.CASE_INSENSITIVE)
                .matcher(issueDefinition)
                .find());
        assertTrue(Pattern.compile("blocking_pilot\\s+TINYINT\\(1\\)\\s+NOT\\s+NULL\\s+DEFAULT\\s+0\\s+COMMENT\\s+'是否阻塞试点'",
                        Pattern.CASE_INSENSITIVE)
                .matcher(issueDefinition)
                .find());
        assertTrue(Pattern.compile("INDEX\\s+idx_platform_pilot_issue_tenant_status\\s+\\(tenant_id,\\s*status,\\s*created_at\\)",
                        Pattern.CASE_INSENSITIVE)
                .matcher(issueDefinition)
                .find());

        assertTrue(Pattern.compile("issue_id\\s+BIGINT\\s+NOT\\s+NULL\\s+COMMENT\\s+'问题ID'",
                        Pattern.CASE_INSENSITIVE)
                .matcher(historyDefinition)
                .find());
        assertTrue(Pattern.compile("from_status\\s+VARCHAR\\(32\\)\\s+NULL\\s+COMMENT\\s+'原状态'",
                        Pattern.CASE_INSENSITIVE)
                .matcher(historyDefinition)
                .find());
        assertTrue(Pattern.compile("to_status\\s+VARCHAR\\(32\\)\\s+NOT\\s+NULL\\s+COMMENT\\s+'目标状态'",
                        Pattern.CASE_INSENSITIVE)
                .matcher(historyDefinition)
                .find());
        assertTrue(Pattern.compile("INDEX\\s+idx_platform_pilot_issue_history\\s+\\(issue_id,\\s*changed_at\\)",
                        Pattern.CASE_INSENSITIVE)
                .matcher(historyDefinition)
                .find());
    }

    /**
     * 验证试点反馈与问题补丁只创建受控记录表，不包含清空或删除业务数据的高风险语句。
     */
    @Test
    void shouldKeepPilotFeedbackIssueSchemaPatchDataSafe() throws IOException {
        String sql = resourceSql("db/platform_pilot_feedback_issue_schema_patch.sql");

        assertTrue(sql.contains("CREATE TABLE IF NOT EXISTS platform_pilot_feedback"));
        assertTrue(sql.contains("CREATE TABLE IF NOT EXISTS platform_pilot_issue"));
        assertTrue(sql.contains("CREATE TABLE IF NOT EXISTS platform_pilot_issue_history"));
        assertTrue(sql.contains("INDEX idx_platform_pilot_feedback_tenant_status (tenant_id, status, created_at)"));
        assertTrue(sql.contains("INDEX idx_platform_pilot_issue_tenant_status (tenant_id, status, created_at)"));
        assertTrue(sql.contains("INDEX idx_platform_pilot_issue_history (issue_id, changed_at)"));
        assertFalse(Pattern.compile("\\b(drop\\s+database|drop\\s+table|truncate|delete\\s+from)\\b",
                        Pattern.CASE_INSENSITIVE)
                .matcher(sql)
                .find());
    }

    /**
     * 验证试点验收状态和历史表记录状态、负责人、验收时间、结论和备注。
     */
    @Test
    void shouldPersistPilotTenantAcceptanceStatusTables() throws IOException {
        String stateDefinition = tableDefinition("platform_pilot_tenant_acceptance_state", "平台试点租户验收状态表");
        String historyDefinition = tableDefinition("platform_pilot_tenant_acceptance_history", "平台试点租户验收状态历史表");

        assertTrue(Pattern.compile("tenant_id\\s+BIGINT\\s+NOT\\s+NULL\\s+COMMENT\\s+'租户ID'",
                        Pattern.CASE_INSENSITIVE)
                .matcher(stateDefinition)
                .find());
        assertTrue(Pattern.compile("acceptance_status\\s+VARCHAR\\(32\\)\\s+NOT\\s+NULL\\s+COMMENT\\s+'验收状态：not_started未开始，trial试点中，blocked阻塞中，pending_review待复验，accepted已通过，exited已退出'",
                        Pattern.CASE_INSENSITIVE)
                .matcher(stateDefinition)
                .find());
        assertTrue(Pattern.compile("acceptance_owner_user_id\\s+BIGINT\\s+NOT\\s+NULL\\s+COMMENT\\s+'验收负责人用户ID'",
                        Pattern.CASE_INSENSITIVE)
                .matcher(stateDefinition)
                .find());
        assertTrue(Pattern.compile("acceptance_at\\s+DATETIME\\s+NOT\\s+NULL\\s+COMMENT\\s+'验收时间'",
                        Pattern.CASE_INSENSITIVE)
                .matcher(stateDefinition)
                .find());
        assertTrue(Pattern.compile("conclusion\\s+VARCHAR\\(500\\)\\s+NOT\\s+NULL\\s+COMMENT\\s+'验收结论，不保存敏感业务明细'",
                        Pattern.CASE_INSENSITIVE)
                .matcher(stateDefinition)
                .find());
        assertTrue(Pattern.compile("UNIQUE\\s+KEY\\s+uk_platform_pilot_acceptance_state\\s+\\(tenant_id\\)",
                        Pattern.CASE_INSENSITIVE)
                .matcher(stateDefinition)
                .find());

        assertTrue(Pattern.compile("previous_status\\s+VARCHAR\\(32\\)\\s+NULL\\s+COMMENT\\s+'变更前状态'",
                        Pattern.CASE_INSENSITIVE)
                .matcher(historyDefinition)
                .find());
        assertTrue(Pattern.compile("target_status\\s+VARCHAR\\(32\\)\\s+NOT\\s+NULL\\s+COMMENT\\s+'变更后状态'",
                        Pattern.CASE_INSENSITIVE)
                .matcher(historyDefinition)
                .find());
        assertTrue(Pattern.compile("changed_by_user_id\\s+BIGINT\\s+NOT\\s+NULL\\s+COMMENT\\s+'变更人用户ID'",
                        Pattern.CASE_INSENSITIVE)
                .matcher(historyDefinition)
                .find());
        assertTrue(Pattern.compile("INDEX\\s+idx_platform_pilot_acceptance_history\\s+\\(tenant_id,\\s*changed_at\\)",
                        Pattern.CASE_INSENSITIVE)
                .matcher(historyDefinition)
                .find());
    }

    /**
     * 验证试点验收状态补丁只创建状态和历史表，不包含清空或删除业务数据的高风险语句。
     */
    @Test
    void shouldKeepPilotTenantAcceptanceSchemaPatchDataSafe() throws IOException {
        String sql = resourceSql("db/platform_pilot_tenant_acceptance_schema_patch.sql");

        assertTrue(sql.contains("CREATE TABLE IF NOT EXISTS platform_pilot_tenant_acceptance_state"));
        assertTrue(sql.contains("CREATE TABLE IF NOT EXISTS platform_pilot_tenant_acceptance_history"));
        assertTrue(sql.contains("UNIQUE KEY uk_platform_pilot_acceptance_state (tenant_id)"));
        assertTrue(sql.contains("INDEX idx_platform_pilot_acceptance_history (tenant_id, changed_at)"));
        assertFalse(Pattern.compile("\\b(drop\\s+database|drop\\s+table|truncate|delete\\s+from)\\b",
                        Pattern.CASE_INSENSITIVE)
                .matcher(sql)
                .find());
    }

    /**
     * 验证发布回归清单项按租户和版本保存，并支持失败项关联问题记录。
     */
    @Test
    void shouldPersistPilotRegressionChecklistItemTable() throws IOException {
        String definition = tableDefinition("platform_pilot_regression_checklist_item", "平台试点发布回归清单项表");

        assertTrue(Pattern.compile("tenant_id\\s+BIGINT\\s+NOT\\s+NULL\\s+COMMENT\\s+'租户ID'",
                        Pattern.CASE_INSENSITIVE)
                .matcher(definition)
                .find());
        assertTrue(Pattern.compile("version_no\\s+VARCHAR\\(32\\)\\s+NOT\\s+NULL\\s+COMMENT\\s+'试点版本号'",
                        Pattern.CASE_INSENSITIVE)
                .matcher(definition)
                .find());
        assertTrue(Pattern.compile("checklist_item\\s+VARCHAR\\(64\\)\\s+NOT\\s+NULL\\s+COMMENT\\s+'回归清单项编码'",
                        Pattern.CASE_INSENSITIVE)
                .matcher(definition)
                .find());
        assertTrue(Pattern.compile("status\\s+VARCHAR\\(32\\)\\s+NOT\\s+NULL\\s+COMMENT\\s+'状态：pending待检查，passed通过，failed失败，skipped跳过'",
                        Pattern.CASE_INSENSITIVE)
                .matcher(definition)
                .find());
        assertTrue(Pattern.compile("linked_issue_id\\s+BIGINT\\s+NULL\\s+COMMENT\\s+'失败项关联的问题ID'",
                        Pattern.CASE_INSENSITIVE)
                .matcher(definition)
                .find());
        assertTrue(Pattern.compile("UNIQUE\\s+KEY\\s+uk_platform_pilot_regression_item\\s+\\(tenant_id,\\s*version_no,\\s*checklist_item\\)",
                        Pattern.CASE_INSENSITIVE)
                .matcher(definition)
                .find());
        assertTrue(Pattern.compile("INDEX\\s+idx_platform_pilot_regression_status\\s+\\(tenant_id,\\s*version_no,\\s*status\\)",
                        Pattern.CASE_INSENSITIVE)
                .matcher(definition)
                .find());
    }

    /**
     * 验证发布回归清单补丁只创建清单项表，不包含清空或删除业务数据的高风险语句。
     */
    @Test
    void shouldKeepPilotRegressionChecklistSchemaPatchDataSafe() throws IOException {
        String sql = resourceSql("db/platform_pilot_regression_checklist_schema_patch.sql");

        assertTrue(sql.contains("CREATE TABLE IF NOT EXISTS platform_pilot_regression_checklist_item"));
        assertTrue(sql.contains("UNIQUE KEY uk_platform_pilot_regression_item (tenant_id, version_no, checklist_item)"));
        assertTrue(sql.contains("INDEX idx_platform_pilot_regression_status (tenant_id, version_no, status)"));
        assertFalse(Pattern.compile("\\b(drop\\s+database|drop\\s+table|truncate|delete\\s+from)\\b",
                        Pattern.CASE_INSENSITIVE)
                .matcher(sql)
                .find());
    }

    /**
     * 验证平台租户运营备注和跟进待办独立成表，不复用租户 CRM 备注或跟进任务表。
     */
    @Test
    void shouldPersistPlatformTenantOpsNoteAndTodoTables() throws IOException {
        String noteDefinition = tableDefinition("platform_tenant_ops_note", "平台租户运营备注表");
        String todoDefinition = tableDefinition("platform_tenant_ops_todo", "平台租户运营待办表");

        assertTrue(Pattern.compile("tenant_id\\s+BIGINT\\s+NOT\\s+NULL\\s+COMMENT\\s+'租户ID'",
                        Pattern.CASE_INSENSITIVE)
                .matcher(noteDefinition)
                .find());
        assertTrue(Pattern.compile("note_type\\s+VARCHAR\\(32\\)\\s+NOT\\s+NULL\\s+DEFAULT\\s+'follow_up'\\s+COMMENT\\s+'备注类型：follow_up跟进，delivery_issue交付问题，result处理结果'",
                        Pattern.CASE_INSENSITIVE)
                .matcher(noteDefinition)
                .find());
        assertTrue(Pattern.compile("content\\s+VARCHAR\\(1000\\)\\s+NOT\\s+NULL\\s+COMMENT\\s+'运营备注内容'",
                        Pattern.CASE_INSENSITIVE)
                .matcher(noteDefinition)
                .find());
        assertTrue(Pattern.compile("next_follow_at\\s+DATETIME\\s+NULL\\s+COMMENT\\s+'下一步跟进时间'",
                        Pattern.CASE_INSENSITIVE)
                .matcher(noteDefinition)
                .find());
        assertTrue(Pattern.compile("deleted\\s+TINYINT\\(1\\)\\s+NOT\\s+NULL\\s+DEFAULT\\s+0\\s+COMMENT\\s+'是否软删除'",
                        Pattern.CASE_INSENSITIVE)
                .matcher(noteDefinition)
                .find());
        assertTrue(Pattern.compile("INDEX\\s+idx_platform_ops_note_tenant_created\\s+\\(tenant_id,\\s*deleted,\\s*created_at\\)",
                        Pattern.CASE_INSENSITIVE)
                .matcher(noteDefinition)
                .find());

        assertTrue(Pattern.compile("note_id\\s+BIGINT\\s+NOT\\s+NULL\\s+COMMENT\\s+'运营备注ID'",
                        Pattern.CASE_INSENSITIVE)
                .matcher(todoDefinition)
                .find());
        assertTrue(Pattern.compile("status\\s+VARCHAR\\(32\\)\\s+NOT\\s+NULL\\s+DEFAULT\\s+'pending'\\s+COMMENT\\s+'状态：pending待完成，completed已完成，canceled已取消'",
                        Pattern.CASE_INSENSITIVE)
                .matcher(todoDefinition)
                .find());
        assertTrue(Pattern.compile("due_at\\s+DATETIME\\s+NOT\\s+NULL\\s+COMMENT\\s+'跟进截止时间'",
                        Pattern.CASE_INSENSITIVE)
                .matcher(todoDefinition)
                .find());
        assertTrue(Pattern.compile("UNIQUE\\s+KEY\\s+uk_platform_ops_todo_note\\s+\\(note_id\\)",
                        Pattern.CASE_INSENSITIVE)
                .matcher(todoDefinition)
                .find());
        assertTrue(Pattern.compile("INDEX\\s+idx_platform_ops_todo_tenant_status_due\\s+\\(tenant_id,\\s*status,\\s*due_at\\)",
                        Pattern.CASE_INSENSITIVE)
                .matcher(todoDefinition)
                .find());
    }

    /**
     * 验证平台运营备注补丁只创建平台运营表，不包含清空或删除业务数据的高风险语句。
     */
    @Test
    void shouldKeepPlatformTenantOpsNoteSchemaPatchDataSafe() throws IOException {
        String sql = resourceSql("db/platform_tenant_ops_note_schema_patch.sql");

        assertTrue(sql.contains("CREATE TABLE IF NOT EXISTS platform_tenant_ops_note"));
        assertTrue(sql.contains("CREATE TABLE IF NOT EXISTS platform_tenant_ops_todo"));
        assertTrue(sql.contains("UNIQUE KEY uk_platform_ops_todo_note (note_id)"));
        assertTrue(sql.contains("INDEX idx_platform_ops_todo_tenant_status_due (tenant_id, status, due_at)"));
        assertFalse(Pattern.compile("\\b(drop\\s+database|drop\\s+table|truncate|delete\\s+from)\\b",
                        Pattern.CASE_INSENSITIVE)
                .matcher(sql)
                .find());
    }

    /**
     * 验证平台异常事件独立成表，并通过摘要指纹唯一约束支撑重复事件聚合。
     */
    @Test
    void shouldPersistPlatformOpsEventTableForAggregatedEvents() throws IOException {
        String eventDefinition = tableDefinition("platform_ops_event", "平台异常事件表");

        assertTrue(Pattern.compile("tenant_id\\s+BIGINT\\s+NOT\\s+NULL\\s+COMMENT\\s+'租户ID'",
                        Pattern.CASE_INSENSITIVE)
                .matcher(eventDefinition)
                .find());
        assertTrue(Pattern.compile("module\\s+VARCHAR\\(64\\)\\s+NOT\\s+NULL\\s+COMMENT\\s+'事件模块'",
                        Pattern.CASE_INSENSITIVE)
                .matcher(eventDefinition)
                .find());
        assertTrue(Pattern.compile("event_type\\s+VARCHAR\\(64\\)\\s+NOT\\s+NULL\\s+COMMENT\\s+'事件类型'",
                        Pattern.CASE_INSENSITIVE)
                .matcher(eventDefinition)
                .find());
        assertTrue(Pattern.compile("severity\\s+VARCHAR\\(32\\)\\s+NOT\\s+NULL\\s+DEFAULT\\s+'warning'\\s+COMMENT\\s+'严重级别：info提示，warning关注，critical异常'",
                        Pattern.CASE_INSENSITIVE)
                .matcher(eventDefinition)
                .find());
        assertTrue(Pattern.compile("status\\s+VARCHAR\\(32\\)\\s+NOT\\s+NULL\\s+DEFAULT\\s+'pending'\\s+COMMENT\\s+'状态：pending待处理，processing处理中，resolved已处理，ignored忽略'",
                        Pattern.CASE_INSENSITIVE)
                .matcher(eventDefinition)
                .find());
        assertTrue(Pattern.compile("summary\\s+VARCHAR\\(500\\)\\s+NOT\\s+NULL\\s+COMMENT\\s+'脱敏事件摘要'",
                        Pattern.CASE_INSENSITIVE)
                .matcher(eventDefinition)
                .find());
        assertTrue(Pattern.compile("summary_fingerprint\\s+VARCHAR\\(64\\)\\s+NOT\\s+NULL\\s+COMMENT\\s+'脱敏摘要指纹'",
                        Pattern.CASE_INSENSITIVE)
                .matcher(eventDefinition)
                .find());
        assertTrue(Pattern.compile("first_occurred_at\\s+DATETIME\\s+NOT\\s+NULL\\s+COMMENT\\s+'首次发生时间'",
                        Pattern.CASE_INSENSITIVE)
                .matcher(eventDefinition)
                .find());
        assertTrue(Pattern.compile("last_occurred_at\\s+DATETIME\\s+NOT\\s+NULL\\s+COMMENT\\s+'最近发生时间'",
                        Pattern.CASE_INSENSITIVE)
                .matcher(eventDefinition)
                .find());
        assertTrue(Pattern.compile("occurrence_count\\s+INT\\s+NOT\\s+NULL\\s+DEFAULT\\s+1\\s+COMMENT\\s+'发生次数'",
                        Pattern.CASE_INSENSITIVE)
                .matcher(eventDefinition)
                .find());
        assertTrue(Pattern.compile("handled_by_user_id\\s+BIGINT\\s+NULL\\s+COMMENT\\s+'处理人用户ID'",
                        Pattern.CASE_INSENSITIVE)
                .matcher(eventDefinition)
                .find());
        assertTrue(Pattern.compile("handled_at\\s+DATETIME\\s+NULL\\s+COMMENT\\s+'处理时间'",
                        Pattern.CASE_INSENSITIVE)
                .matcher(eventDefinition)
                .find());
        assertTrue(Pattern.compile("handling_remark\\s+VARCHAR\\(500\\)\\s+NULL\\s+COMMENT\\s+'脱敏处理备注'",
                        Pattern.CASE_INSENSITIVE)
                .matcher(eventDefinition)
                .find());
        assertTrue(Pattern.compile("UNIQUE\\s+KEY\\s+uk_platform_ops_event_fingerprint\\s+\\(tenant_id,\\s*module,\\s*event_type,\\s*summary_fingerprint\\)",
                        Pattern.CASE_INSENSITIVE)
                .matcher(eventDefinition)
                .find());
        assertTrue(Pattern.compile("INDEX\\s+idx_platform_ops_event_tenant_status\\s+\\(tenant_id,\\s*status,\\s*severity,\\s*last_occurred_at\\)",
                        Pattern.CASE_INSENSITIVE)
                .matcher(eventDefinition)
                .find());
    }

    /**
     * 验证平台异常事件补丁只创建异常事件表，不包含清空或删除业务数据的高风险语句。
     */
    @Test
    void shouldKeepPlatformOpsEventSchemaPatchDataSafe() throws IOException {
        String sql = resourceSql("db/platform_ops_event_schema_patch.sql");

        assertTrue(sql.contains("CREATE TABLE IF NOT EXISTS platform_ops_event"));
        assertTrue(sql.contains("UNIQUE KEY uk_platform_ops_event_fingerprint (tenant_id, module, event_type, summary_fingerprint)"));
        assertTrue(sql.contains("INDEX idx_platform_ops_event_tenant_status (tenant_id, status, severity, last_occurred_at)"));
        assertFalse(Pattern.compile("\\b(drop\\s+database|drop\\s+table|truncate|delete\\s+from)\\b",
                        Pattern.CASE_INSENSITIVE)
                .matcher(sql)
                .find());
    }

    /**
     * 验证平台异常事件处理状态补丁补齐处置字段，且不包含清空或删除业务数据的高风险语句。
     */
    @Test
    void shouldKeepPlatformOpsEventStatusSchemaPatchDataSafe() throws IOException {
        String sql = resourceSql("db/platform_ops_event_status_schema_patch.sql");
        String normalizedSql = normalizedSql(sql);

        assertTrue(sql.contains("CALL add_column_if_missing('platform_ops_event', 'handled_by_user_id'"));
        assertTrue(normalizedSql.contains("handled_by_user_id BIGINT NULL COMMENT '处理人用户ID'"));
        assertTrue(normalizedSql.contains("handled_at DATETIME NULL COMMENT '处理时间'"));
        assertTrue(normalizedSql.contains("handling_remark VARCHAR(500) NULL COMMENT '脱敏处理备注'"));
        assertFalse(Pattern.compile("\\b(drop\\s+database|drop\\s+table|truncate|delete\\s+from)\\b",
                        Pattern.CASE_INSENSITIVE)
                .matcher(sql)
                .find());
    }

    /**
     * 验证集中限流表只保存摘要、计数和窗口时间，并提供幂等建表补丁。
     */
    @Test
    void shouldDefineCentralRateLimitCounterSchema() throws IOException {
        String definition = tableDefinition("security_rate_limit_counter", "多副本集中限流计数表");
        String patchSql = resourceSql("db/security_rate_limit_counter_schema_patch.sql");
        String migrationSql = resourceSql("db/migration/V4__central_rate_limit_counter.sql");

        assertTrue(definition.contains("counter_key VARCHAR(64) PRIMARY KEY"));
        assertTrue(definition.contains("counter_value INT NOT NULL DEFAULT 0"));
        assertTrue(definition.contains("expires_at DATETIME NOT NULL"));
        assertFalse(definition.toLowerCase().contains("email"));
        assertFalse(definition.toLowerCase().contains("ip_address"));
        assertTrue(patchSql.contains("CREATE TABLE IF NOT EXISTS security_rate_limit_counter"));
        assertTrue(migrationSql.contains("CREATE TABLE IF NOT EXISTS security_rate_limit_counter"));
    }

    /**
     * 截取租户表定义块，让测试只约束 tenant，避免其他表的状态字段干扰。
     */
    private String tenantDefinition() throws IOException {
        Matcher matcher = Pattern.compile("CREATE TABLE tenant \\((.*?)\\) COMMENT='企业租户表';",
                Pattern.CASE_INSENSITIVE | Pattern.DOTALL).matcher(schemaSql());
        assertTrue(matcher.find());
        return matcher.group(1);
    }

    /**
     * 截取审计日志表定义块，让测试只约束 audit_log，避免被其他业务表的同名字段干扰。
     */
    private String auditLogDefinition() throws IOException {
        Matcher matcher = Pattern.compile("CREATE TABLE audit_log \\((.*?)\\) COMMENT='审计日志表';",
                Pattern.CASE_INSENSITIVE | Pattern.DOTALL).matcher(schemaSql());
        assertTrue(matcher.find());
        return matcher.group(1);
    }

    /**
     * 截取登录日志表定义块，让测试只约束 auth_login_log 的结构化登录审计字段。
     */
    private String loginLogDefinition() throws IOException {
        Matcher matcher = Pattern.compile("CREATE TABLE auth_login_log \\((.*?)\\) COMMENT='登录日志表';",
                Pattern.CASE_INSENSITIVE | Pattern.DOTALL).matcher(schemaSql());
        assertTrue(matcher.find());
        return matcher.group(1);
    }

    /**
     * 按表名和中文注释截取表定义块，便于复用结构断言。
     */
    private String tableDefinition(String tableName, String comment) throws IOException {
        Matcher matcher = Pattern.compile("CREATE TABLE " + tableName + " \\((.*?)\\) COMMENT='" + comment + "';",
                Pattern.CASE_INSENSITIVE | Pattern.DOTALL).matcher(schemaSql());
        assertTrue(matcher.find());
        return matcher.group(1);
    }

    /**
     * 按 UTF-8 读取建表脚本，确保中文字段注释和正则校验不会受本机默认编码影响。
     */
    private String schemaSql() throws IOException {
        return resourceSql("db/schema.sql");
    }

    /**
     * 按 UTF-8 读取初始化脚本，保证中文内置角色和权限名称可被稳定校验。
     */
    private String dataSql() throws IOException {
        return resourceSql("db/data.sql");
    }

    /**
     * 按 UTF-8 读取资源脚本，供建表、初始化和验收 SQL 安全测试复用。
     */
    private String resourceSql(String resourcePath) throws IOException {
        InputStream inputStream = getClass().getClassLoader().getResourceAsStream(resourcePath);
        assertNotNull(inputStream);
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
     * 标准化 SQL 文本，便于测试同时兼容直接 DDL 和受控动态 DDL 中的反引号写法。
     */
    private String normalizedSql(String sql) {
        return sql.replace("`", "")
                .replace("''", "'")
                .replaceAll("\\s+", " ");
    }
}
