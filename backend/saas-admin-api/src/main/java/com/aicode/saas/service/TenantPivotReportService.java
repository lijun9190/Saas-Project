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
        String objectType = required(params.get("objectType"), "分析对象不能为空");
        String rowDimension = required(params.get("rowDimension"), "行维度不能为空");
        String columnDimension = required(params.get("columnDimension"), "列维度不能为空");
        validateDimension(objectType, rowDimension);
        validateDimension(objectType, columnDimension);
        List<Map<String, String>> sourceRows = sourceRows(tenantId, objectType);
        Map<String, Map<String, Integer>> matrix = new LinkedHashMap<>();
        Map<String, Integer> rowTotals = new LinkedHashMap<>();
        Map<String, Integer> columnTotals = new LinkedHashMap<>();
        int grandTotal = 0;
        for (Map<String, String> source : sourceRows) {
            String rowKey = blankToUnknown(source.get(rowDimension));
            String columnKey = blankToUnknown(source.get(columnDimension));
            matrix.computeIfAbsent(rowKey, key -> new LinkedHashMap<>());
            matrix.get(rowKey).put(columnKey, matrix.get(rowKey).getOrDefault(columnKey, 0) + 1);
            rowTotals.put(rowKey, rowTotals.getOrDefault(rowKey, 0) + 1);
            columnTotals.put(columnKey, columnTotals.getOrDefault(columnKey, 0) + 1);
            grandTotal++;
        }
        return row("objectType", objectType, "rowDimension", rowDimension, "columnDimension", columnDimension,
                "rows", new ArrayList<>(rowTotals.keySet()), "columns", new ArrayList<>(columnTotals.keySet()),
                "cells", cells(matrix), "rowTotals", rowTotals, "columnTotals", columnTotals, "grandTotal", grandTotal);
    }

    private List<Map<String, String>> sourceRows(Long tenantId, String objectType) {
        if ("customer".equals(objectType)) {
            List<Map<String, String>> rows = new ArrayList<>();
            List<Customer> customers = requireCustomerMapper().selectList(new QueryWrapper<Customer>().eq("tenant_id", tenantId));
            for (Customer customer : customers) {
                if (customer != null && tenantId.equals(customer.getTenantId())) {
                    rows.add(rowString("source", customer.getSource(), "lifecycleStage", customer.getLifecycleStage(),
                            "region", customer.getRegion(), "industry", customer.getIndustry(),
                            "ownerUserId", string(customer.getOwnerUserId())));
                }
            }
            return rows;
        }
        if ("opportunity".equals(objectType)) {
            List<Map<String, String>> rows = new ArrayList<>();
            List<Opportunity> opportunities = requireOpportunityMapper().selectList(new QueryWrapper<Opportunity>().eq("tenant_id", tenantId));
            for (Opportunity opportunity : opportunities) {
                if (opportunity != null && tenantId.equals(opportunity.getTenantId())) {
                    rows.add(rowString("stage", opportunity.getStage(), "status", opportunity.getStatus(),
                            "ownerUserId", string(opportunity.getOwnerUserId()), "pipelineCode", opportunity.getPipelineCode()));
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

    private List<Map<String, Object>> cells(Map<String, Map<String, Integer>> matrix) {
        List<Map<String, Object>> cells = new ArrayList<>();
        for (Map.Entry<String, Map<String, Integer>> rowEntry : matrix.entrySet()) {
            for (Map.Entry<String, Integer> columnEntry : rowEntry.getValue().entrySet()) {
                cells.add(row("row", rowEntry.getKey(), "column", columnEntry.getKey(), "value", columnEntry.getValue()));
            }
        }
        return cells;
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

    private Map<String, String> rowString(String key1, String value1, String key2, String value2,
                                          String key3, String value3, String key4, String value4) {
        Map<String, String> row = new LinkedHashMap<>();
        row.put(key1, value1);
        row.put(key2, value2);
        row.put(key3, value3);
        row.put(key4, value4);
        return row;
    }

    private Map<String, String> rowString(String key1, String value1, String key2, String value2,
                                          String key3, String value3, String key4, String value4,
                                          String key5, String value5) {
        Map<String, String> row = rowString(key1, value1, key2, value2, key3, value3, key4, value4);
        row.put(key5, value5);
        return row;
    }

    private Map<String, Object> row(Object... values) {
        Map<String, Object> data = new LinkedHashMap<>();
        for (int i = 0; i < values.length; i += 2) {
            data.put(String.valueOf(values[i]), values[i + 1]);
        }
        return data;
    }
}
