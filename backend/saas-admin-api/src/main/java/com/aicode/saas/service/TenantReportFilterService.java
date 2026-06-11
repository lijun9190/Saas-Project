package com.aicode.saas.service;

import org.springframework.stereotype.Service;

import java.time.LocalDate;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * 租户报表统一筛选服务，负责规范化报表时间、成员、部门、来源、阶段和客户类型筛选口径。
 */
@Service
public class TenantReportFilterService {

    /**
     * 规范化报表筛选条件，普通成员负责人范围强制收敛到本人，管理员可按参数查看团队范围。
     */
    public Map<String, Object> normalizeFilters(Long tenantId, Long currentUserId, String roleCode,
                                                Map<String, Object> params) {
        Map<String, Object> input = params == null ? new LinkedHashMap<String, Object>() : params;
        String rangeType = stringValue(input.get("rangeType"));
        if (!"custom".equals(rangeType) && !"quarter".equals(rangeType) && !"month".equals(rangeType)) {
            rangeType = "month";
        }
        LocalDate[] range = dateRange(rangeType, stringValue(input.get("startDate")), stringValue(input.get("endDate")));
        boolean allOwners = isManagerRole(roleCode) && input.get("ownerUserId") == null;
        Long ownerUserId = isManagerRole(roleCode) ? longValue(input.get("ownerUserId")) : currentUserId;
        return row(
                "tenantId", tenantId,
                "rangeType", rangeType,
                "startDate", range[0].toString(),
                "endDate", range[1].toString(),
                "ownerUserId", ownerUserId,
                "allOwners", allOwners,
                "departmentId", longValue(input.get("departmentId")),
                "source", stringValue(input.get("source")),
                "stage", stringValue(input.get("stage")),
                "opportunityStage", firstText(input.get("opportunityStage"), input.get("stage")),
                "customerType", stringValue(input.get("customerType")),
                "customerLevel", firstText(input.get("customerLevel"), input.get("customerType")),
                "healthLevel", stringValue(input.get("healthLevel")),
                "contractStatus", stringValue(input.get("contractStatus")),
                "ticketStatus", stringValue(input.get("ticketStatus")),
                "visitStatus", stringValue(input.get("visitStatus")),
                "followStatus", stringValue(input.get("followStatus"))
        );
    }

    /**
     * 判断当前角色是否具备团队报表范围，owner/admin 默认可看全租户。
     */
    public boolean isManagerRole(String roleCode) {
        return roleCode == null || "owner".equals(roleCode) || "admin".equals(roleCode)
                || "tenant_admin".equals(roleCode);
    }

    private LocalDate[] dateRange(String rangeType, String startDate, String endDate) {
        LocalDate today = LocalDate.now();
        if ("custom".equals(rangeType) && startDate != null && endDate != null) {
            return new LocalDate[] {LocalDate.parse(startDate), LocalDate.parse(endDate)};
        }
        if ("quarter".equals(rangeType)) {
            int firstMonth = ((today.getMonthValue() - 1) / 3) * 3 + 1;
            LocalDate start = LocalDate.of(today.getYear(), firstMonth, 1);
            return new LocalDate[] {start, start.plusMonths(3).minusDays(1)};
        }
        LocalDate start = today.withDayOfMonth(1);
        return new LocalDate[] {start, start.plusMonths(1).minusDays(1)};
    }

    private String stringValue(Object value) {
        if (value == null) {
            return null;
        }
        String text = String.valueOf(value).trim();
        return text.isEmpty() ? null : text;
    }

    private String firstText(Object first, Object fallback) {
        String text = stringValue(first);
        return text == null ? stringValue(fallback) : text;
    }

    private Long longValue(Object value) {
        if (value == null || String.valueOf(value).trim().isEmpty()) {
            return null;
        }
        return Long.valueOf(String.valueOf(value));
    }

    private Map<String, Object> row(Object... values) {
        Map<String, Object> row = new LinkedHashMap<>();
        for (int i = 0; i < values.length; i += 2) {
            row.put(String.valueOf(values[i]), values[i + 1]);
        }
        return row;
    }
}
