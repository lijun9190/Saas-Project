package com.aicode.saas.service.support;

import java.util.Arrays;
import java.util.List;

/**
 * 试点反馈和问题校验组件，统一维护分类、优先级、严重级别、状态和敏感内容识别规则。
 */
public final class PilotFeedbackIssueValidator {
    private static final List<String> CATEGORIES = Arrays.asList(
            "bug", "requirement", "configuration", "training", "data", "other"
    );
    private static final List<String> PRIORITIES = Arrays.asList("low", "medium", "high", "urgent");
    private static final List<String> SEVERITIES = Arrays.asList("minor", "major", "critical", "blocker");
    private static final List<String> STATUSES = Arrays.asList(
            "new", "confirmed", "processing", "pending_customer", "resolved", "closed", "deferred"
    );
    private static final List<String> SENSITIVE_MARKERS = Arrays.asList(
            "jdbc:", "mysql://", "postgresql://", "mongodb://", "redis://",
            "exception", "stacktrace", "traceback", " at com.", " at org.", " at java."
    );

    private PilotFeedbackIssueValidator() {
    }

    /**
     * 校验反馈或问题分类，避免任意字符串污染客户反馈统计口径。
     */
    public static String category(Object value) {
        return enumValue(value, CATEGORIES, "反馈或问题分类不合法");
    }

    /**
     * 校验优先级，保证问题处理和反馈看板使用同一优先级口径。
     */
    public static String priority(Object value) {
        return enumValue(value, PRIORITIES, "优先级不合法");
    }

    /**
     * 校验严重级别，保证阻塞问题和普通反馈能被稳定区分。
     */
    public static String severity(Object value) {
        return enumValue(value, SEVERITIES, "严重级别不合法");
    }

    /**
     * 校验流程状态，反馈和问题第一版共用受控处理状态集合。
     */
    public static String status(Object value) {
        return enumValue(value, STATUSES, "处理状态不合法");
    }

    /**
     * 读取必填安全文本，拒绝明显密码、凭据、连接串或内部堆栈。
     */
    public static String requiredSafeText(Object value, String message, int limit) {
        String text = requiredText(value, message, limit);
        if (containsSensitiveContent(text)) {
            throw new IllegalArgumentException("反馈和问题内容不得包含敏感凭据、连接串或内部堆栈");
        }
        return text;
    }

    /**
     * 读取可选安全文本，空值返回 null，非空时执行同样的敏感信息校验。
     */
    public static String optionalSafeText(Object value, int limit) {
        String text = optionalString(value);
        if (text == null) {
            return null;
        }
        if (text.length() > limit) {
            throw new IllegalArgumentException("文本长度不能超过" + limit + "个字符");
        }
        if (containsSensitiveContent(text)) {
            throw new IllegalArgumentException("反馈和问题内容不得包含敏感凭据、连接串或内部堆栈");
        }
        return text;
    }

    /**
     * 将对象读取为 Long，空值返回 null，无法解析时拒绝。
     */
    public static Long optionalLong(Object value, String message) {
        if (value == null) {
            return null;
        }
        if (value instanceof Number) {
            return ((Number) value).longValue();
        }
        String text = optionalString(value);
        if (text == null) {
            return null;
        }
        try {
            return Long.parseLong(text);
        } catch (NumberFormatException ex) {
            throw new IllegalArgumentException(message);
        }
    }

    /**
     * 将对象读取为 Boolean，兼容前端 true/false 字符串。
     */
    public static Boolean optionalBoolean(Object value) {
        if (value instanceof Boolean) {
            return (Boolean) value;
        }
        String text = optionalString(value);
        return text == null ? null : Boolean.parseBoolean(text);
    }

    /**
     * 从请求体中读取第一个存在的字段，兼容前端字段命名调整。
     */
    public static Object firstPresent(java.util.Map<String, Object> body, String... keys) {
        if (body == null || keys == null) {
            return null;
        }
        for (String key : keys) {
            if (body.containsKey(key)) {
                return body.get(key);
            }
        }
        return null;
    }

    /**
     * 读取必填文本并限制最大长度。
     */
    public static String requiredText(Object value, String message, int limit) {
        String text = optionalString(value);
        if (text == null) {
            throw new IllegalArgumentException(message);
        }
        if (text.length() > limit) {
            throw new IllegalArgumentException("文本长度不能超过" + limit + "个字符");
        }
        return text;
    }

    /**
     * 将空白文本规整为空值。
     */
    public static String optionalString(Object value) {
        if (value == null) {
            return null;
        }
        String text = String.valueOf(value).trim();
        return text.isEmpty() ? null : text;
    }

    /**
     * 校验枚举值是否属于指定受控集合。
     */
    private static String enumValue(Object value, List<String> allowedValues, String message) {
        String text = requiredText(value, message, 64);
        if (!allowedValues.contains(text)) {
            throw new IllegalArgumentException(message);
        }
        return text;
    }

    /**
     * 识别明显敏感内容，命中后拒绝落库而不是做部分保存。
     */
    private static boolean containsSensitiveContent(String text) {
        if (ConsoleAuditDetailSanitizer.containsSensitiveCredential(text)) {
            return true;
        }
        String loweredText = text.toLowerCase();
        for (String marker : SENSITIVE_MARKERS) {
            if (loweredText.contains(marker)) {
                return true;
            }
        }
        return false;
    }
}
