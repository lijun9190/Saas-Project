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
        assertTrue(Pattern.compile("INDEX\\s+idx_callback_key\\s+\\(callback_key\\)", Pattern.CASE_INSENSITIVE)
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
        assertTrue(Pattern.compile("to_owner_user_id\\s+BIGINT\\s+NOT\\s+NULL\\s+COMMENT\\s+'新负责人用户ID'", Pattern.CASE_INSENSITIVE)
                .matcher(historyDefinition)
                .find());
        assertTrue(Pattern.compile("actor_user_id\\s+BIGINT\\s+NOT\\s+NULL\\s+COMMENT\\s+'操作人用户ID'", Pattern.CASE_INSENSITIVE)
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
        assertTrue(Pattern.compile("INDEX\\s+idx_tenant_customer_created\\s+\\(tenant_id,\\s*customer_id,\\s*created_at\\)", Pattern.CASE_INSENSITIVE)
                .matcher(noteDefinition)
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
        assertTrue(Pattern.compile("INDEX\\s+idx_tenant_phone\\s+\\(tenant_id,\\s*phone\\)", Pattern.CASE_INSENSITIVE)
                .matcher(leadDefinition)
                .find());
        assertTrue(Pattern.compile("INDEX\\s+idx_tenant_email\\s+\\(tenant_id,\\s*email\\)", Pattern.CASE_INSENSITIVE)
                .matcher(leadDefinition)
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
        assertTrue(Pattern.compile("status\\s+VARCHAR\\(32\\)\\s+NOT\\s+NULL\\s+COMMENT\\s+'执行状态：success成功，failed失败'",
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
        assertTrue(Pattern.compile("to_owner_user_id\\s+BIGINT\\s+NOT\\s+NULL\\s+COMMENT\\s+'新负责人用户ID'", Pattern.CASE_INSENSITIVE)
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

        assertTrue(dataSql.contains("('owner', '企业所有者', 'tenant', 1, 'active')"));
        assertTrue(dataSql.contains("('platform_admin', '平台管理员', 'platform', 1, 'active')"));
        assertTrue(dataSql.contains("('crm.lead.manage', '线索管理', 'crm', 'active')"));
        assertTrue(dataSql.contains("('crm.assignment.manage', '线索分配管理', 'crm', 'active')"));
        assertTrue(dataSql.contains("('billing.manage', '订阅账单管理', 'billing', 'active')"));
        assertTrue(dataSql.contains("('platform.audit.view', '平台审计查看', 'platform', 'active')"));
        assertTrue(dataSql.contains("('tenant', 'owner', 'billing.manage')"));
        assertTrue(dataSql.contains("('tenant', 'admin', 'crm.assignment.manage')"));
        assertTrue(dataSql.contains("('tenant', 'member', 'crm.follow.manage')"));
        assertTrue(dataSql.contains("('tenant', 'member', 'dashboard.view')"));
        assertTrue(dataSql.contains("('platform', 'platform_operator', 'platform.order.manage')"));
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
}
