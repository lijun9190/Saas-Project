package com.aicode.saas.service;

import java.util.LinkedHashMap;
import java.util.Map;

/**
 * 商业功能权益拒绝异常，向前端提供稳定错误码、功能编码和升级建议。
 */
public class CommercialEntitlementDeniedException extends IllegalStateException {
    private static final String ERROR_CODE = "COMMERCIAL_FEATURE_DISABLED";

    private final String featureCode;
    private final String moduleName;
    private final String upgradeSuggestion;

    /**
     * 根据功能权益定义创建拒绝异常，message 使用稳定中文业务文案。
     */
    public CommercialEntitlementDeniedException(CommercialFeatureEntitlements.FeatureDefinition definition) {
        super(definition.getModuleName() + "未在当前套餐开通，请升级套餐后使用。");
        this.featureCode = definition.getFeatureCode();
        this.moduleName = definition.getModuleName();
        this.upgradeSuggestion = definition.getUpgradeSuggestion();
    }

    /**
     * 转换为 ApiResponse.data，前端可优先使用结构化字段展示升级建议。
     */
    public Map<String, Object> toResponseData() {
        Map<String, Object> data = new LinkedHashMap<>();
        data.put("errorCode", ERROR_CODE);
        data.put("featureCode", featureCode);
        data.put("moduleName", moduleName);
        data.put("upgradeSuggestion", upgradeSuggestion);
        return data;
    }

    public String getErrorCode() { return ERROR_CODE; }
    public String getFeatureCode() { return featureCode; }
    public String getModuleName() { return moduleName; }
    public String getUpgradeSuggestion() { return upgradeSuggestion; }
}
