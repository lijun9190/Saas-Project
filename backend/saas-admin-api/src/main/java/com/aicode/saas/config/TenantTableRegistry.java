package com.aicode.saas.config;

import java.util.Arrays;
import java.util.Collections;
import java.util.HashSet;
import java.util.Locale;
import java.util.Set;

/**
 * 租户表注册表，按默认保护原则识别纯租户业务表，并集中维护少量全局或混合语义豁免。
 */
public final class TenantTableRegistry {
    private static final Set<String> GLOBAL_OR_BOOTSTRAP_TABLES = immutableSet(
            "crm_industry_template",
            "crm_tenant_business_config",
            "crm_tenant_dictionary_item",
            "crm_tenant_stage_config",
            "crm_tenant_field_config",
            "tenant_member",
            "auth_password_reset_token",
            "audit_log",
            "auth_login_log",
            "billing_plan",
            "billing_plan_entitlement",
            "platform_pilot_release_version"
    );

    /**
     * 工具类不允许实例化，表分类由静态规则统一提供。
     */
    private TenantTableRegistry() {
    }

    /**
     * 判断表是否必须追加租户条件；新 CRM、集成、租户、计费和平台租户数据表默认受保护。
     */
    public static boolean isTenantScoped(String tableName) {
        String normalized = normalize(tableName);
        if (normalized.isEmpty() || GLOBAL_OR_BOOTSTRAP_TABLES.contains(normalized)) {
            return false;
        }
        return normalized.startsWith("crm_")
                || normalized.startsWith("integration_")
                || normalized.startsWith("platform_tenant_")
                || normalized.startsWith("platform_pilot_tenant_")
                || normalized.startsWith("platform_pilot_release_")
                || normalized.startsWith("platform_pilot_regression_")
                || normalized.startsWith("platform_pilot_feedback")
                || normalized.startsWith("platform_pilot_issue")
                || normalized.startsWith("platform_ops_")
                || normalized.startsWith("billing_subscription")
                || normalized.startsWith("billing_internal_")
                || normalized.startsWith("billing_commercial_")
                || normalized.startsWith("billing_entitlement_")
                || normalized.startsWith("billing_order")
                || normalized.startsWith("billing_payment_")
                || normalized.startsWith("billing_refund_")
                || "tenant_department".equals(normalized)
                || "tenant_notification".equals(normalized)
                || "platform_usage_event".equals(normalized);
    }

    /**
     * 返回不可变豁免表集合，供结构测试和后续安全盘点复用。
     */
    public static Set<String> globalOrBootstrapTables() {
        return GLOBAL_OR_BOOTSTRAP_TABLES;
    }

    /**
     * 归一化 MyBatis 传入的表名，兼容反引号和大小写差异。
     */
    private static String normalize(String tableName) {
        return tableName == null ? "" : tableName.replace("`", "").trim().toLowerCase(Locale.ROOT);
    }

    /**
     * 创建不可变表名集合，避免运行时意外修改隔离边界。
     */
    private static Set<String> immutableSet(String... values) {
        return Collections.unmodifiableSet(new HashSet<>(Arrays.asList(values)));
    }
}
