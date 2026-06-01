package com.aicode.saas.service;

import com.aicode.saas.module.audit.mapper.AuditLogMapper;
import com.aicode.saas.module.audit.model.AuditLog;
import com.aicode.saas.module.crm.mapper.CustomerMapper;
import com.aicode.saas.module.crm.mapper.CustomerRelationshipMapper;
import com.aicode.saas.module.crm.model.Customer;
import com.aicode.saas.module.crm.model.CustomerRelationship;
import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * 租户客户关系导入服务，负责客户层级和关系 CSV 的预览、错误下载和确认写入。
 */
@Service
public class TenantCustomerRelationshipImportService {
    private final ObjectProvider<CustomerMapper> customerMapperProvider;
    private final ObjectProvider<CustomerRelationshipMapper> relationshipMapperProvider;
    private final ObjectProvider<AuditLogMapper> auditLogMapperProvider;

    /**
     * 注入关系导入依赖，导入前会先读取当前租户客户集合用于引用校验。
     */
    @Autowired
    public TenantCustomerRelationshipImportService(ObjectProvider<CustomerMapper> customerMapperProvider,
                                                   ObjectProvider<CustomerRelationshipMapper> relationshipMapperProvider,
                                                   ObjectProvider<AuditLogMapper> auditLogMapperProvider) {
        this.customerMapperProvider = customerMapperProvider;
        this.relationshipMapperProvider = relationshipMapperProvider;
        this.auditLogMapperProvider = auditLogMapperProvider;
    }

    /**
     * 预览客户关系 CSV，返回可导入行和错误行，避免直接写入破坏客户层级。
     */
    public Map<String, Object> preview(Long tenantId, String content) {
        Map<Long, Customer> customers = customersById(tenantId);
        List<Map<String, Object>> validRows = new ArrayList<>();
        List<Map<String, Object>> errorRows = new ArrayList<>();
        String[] lines = content == null ? new String[0] : content.split("\\r?\\n");
        for (int i = 1; i < lines.length; i++) {
            String line = lines[i];
            if (line == null || line.trim().isEmpty()) {
                continue;
            }
            String[] columns = line.split(",", -1);
            Map<String, Object> row = parseRow(i + 1, columns);
            String error = validateRow(row, customers, validRows);
            if (error == null) {
                validRows.add(row);
            } else {
                row.put("error", error);
                errorRows.add(row);
            }
        }
        return row("validCount", validRows.size(), "errorCount", errorRows.size(),
                "validRows", validRows, "errorRows", errorRows);
    }

    /**
     * 将预览错误转换为 CSV 文本，前端下载时不需要重新暴露原始敏感配置。
     */
    @SuppressWarnings("unchecked")
    public String errorCsv(Map<String, Object> preview) {
        StringBuilder builder = new StringBuilder("行号,错误原因,原始内容\n");
        List<Map<String, Object>> errors = (List<Map<String, Object>>) preview.get("errorRows");
        if (errors == null) {
            return builder.toString();
        }
        for (Map<String, Object> error : errors) {
            builder.append(error.get("lineNumber")).append(',')
                    .append(error.get("error")).append(',')
                    .append(error.get("raw")).append('\n');
        }
        return builder.toString();
    }

    /**
     * 确认导入有效客户关系，层级行只在预览阶段校验，本轮先写入关系图谱并记录审计。
     */
    @SuppressWarnings("unchecked")
    public Map<String, Object> importRelationships(Long tenantId, Long actorUserId, String content) {
        Map<String, Object> preview = preview(tenantId, content);
        List<Map<String, Object>> validRows = (List<Map<String, Object>>) preview.get("validRows");
        int imported = 0;
        for (Map<String, Object> validRow : validRows) {
            if (!"关系".equals(validRow.get("type"))) {
                continue;
            }
            requireRelationshipMapper().insert(new CustomerRelationship(null, tenantId,
                    (Long) validRow.get("fromCustomerId"), (Long) validRow.get("toCustomerId"),
                    String.valueOf(validRow.get("relationType")), stringValue(validRow.get("remark")), actorUserId));
            imported++;
        }
        writeAudit(tenantId, actorUserId, "customer_relationship.imported", "导入客户关系 " + imported + " 条");
        return row("importedCount", imported, "errorCount", preview.get("errorCount"));
    }

    private String validateRow(Map<String, Object> row, Map<Long, Customer> customers, List<Map<String, Object>> validRows) {
        Long fromCustomerId = (Long) row.get("fromCustomerId");
        Long toCustomerId = (Long) row.get("toCustomerId");
        if (!customers.containsKey(fromCustomerId) || !customers.containsKey(toCustomerId)) {
            return "引用客户不存在";
        }
        if (fromCustomerId.equals(toCustomerId)) {
            return "客户关系两端不能相同";
        }
        if ("层级".equals(row.get("type")) && createsCycle(fromCustomerId, toCustomerId, validRows)) {
            return "客户层级存在循环";
        }
        return null;
    }

    private boolean createsCycle(Long parentId, Long childId, List<Map<String, Object>> validRows) {
        for (Map<String, Object> row : validRows) {
            if ("层级".equals(row.get("type")) && childId.equals(row.get("fromCustomerId"))
                    && parentId.equals(row.get("toCustomerId"))) {
                return true;
            }
        }
        return false;
    }

    private Map<String, Object> parseRow(int lineNumber, String[] columns) {
        String type = value(columns, 0);
        Long fromCustomerId = longValue(value(columns, 1));
        Long toCustomerId = longValue(value(columns, 2));
        String relationType = value(columns, 3);
        return row("lineNumber", lineNumber, "type", type, "fromCustomerId", fromCustomerId,
                "toCustomerId", toCustomerId, "relationType", relationType,
                "remark", value(columns, 4), "raw", String.join(",", columns));
    }

    private Map<Long, Customer> customersById(Long tenantId) {
        Map<Long, Customer> rows = new HashMap<>();
        for (Customer customer : requireCustomerMapper().selectList(new QueryWrapper<Customer>().eq("tenant_id", tenantId))) {
            if (customer != null && tenantId.equals(customer.getTenantId())) {
                rows.put(customer.getId(), customer);
            }
        }
        return rows;
    }

    private CustomerMapper requireCustomerMapper() {
        CustomerMapper mapper = customerMapperProvider == null ? null : customerMapperProvider.getIfAvailable();
        if (mapper == null) {
            throw new IllegalStateException("客户组件不可用");
        }
        return mapper;
    }

    private CustomerRelationshipMapper requireRelationshipMapper() {
        CustomerRelationshipMapper mapper = relationshipMapperProvider == null ? null : relationshipMapperProvider.getIfAvailable();
        if (mapper == null) {
            throw new IllegalStateException("客户关系组件不可用");
        }
        return mapper;
    }

    private void writeAudit(Long tenantId, Long actorUserId, String action, String detail) {
        AuditLogMapper mapper = auditLogMapperProvider == null ? null : auditLogMapperProvider.getIfAvailable();
        if (mapper != null) {
            mapper.insert(new AuditLog(null, tenantId, actorUserId, action, detail));
        }
    }

    private Long longValue(String value) {
        return value == null || value.trim().isEmpty() ? null : Long.valueOf(value.trim());
    }

    private String stringValue(Object value) {
        return value == null || String.valueOf(value).trim().isEmpty() ? null : String.valueOf(value).trim();
    }

    private String value(String[] columns, int index) {
        return columns.length <= index ? null : columns[index].trim();
    }

    private Map<String, Object> row(Object... values) {
        Map<String, Object> data = new LinkedHashMap<>();
        for (int i = 0; i < values.length; i += 2) {
            data.put(String.valueOf(values[i]), values[i + 1]);
        }
        return data;
    }
}
