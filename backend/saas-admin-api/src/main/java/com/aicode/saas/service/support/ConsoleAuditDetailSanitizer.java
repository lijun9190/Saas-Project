package com.aicode.saas.service.support;

/**
 * 控制台审计详情脱敏组件，统一屏蔽历史审计中可能混入的密码摘要、Token 和密钥信息。
 */
public final class ConsoleAuditDetailSanitizer {
    private static final String SENSITIVE_PLACEHOLDER = "[敏感审计详情已脱敏]";

    private ConsoleAuditDetailSanitizer() {
    }

    /**
     * 脱敏审计详情，普通运营摘要保持原文，命中敏感关键词时返回固定占位文案。
     */
    public static String sanitize(String detail) {
        if (detail == null) {
            return null;
        }
        String loweredDetail = detail.toLowerCase();
        if (loweredDetail.contains("passwordhash")
                || loweredDetail.contains("token")
                || loweredDetail.contains("secret")
                || loweredDetail.contains("api key")
                || detail.contains("密码摘要")
                || detail.contains("密钥")) {
            return SENSITIVE_PLACEHOLDER;
        }
        return detail;
    }
}
