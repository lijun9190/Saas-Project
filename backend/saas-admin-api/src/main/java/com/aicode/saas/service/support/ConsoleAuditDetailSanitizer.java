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
        return maskContactField(detail);
    }

    /**
     * 对文本中的手机号和邮箱做字段级脱敏，供页面展示和审计详情复用。
     */
    public static String maskContactField(String text) {
        if (text == null) {
            return null;
        }
        String masked = text.replaceAll("(\\b\\d{3})\\d{4}(\\d{4}\\b)", "$1****$2");
        return masked.replaceAll("([A-Za-z0-9._%+-]{2})[A-Za-z0-9._%+-]*(@[A-Za-z0-9.-]+\\.[A-Za-z]{2,})", "$1***$2");
    }

    /**
     * 识别明显凭据类关键词，供运营备注在落库前直接拒绝敏感信息。
     */
    public static boolean containsSensitiveCredential(String detail) {
        if (detail == null) {
            return false;
        }
        String loweredDetail = detail.toLowerCase();
        return loweredDetail.contains("password")
                || loweredDetail.contains("passwordhash")
                || loweredDetail.contains("token")
                || loweredDetail.contains("secret")
                || loweredDetail.contains("api key")
                || loweredDetail.contains("apikey")
                || loweredDetail.contains("access key")
                || loweredDetail.contains("private key")
                || loweredDetail.contains("authorization")
                || loweredDetail.contains("bearer ")
                || loweredDetail.contains("payment receipt")
                || loweredDetail.contains("payment proof")
                || loweredDetail.contains("external payment")
                || detail.contains("密码")
                || detail.contains("密钥")
                || detail.contains("私钥")
                || detail.contains("收款凭据")
                || detail.contains("支付凭据")
                || detail.contains("外部支付")
                || detail.contains("凭据")
                || detail.contains("凭证");
    }
}
