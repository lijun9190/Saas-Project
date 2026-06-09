package com.aicode.saas.service;

import java.util.LinkedHashSet;
import java.util.Locale;
import java.util.Set;

/**
 * 租户导入任务状态机，集中约束预检、正式导入、重试和回滚预览的允许流转。
 */
public enum TenantImportStatus {
    PENDING_PREVIEW("pending_preview", "待预检"),
    PREVIEW_FAILED("preview_failed", "预检失败"),
    PREVIEW_PASSED("preview_passed", "预检通过"),
    IMPORTING("importing", "导入中"),
    IMPORT_SUCCESS("import_success", "导入成功"),
    PARTIAL_SUCCESS("partial_success", "部分成功"),
    IMPORT_FAILED("import_failed", "导入失败"),
    RETRY_CREATED("retry_created", "已创建重试"),
    ROLLBACK_PREVIEW("rollback_preview", "回滚预览"),
    NON_ROLLBACKABLE("non_rollbackable", "不可回滚"),
    ROLLED_BACK("rolled_back", "已回滚");

    private final String code;
    private final String label;

    /**
     * 创建导入状态定义，code 写入数据库，label 供前端或报表展示。
     */
    TenantImportStatus(String code, String label) {
        this.code = code;
        this.label = label;
    }

    /**
     * 返回数据库和接口使用的稳定状态编码。
     */
    public String code() {
        return code;
    }

    /**
     * 返回状态中文名称，便于状态列表和审计摘要展示。
     */
    public String label() {
        return label;
    }

    /**
     * 从外部字符串解析状态，空值或未知值都返回明确业务错误。
     */
    public static TenantImportStatus fromCode(String code) {
        String normalized = normalizeCode(code);
        for (TenantImportStatus status : values()) {
            if (status.code.equals(normalized)) {
                return status;
            }
        }
        throw new IllegalArgumentException("导入状态不受支持");
    }

    /**
     * 在指定允许集合内规范化状态编码，用于区分预检、导入和回滚动作入口。
     */
    public static String normalize(String code, Set<String> allowedCodes, String message) {
        String normalized = normalizeCode(code);
        if (allowedCodes == null || !allowedCodes.contains(normalized)) {
            throw new IllegalArgumentException(message);
        }
        return normalized;
    }

    /**
     * 构造状态编码集合，保持旧服务常量集合的稳定顺序。
     */
    public static Set<String> codes(TenantImportStatus... statuses) {
        Set<String> values = new LinkedHashSet<>();
        if (statuses != null) {
            for (TenantImportStatus status : statuses) {
                if (status != null) {
                    values.add(status.code());
                }
            }
        }
        return values;
    }

    /**
     * 校验任务状态流转是否合法，失败时返回统一中文错误。
     */
    public static void requireTransition(String fromCode, String toCode) {
        TenantImportStatus from = fromCode == null ? PENDING_PREVIEW : fromCode(fromCode);
        TenantImportStatus to = fromCode(toCode);
        if (!canTransition(from, to)) {
            throw new IllegalStateException("当前导入任务状态不能流转为 " + to.code());
        }
    }

    /**
     * 判断当前状态是否允许创建重试任务。
     */
    public static boolean isRetryable(String code) {
        TenantImportStatus status = fromCode(code);
        return status == PREVIEW_FAILED || status == IMPORT_FAILED || status == PARTIAL_SUCCESS;
    }

    /**
     * 判断当前状态是否已有可用于回滚预览的正式导入结果。
     */
    public static boolean isRollbackSource(String code) {
        TenantImportStatus status = fromCode(code);
        return status == IMPORT_SUCCESS || status == PARTIAL_SUCCESS
                || status == ROLLBACK_PREVIEW || status == NON_ROLLBACKABLE;
    }

    /**
     * 根据回滚预览结果生成任务状态，存在阻止记录时整体标记为不可回滚。
     */
    public static String rollbackPreviewStatus(int blockedCount) {
        return blockedCount > 0 ? NON_ROLLBACKABLE.code() : ROLLBACK_PREVIEW.code();
    }

    /**
     * 判断具体状态流转是否允许，兼容历史导入可从预检通过直接落成功/失败摘要。
     */
    private static boolean canTransition(TenantImportStatus from, TenantImportStatus to) {
        if (from == to) {
            return true;
        }
        switch (from) {
            case PENDING_PREVIEW:
                return to == PREVIEW_FAILED || to == PREVIEW_PASSED;
            case PREVIEW_FAILED:
                return to == PREVIEW_FAILED || to == PREVIEW_PASSED || to == RETRY_CREATED;
            case PREVIEW_PASSED:
                return to == IMPORTING || to == IMPORT_SUCCESS || to == PARTIAL_SUCCESS || to == IMPORT_FAILED;
            case IMPORTING:
                return to == IMPORT_SUCCESS || to == PARTIAL_SUCCESS || to == IMPORT_FAILED;
            case IMPORT_SUCCESS:
                return to == ROLLBACK_PREVIEW || to == NON_ROLLBACKABLE || to == ROLLED_BACK;
            case PARTIAL_SUCCESS:
                return to == RETRY_CREATED || to == ROLLBACK_PREVIEW || to == NON_ROLLBACKABLE || to == ROLLED_BACK;
            case IMPORT_FAILED:
                return to == RETRY_CREATED;
            case ROLLBACK_PREVIEW:
                return to == ROLLED_BACK || to == NON_ROLLBACKABLE || to == ROLLBACK_PREVIEW;
            case NON_ROLLBACKABLE:
                return to == ROLLBACK_PREVIEW || to == NON_ROLLBACKABLE;
            default:
                return false;
        }
    }

    /**
     * 规范化状态字符串，统一小写并去除空白。
     */
    private static String normalizeCode(String code) {
        if (code == null || code.trim().isEmpty()) {
            throw new IllegalArgumentException("导入状态不能为空");
        }
        return code.trim().toLowerCase(Locale.ROOT);
    }
}
