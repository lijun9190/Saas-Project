package com.aicode.saas.service;

import com.aicode.saas.module.crm.mapper.CustomerMapper;
import com.aicode.saas.module.crm.mapper.OpportunityMapper;
import com.aicode.saas.module.crm.model.Customer;
import com.aicode.saas.module.crm.model.Opportunity;
import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * 租户交叉分析报表服务，负责在服务端白名单维度内生成矩阵和合计。
 */
@Service
public class TenantPivotReportService {
    private final ObjectProvider<CustomerMapper> customerMapperProvider;
    private final ObjectProvider<OpportunityMapper> opportunityMapperProvider;

    /**
     * 注入交叉分析依赖，统计对象必须通过服务端对象和字段白名单。
     */
    @Autowired
    public TenantPivotReportService(ObjectProvider<CustomerMapper> customerMapperProvider,
                                    ObjectProvider<OpportunityMapper> opportunityMapperProvider) {
        this.customerMapperProvider = customerMapperProvider;
        this.opportunityMapperProvider = opportunityMapperProvider;
    }

    /**
     * 生成交叉分析矩阵，返回行维度、列维度、单元格和行列合计。
     */
    public Map<String, Object> pivot(Long tenantId, Map<String, Object> params) {
        return pivot(tenantId, null, "tenant_admin", params);
    }

    /**
     * 生成交叉分析矩阵，按登录用户角色收敛数据范围，并支持受控指标、排序和明细上下文。
     */
    public Map<String, Object> pivot(Long tenantId, Long currentUserId, String roleCode, Map<String, Object> params) {
        Map<String, Object> input = params == null ? new LinkedHashMap<String, Object>() : params;
        String objectType = required(input.get("objectType"), "分析对象不能为空");
        String rowDimension = required(input.get("rowDimension"), "行维度不能为空");
        String columnDimension = required(input.get("columnDimension"), "列维度不能为空");
        String metricType = metricType(objectType, input.get("metricType"));
        String sortBy = sortBy(input.get("sortBy"));
        String sortDirection = sortDirection(input.get("sortDirection"));
        validateDimension(objectType, rowDimension);
        validateDimension(objectType, columnDimension);
        List<Map<String, Object>> sourceRows = filteredSourceRows(tenantId, currentUserId, roleCode, objectType, input);
        Map<String, Map<String, PivotAggregate>> matrix = new LinkedHashMap<>();
        Map<String, PivotAggregate> rowAggregates = new LinkedHashMap<>();
        Map<String, PivotAggregate> columnAggregates = new LinkedHashMap<>();
        PivotAggregate grand = new PivotAggregate();
        for (Map<String, Object> source : sourceRows) {
            String rowKey = blankToUnknown(string(source.get(rowDimension)));
            String columnKey = blankToUnknown(string(source.get(columnDimension)));
            matrix.computeIfAbsent(rowKey, key -> new LinkedHashMap<>());
            matrix.get(rowKey).computeIfAbsent(columnKey, key -> new PivotAggregate()).add(amountCent(source));
            rowAggregates.computeIfAbsent(rowKey, key -> new PivotAggregate()).add(amountCent(source));
            columnAggregates.computeIfAbsent(columnKey, key -> new PivotAggregate()).add(amountCent(source));
            grand.add(amountCent(source));
        }
        Map<String, Object> rowTotals = totals(rowAggregates, metricType);
        Map<String, Object> columnTotals = totals(columnAggregates, metricType);
        List<String> rows = sortedKeys(rowTotals, sortBy, sortDirection, true);
        List<String> columns = sortedKeys(columnTotals, sortBy, sortDirection, false);
        return row("objectType", objectType, "rowDimension", rowDimension, "columnDimension", columnDimension,
                "metricType", metricType, "metricLabel", metricLabel(metricType),
                "rows", rows, "columns", columns,
                "cells", cells(matrix, rows, columns, metricType, objectType, rowDimension, columnDimension),
                "rowTotals", rowTotals, "columnTotals", columnTotals,
                "grandTotal", metricValue(grand, metricType), "grandAmountCent", grand.amountSum);
    }

    /**
     * 读取并过滤交叉分析源数据，普通成员负责人范围强制收敛到本人。
     */
    private List<Map<String, Object>> filteredSourceRows(Long tenantId, Long currentUserId, String roleCode,
                                                         String objectType, Map<String, Object> params) {
        List<Map<String, Object>> rows = sourceRows(tenantId, objectType);
        List<Map<String, Object>> filtered = new ArrayList<>();
        for (Map<String, Object> row : rows) {
            if (matchesOwner(row, currentUserId, roleCode, params) && matchesFilters(row, objectType, params)) {
                filtered.add(row);
            }
        }
        return filtered;
    }

    /**
     * 按白名单对象读取源数据，返回内存聚合所需的受控字段。
     */
    private List<Map<String, Object>> sourceRows(Long tenantId, String objectType) {
        if ("customer".equals(objectType)) {
            List<Map<String, Object>> rows = new ArrayList<>();
            List<Customer> customers = requireCustomerMapper().selectList(new QueryWrapper<Customer>().eq("tenant_id", tenantId));
            for (Customer customer : customers) {
                if (customer != null && tenantId.equals(customer.getTenantId())) {
                    rows.add(rowObject("id", customer.getId(), "source", customer.getSource(), "lifecycleStage", customer.getLifecycleStage(),
                            "region", customer.getRegion(), "industry", customer.getIndustry(),
                            "ownerUserId", customer.getOwnerUserId(), "customerType", customer.getCustomerType(),
                            "healthLevel", customer.getHealthStatus(), "amountCent", 0L));
                }
            }
            return rows;
        }
        if ("opportunity".equals(objectType)) {
            List<Map<String, Object>> rows = new ArrayList<>();
            List<Opportunity> opportunities = requireOpportunityMapper().selectList(new QueryWrapper<Opportunity>().eq("tenant_id", tenantId));
            for (Opportunity opportunity : opportunities) {
                if (opportunity != null && tenantId.equals(opportunity.getTenantId())) {
                    rows.add(rowObject("id", opportunity.getId(), "stage", opportunity.getStage(), "status", opportunity.getStatus(),
                            "ownerUserId", opportunity.getOwnerUserId(), "pipelineCode", opportunity.getPipelineCode(),
                            "amountCent", longValue(opportunity.getAmountCent())));
                }
            }
            return rows;
        }
        throw new IllegalArgumentException("分析对象不支持");
    }

    private void validateDimension(String objectType, String dimension) {
        List<String> allowed = "customer".equals(objectType)
                ? Arrays.asList("source", "lifecycleStage", "region", "industry", "ownerUserId")
                : Arrays.asList("stage", "status", "ownerUserId", "pipelineCode");
        if (!allowed.contains(dimension)) {
            throw new IllegalArgumentException("分析维度不在白名单内");
        }
    }

    /**
     * 校验交叉分析指标类型，金额类指标只允许用于具备金额字段的商机对象。
     */
    private String metricType(String objectType, Object value) {
        String metricType = string(value);
        if (metricType == null || metricType.trim().isEmpty()) {
            return "count";
        }
        if ("count".equals(metricType)) {
            return metricType;
        }
        if ("opportunity".equals(objectType) && ("sumAmount".equals(metricType) || "avgAmount".equals(metricType))) {
            return metricType;
        }
        throw new IllegalArgumentException("分析指标不在白名单内");
    }

    /**
     * 校验排序字段，只允许按行合计、列合计或维度名称排序。
     */
    private String sortBy(Object value) {
        String sortBy = string(value);
        if (sortBy == null || sortBy.trim().isEmpty()) {
            return "dimension";
        }
        if ("dimension".equals(sortBy) || "rowTotal".equals(sortBy) || "columnTotal".equals(sortBy)) {
            return sortBy;
        }
        throw new IllegalArgumentException("分析排序字段不在白名单内");
    }

    /**
     * 校验排序方向，只接受 asc 或 desc。
     */
    private String sortDirection(Object value) {
        String direction = string(value);
        if ("desc".equals(direction)) {
            return "desc";
        }
        if (direction == null || direction.trim().isEmpty() || "asc".equals(direction)) {
            return "asc";
        }
        throw new IllegalArgumentException("分析排序方向不在白名单内");
    }

    /**
     * 按角色收敛负责人范围，普通成员忽略前端传入的负责人参数。
     */
    private boolean matchesOwner(Map<String, Object> row, Long currentUserId, String roleCode, Map<String, Object> params) {
        Long rowOwner = longValue(row.get("ownerUserId"));
        if (isManagerRole(roleCode)) {
            Long requestedOwner = longValue(params.get("ownerUserId"));
            return requestedOwner == null || requestedOwner.equals(rowOwner);
        }
        return currentUserId == null || currentUserId.equals(rowOwner);
    }

    /**
     * 按受控字段应用交叉分析筛选，避免前端任意字段影响聚合。
     */
    private boolean matchesFilters(Map<String, Object> row, String objectType, Map<String, Object> params) {
        if ("customer".equals(objectType)) {
            return matchesText(row, "source", params.get("source"))
                    && matchesText(row, "customerType", params.get("customerType"))
                    && matchesText(row, "healthLevel", params.get("healthLevel"));
        }
        return matchesText(row, "stage", firstValue(params.get("opportunityStage"), params.get("stage")))
                && matchesText(row, "status", params.get("status"))
                && matchesText(row, "pipelineCode", params.get("pipelineCode"));
    }

    private boolean matchesText(Map<String, Object> row, String field, Object expected) {
        String expectedText = string(expected);
        if (expectedText == null || expectedText.trim().isEmpty()) {
            return true;
        }
        return expectedText.equals(string(row.get(field)));
    }

    /**
     * 构造交叉分析单元格，单元格携带钻取上下文但不返回明细记录原文。
     */
    private List<Map<String, Object>> cells(Map<String, Map<String, PivotAggregate>> matrix, List<String> rows,
                                            List<String> columns, String metricType, String objectType,
                                            String rowDimension, String columnDimension) {
        List<Map<String, Object>> cells = new ArrayList<>();
        for (String rowKey : rows) {
            Map<String, PivotAggregate> row = matrix.getOrDefault(rowKey, Collections.<String, PivotAggregate>emptyMap());
            for (String columnKey : columns) {
                PivotAggregate aggregate = row.get(columnKey);
                if (aggregate != null) {
                    cells.add(row("row", rowKey, "column", columnKey, "value", metricValue(aggregate, metricType),
                            "recordCount", aggregate.count,
                            "detailContext", detailContext(objectType, rowDimension, rowKey, columnDimension, columnKey, metricType)));
                }
            }
        }
        return cells;
    }

    /**
     * 生成钻取上下文，前端跳转明细时仍由目标接口重新执行权限校验。
     */
    private Map<String, Object> detailContext(String objectType, String rowDimension, String rowValue,
                                              String columnDimension, String columnValue, String metricType) {
        return row("objectType", objectType, "rowDimension", rowDimension, "rowValue", rowValue,
                "columnDimension", columnDimension, "columnValue", columnValue,
                rowDimension, rowValue, columnDimension, columnValue, "metricType", metricType);
    }

    private Map<String, Object> totals(Map<String, PivotAggregate> aggregates, String metricType) {
        Map<String, Object> totals = new LinkedHashMap<>();
        for (Map.Entry<String, PivotAggregate> entry : aggregates.entrySet()) {
            totals.put(entry.getKey(), metricValue(entry.getValue(), metricType));
        }
        return totals;
    }

    private List<String> sortedKeys(Map<String, Object> totals, String sortBy, String sortDirection, boolean rowSort) {
        List<String> keys = new ArrayList<>(totals.keySet());
        boolean totalSort = (rowSort && "rowTotal".equals(sortBy)) || (!rowSort && "columnTotal".equals(sortBy));
        if (totalSort) {
            Collections.sort(keys, (left, right) -> compareTotals(totals.get(left), totals.get(right), sortDirection));
            return keys;
        }
        Collections.sort(keys);
        if ("desc".equals(sortDirection)) {
            Collections.reverse(keys);
        }
        return keys;
    }

    private int compareTotals(Object left, Object right, String sortDirection) {
        long leftValue = longValue(left) == null ? 0L : longValue(left);
        long rightValue = longValue(right) == null ? 0L : longValue(right);
        int result = Long.compare(leftValue, rightValue);
        return "desc".equals(sortDirection) ? -result : result;
    }

    private Object metricValue(PivotAggregate aggregate, String metricType) {
        if ("sumAmount".equals(metricType)) {
            return aggregate.amountSum;
        }
        if ("avgAmount".equals(metricType)) {
            return aggregate.count == 0 ? 0L : aggregate.amountSum / aggregate.count;
        }
        return aggregate.count;
    }

    private String metricLabel(String metricType) {
        if ("sumAmount".equals(metricType)) {
            return "金额汇总";
        }
        if ("avgAmount".equals(metricType)) {
            return "平均金额";
        }
        return "数量";
    }

    private CustomerMapper requireCustomerMapper() {
        CustomerMapper mapper = customerMapperProvider == null ? null : customerMapperProvider.getIfAvailable();
        if (mapper == null) {
            throw new IllegalStateException("客户数据源不可用");
        }
        return mapper;
    }

    private OpportunityMapper requireOpportunityMapper() {
        OpportunityMapper mapper = opportunityMapperProvider == null ? null : opportunityMapperProvider.getIfAvailable();
        if (mapper == null) {
            throw new IllegalStateException("商机数据源不可用");
        }
        return mapper;
    }

    private String required(Object value, String message) {
        if (value == null || String.valueOf(value).trim().isEmpty()) {
            throw new IllegalArgumentException(message);
        }
        return String.valueOf(value).trim();
    }

    private String blankToUnknown(String value) {
        return value == null || value.trim().isEmpty() ? "未填写" : value;
    }

    private String string(Object value) {
        return value == null ? null : String.valueOf(value);
    }

    private Long longValue(Object value) {
        if (value == null || String.valueOf(value).trim().isEmpty()) {
            return null;
        }
        return Long.valueOf(String.valueOf(value));
    }

    private Long amountCent(Map<String, Object> row) {
        Long amount = longValue(row.get("amountCent"));
        return amount == null ? 0L : amount;
    }

    private Object firstValue(Object first, Object fallback) {
        return first == null || String.valueOf(first).trim().isEmpty() ? fallback : first;
    }

    private boolean isManagerRole(String roleCode) {
        return roleCode == null || "owner".equals(roleCode) || "admin".equals(roleCode)
                || "tenant_admin".equals(roleCode) || "tenant_manager".equals(roleCode);
    }

    private Map<String, Object> row(Object... values) {
        Map<String, Object> data = new LinkedHashMap<>();
        for (int i = 0; i < values.length; i += 2) {
            data.put(String.valueOf(values[i]), values[i + 1]);
        }
        return data;
    }

    private Map<String, Object> rowObject(Object... values) {
        return row(values);
    }

    /**
     * 交叉分析聚合值，记录数量和金额和，避免在单元格中携带明细原文。
     */
    private static class PivotAggregate {
        private int count;
        private long amountSum;

        private void add(Long amountCent) {
            this.count++;
            this.amountSum += amountCent == null ? 0L : amountCent;
        }
    }
}
