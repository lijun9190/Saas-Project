package com.aicode.saas.service;

import java.util.LinkedHashMap;
import java.util.Map;

/**
 * 商业用量超限异常，向前端提供模块、当前用量、限制值和升级建议。
 */
public class CommercialLimitExceededException extends IllegalStateException {
    private static final String ERROR_CODE = "COMMERCIAL_LIMIT_EXCEEDED";

    private final String actionCode;
    private final String entitlementCode;
    private final String moduleName;
    private final long currentUsage;
    private final long limitValue;
    private final long requestedDelta;
    private final String upgradeSuggestion;

    /**
     * 创建超限异常，message 使用稳定中文文案，结构化字段供前端展示处理建议。
     */
    public CommercialLimitExceededException(String actionCode, String entitlementCode, String moduleName,
                                            long currentUsage, long limitValue, long requestedDelta,
                                            String upgradeSuggestion) {
        super(moduleName + "已达套餐限制（当前 " + currentUsage + "，限制 " + limitValue
                + "），请升级套餐或联系平台临时扩容。");
        this.actionCode = actionCode;
        this.entitlementCode = entitlementCode;
        this.moduleName = moduleName;
        this.currentUsage = currentUsage;
        this.limitValue = limitValue;
        this.requestedDelta = requestedDelta;
        this.upgradeSuggestion = upgradeSuggestion;
    }

    /**
     * 转换为 ApiResponse.data，便于前端展示模块、用量和升级建议。
     */
    public Map<String, Object> toResponseData() {
        Map<String, Object> data = new LinkedHashMap<>();
        data.put("errorCode", ERROR_CODE);
        data.put("actionCode", actionCode);
        data.put("entitlementCode", entitlementCode);
        data.put("moduleName", moduleName);
        data.put("currentUsage", currentUsage);
        data.put("limitValue", limitValue);
        data.put("requestedDelta", requestedDelta);
        data.put("upgradeSuggestion", upgradeSuggestion);
        return data;
    }

    public String getErrorCode() { return ERROR_CODE; }
    public String getActionCode() { return actionCode; }
    public String getEntitlementCode() { return entitlementCode; }
    public String getModuleName() { return moduleName; }
    public long getCurrentUsage() { return currentUsage; }
    public long getLimitValue() { return limitValue; }
    public long getRequestedDelta() { return requestedDelta; }
    public String getUpgradeSuggestion() { return upgradeSuggestion; }
}
