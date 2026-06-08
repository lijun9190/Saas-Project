package com.aicode.saas.service;

import java.util.Arrays;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * 正式商用 CRM 功能权益编码目录，集中维护前后端共享的稳定功能开关键。
 */
public final class CommercialFeatureEntitlements {
    public static final String AUTOMATION_ENABLED = "automation.enabled";
    public static final String FILES_ENABLED = "files.enabled";
    public static final String REPORT_EXPORT = "report.export";
    public static final String DATA_IMPORT = "data.import";
    public static final String CUSTOMER_SUCCESS = "customer.success";
    public static final String APPROVAL_ENABLED = "approval.enabled";
    public static final String CUSTOMER_POOL = "customer.pool";
    public static final String SECURITY_OPS = "security.ops";

    private static final List<FeatureDefinition> CATALOG = Collections.unmodifiableList(Arrays.asList(
            new FeatureDefinition(AUTOMATION_ENABLED, "自动化", "请升级套餐以开通自动化。"),
            new FeatureDefinition(FILES_ENABLED, "文件资料", "请升级套餐以开通文件资料。"),
            new FeatureDefinition(REPORT_EXPORT, "报表导出", "请升级套餐以开通报表导出。"),
            new FeatureDefinition(DATA_IMPORT, "数据导入", "请升级套餐以开通数据导入。"),
            new FeatureDefinition(CUSTOMER_SUCCESS, "客户成功", "请升级套餐以开通客户成功。"),
            new FeatureDefinition(APPROVAL_ENABLED, "审批", "请升级套餐以开通审批。"),
            new FeatureDefinition(CUSTOMER_POOL, "公海", "请升级套餐以开通客户公海。"),
            new FeatureDefinition(SECURITY_OPS, "安全运维", "请升级套餐以开通安全运维。")
    ));

    private CommercialFeatureEntitlements() {
    }

    /**
     * 返回不可变功能权益目录，调用方只能读取编码和展示文案。
     */
    public static List<FeatureDefinition> catalog() {
        return CATALOG;
    }

    /**
     * 将历史功能编码映射为正式商用权益编码，保持老接口调用兼容。
     */
    public static String normalizeFeatureCode(String featureCode) {
        if ("export".equals(featureCode)) {
            return REPORT_EXPORT;
        }
        return featureCode == null ? "" : featureCode.trim();
    }

    /**
     * 按权益编码查找目录定义，未知编码也返回稳定降级文案，避免异常信息为空。
     */
    public static FeatureDefinition definition(String featureCode) {
        String normalized = normalizeFeatureCode(featureCode);
        for (FeatureDefinition definition : CATALOG) {
            if (definition.getFeatureCode().equals(normalized)) {
                return definition;
            }
        }
        return new FeatureDefinition(normalized, "商业功能", "请升级套餐以开通该功能。");
    }

    /**
     * 根据前端按钮编码返回对应商业功能权益，未受套餐控制的按钮返回空字符串。
     */
    public static String featureForButton(String buttonCode) {
        if ("crm.customer.export".equals(buttonCode) || "crm.contact.export".equals(buttonCode)
                || "crm.metrics.amount.view".equals(buttonCode)) {
            return REPORT_EXPORT;
        }
        if ("crm.import.upload".equals(buttonCode) || "crm.contact.import".equals(buttonCode)
                || "crm.data.import".equals(buttonCode)) {
            return DATA_IMPORT;
        }
        if ("crm.attachment.delete".equals(buttonCode)) {
            return FILES_ENABLED;
        }
        if ("crm.approval.approve".equals(buttonCode)) {
            return APPROVAL_ENABLED;
        }
        return "";
    }

    /**
     * 正式商用功能权益目录项，封装编码、模块名称和默认升级建议。
     */
    public static class FeatureDefinition {
        private final String featureCode;
        private final String moduleName;
        private final String upgradeSuggestion;

        /**
         * 创建功能权益定义，目录项只作为只读契约不直接落库。
         */
        public FeatureDefinition(String featureCode, String moduleName, String upgradeSuggestion) {
            this.featureCode = featureCode;
            this.moduleName = moduleName;
            this.upgradeSuggestion = upgradeSuggestion;
        }

        /**
         * 转换为接口响应 Map，保持字段顺序稳定便于前端和测试读取。
         */
        public Map<String, Object> toRow() {
            Map<String, Object> row = new LinkedHashMap<>();
            row.put("featureCode", featureCode);
            row.put("moduleName", moduleName);
            row.put("upgradeSuggestion", upgradeSuggestion);
            return row;
        }

        public String getFeatureCode() { return featureCode; }
        public String getModuleName() { return moduleName; }
        public String getUpgradeSuggestion() { return upgradeSuggestion; }
    }
}
