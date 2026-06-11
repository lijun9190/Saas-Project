package com.aicode.saas.service;

import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * 租户报表导出权限服务，集中处理导出动作校验、字段白名单和敏感字段脱敏。
 */
@Service
public class TenantReportExportPermissionService {
    private static final String MASKED = "[已脱敏]";
    private static final String AMOUNT_DENIED = "需金额导出权限";
    private static final String CONTACT_DENIED = "需联系方式导出权限";
    private static final Set<String> DEFAULT_FIELDS = new LinkedHashSet<>(Arrays.asList(
            "customerName", "objectType", "objectId", "detailType", "drillReason", "ownerUserId",
            "stage", "contractStatus", "ticketStatus", "visitStatus", "phone", "email", "amountCent",
            "stayDays", "avgStayDays", "responseMinutes", "avgResponseMinutes", "ratePercent",
            "completedCount", "respondedCount", "confirmedCount", "progressedCount",
            "attachmentPath", "internalRemark"));
    private static final Set<String> AMOUNT_FIELDS = new LinkedHashSet<>(Arrays.asList(
            "amountCent", "contractAmountCent", "receivableAmountCent", "paidAmountCent"));
    private static final Set<String> CONTACT_FIELDS = new LinkedHashSet<>(Arrays.asList("phone", "email"));
    private static final Set<String> ALWAYS_MASK_FIELDS = new LinkedHashSet<>(Arrays.asList(
            "attachmentPath", "filePath", "localPath", "internalRemark", "privateRemark"));
    private static final Set<String> BLOCKED_FIELDS = new LinkedHashSet<>(Arrays.asList(
            "storageKey", "password", "token", "apiKey", "secret", "privateKey", "credential", "unsafeSql"));

    private final TenantActionPermissionService actionPermissionService;

    /**
     * 注入动作权限服务，所有导出能力必须复用后端 RBAC 动作权限口径。
     */
    public TenantReportExportPermissionService(TenantActionPermissionService actionPermissionService) {
        this.actionPermissionService = actionPermissionService;
    }

    /**
     * 根据当前用户权限清洗导出行，确保前端传入字段只能命中后端白名单且敏感字段不会原样输出。
     */
    public Map<String, Object> sanitizeRowsForExport(Long tenantId, Long actorUserId, String roleCode,
                                                     List<String> requestedFields,
                                                     List<Map<String, Object>> rawRows) {
        actionPermissionService.requireAction(tenantId, actorUserId, roleCode,
                "report.export.detail", "report", null);
        boolean canExportAmount = canPerformOptionalAction(tenantId, actorUserId, roleCode, "report.export.amount");
        boolean canExportContact = canPerformOptionalAction(tenantId, actorUserId, roleCode, "report.export.contact");
        List<String> headers = allowedHeaders(requestedFields);
        List<String> maskedFields = new ArrayList<>();
        List<Map<String, Object>> rows = new ArrayList<>();
        for (Map<String, Object> rawRow : safeRows(rawRows)) {
            rows.add(sanitizeRow(rawRow, headers, maskedFields, canExportAmount, canExportContact));
        }
        return row("headers", headers, "rows", rows, "maskedFields", unique(maskedFields));
    }

    /**
     * 可选字段权限失败时只脱敏对应字段，不中断已授权的明细导出流程。
     */
    private boolean canPerformOptionalAction(Long tenantId, Long actorUserId, String roleCode, String actionCode) {
        try {
            actionPermissionService.requireAction(tenantId, actorUserId, roleCode, actionCode, "report", null);
            return true;
        } catch (AccessDeniedException ex) {
            return false;
        }
    }

    /**
     * 解析导出字段白名单，阻断 storageKey、密码、Token 和前端构造的任意 SQL 字段。
     */
    private List<String> allowedHeaders(List<String> requestedFields) {
        List<String> candidates = requestedFields == null || requestedFields.isEmpty()
                ? new ArrayList<>(DEFAULT_FIELDS) : requestedFields;
        List<String> headers = new ArrayList<>();
        for (String field : candidates) {
            if (DEFAULT_FIELDS.contains(field) && !BLOCKED_FIELDS.contains(field) && !headers.contains(field)) {
                headers.add(field);
            }
        }
        return headers;
    }

    /**
     * 按字段类型执行脱敏，金额和联系方式根据动作权限输出，系统敏感字段始终脱敏。
     */
    private Map<String, Object> sanitizeRow(Map<String, Object> rawRow, List<String> headers, List<String> maskedFields,
                                            boolean canExportAmount, boolean canExportContact) {
        Map<String, Object> exported = new LinkedHashMap<>();
        for (String header : headers) {
            if (AMOUNT_FIELDS.contains(header) && !canExportAmount) {
                exported.put(header, AMOUNT_DENIED);
                maskedFields.add(header);
            } else if (CONTACT_FIELDS.contains(header) && !canExportContact) {
                exported.put(header, CONTACT_DENIED);
                maskedFields.add(header);
            } else if (ALWAYS_MASK_FIELDS.contains(header)) {
                exported.put(header, MASKED);
                maskedFields.add(header);
            } else {
                exported.put(header, rawRow == null ? null : rawRow.get(header));
            }
        }
        return exported;
    }

    /**
     * 兼容空明细导出场景，避免调用方为无数据报表额外分支处理。
     */
    private List<Map<String, Object>> safeRows(List<Map<String, Object>> rawRows) {
        return rawRows == null ? new ArrayList<>() : rawRows;
    }

    /**
     * 对脱敏字段去重并保持字段出现顺序，便于审计和前端提示。
     */
    private List<String> unique(List<String> values) {
        return new ArrayList<>(new LinkedHashSet<>(values));
    }

    /**
     * 构造接口返回 Map，保持服务输出结构轻量且方便后续导出服务复用。
     */
    private Map<String, Object> row(Object... values) {
        Map<String, Object> data = new LinkedHashMap<>();
        for (int i = 0; i < values.length; i += 2) {
            data.put(String.valueOf(values[i]), values[i + 1]);
        }
        return data;
    }
}
