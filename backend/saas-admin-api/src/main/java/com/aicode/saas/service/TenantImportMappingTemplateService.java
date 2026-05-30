package com.aicode.saas.service;

import com.aicode.saas.module.crm.mapper.ImportMappingTemplateMapper;
import com.aicode.saas.module.crm.model.ImportMappingTemplate;
import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * 租户导入字段映射模板服务，负责模板保存和租户内复用。
 */
@Service
public class TenantImportMappingTemplateService {
    private final ObjectProvider<ImportMappingTemplateMapper> templateMapperProvider;

    /**
     * 注入模板 Mapper，模板读写必须以服务端租户编号为边界。
     */
    @Autowired
    public TenantImportMappingTemplateService(ObjectProvider<ImportMappingTemplateMapper> templateMapperProvider) {
        this.templateMapperProvider = templateMapperProvider;
    }

    /**
     * 查询当前租户指定对象类型的字段映射模板。
     */
    public List<Map<String, Object>> templates(Long tenantId, String objectType) {
        String normalizedType = normalizeObjectType(objectType);
        List<ImportMappingTemplate> templates = requireTemplateMapper().selectList(new QueryWrapper<ImportMappingTemplate>()
                .eq("tenant_id", tenantId)
                .eq("object_type", normalizedType)
                .orderByDesc("created_at"));
        List<Map<String, Object>> rows = new ArrayList<>();
        if (templates == null) {
            return rows;
        }
        for (ImportMappingTemplate template : templates) {
            if (template != null && tenantId.equals(template.getTenantId())
                    && normalizedType.equals(template.getObjectType())) {
                rows.add(templateRow(template));
            }
        }
        return rows;
    }

    /**
     * 保存当前租户字段映射模板，字段映射使用稳定 JSON 字符串入库。
     */
    @SuppressWarnings("unchecked")
    public Map<String, Object> saveTemplate(Long tenantId, Long actorUserId, Map<String, Object> body) {
        String objectType = normalizeObjectType(stringValue(body.get("objectType"), "导入对象类型不能为空"));
        String templateName = stringValue(body.get("templateName"), "模板名称不能为空");
        Object mappingValue = body.get("fieldMapping");
        if (!(mappingValue instanceof Map)) {
            throw new IllegalArgumentException("字段映射不能为空");
        }
        ImportMappingTemplate template = new ImportMappingTemplate(null, tenantId, objectType,
                templateName, mappingJson((Map<String, Object>) mappingValue), actorUserId);
        requireTemplateMapper().insert(template);
        return templateRow(template);
    }

    private Map<String, Object> templateRow(ImportMappingTemplate template) {
        return row("id", template.getId(), "tenantId", template.getTenantId(),
                "objectType", template.getObjectType(), "templateName", template.getTemplateName(),
                "fieldMappingJson", template.getFieldMappingJson(), "createdAt", template.getCreatedAt());
    }

    private String mappingJson(Map<String, Object> mapping) {
        StringBuilder builder = new StringBuilder("{");
        boolean first = true;
        for (Map.Entry<String, Object> entry : mapping.entrySet()) {
            String key = optionalString(entry.getKey());
            String value = optionalString(entry.getValue());
            if (key == null || value == null) {
                continue;
            }
            if (!first) {
                builder.append(',');
            }
            builder.append('"').append(escapeJson(key)).append('"').append(':')
                    .append('"').append(escapeJson(value)).append('"');
            first = false;
        }
        builder.append('}');
        return builder.toString();
    }

    private String normalizeObjectType(String objectType) {
        if ("lead".equals(objectType) || "customer".equals(objectType)
                || "contact".equals(objectType) || "opportunity".equals(objectType)) {
            return objectType;
        }
        throw new IllegalArgumentException("导入对象类型无效");
    }

    private String stringValue(Object value, String message) {
        if (value == null || String.valueOf(value).trim().isEmpty()) {
            throw new IllegalArgumentException(message);
        }
        return String.valueOf(value).trim();
    }

    private String optionalString(Object value) {
        return value == null || String.valueOf(value).trim().isEmpty() ? null : String.valueOf(value).trim();
    }

    private String escapeJson(String value) {
        return value.replace("\\", "\\\\").replace("\"", "\\\"");
    }

    private ImportMappingTemplateMapper requireTemplateMapper() {
        ImportMappingTemplateMapper mapper = templateMapperProvider == null ? null : templateMapperProvider.getIfAvailable();
        if (mapper == null) {
            throw new IllegalStateException("导入模板组件不可用");
        }
        return mapper;
    }

    private Map<String, Object> row(Object... values) {
        Map<String, Object> data = new LinkedHashMap<>();
        for (int i = 0; i < values.length; i += 2) {
            data.put(String.valueOf(values[i]), values[i + 1]);
        }
        return data;
    }
}
