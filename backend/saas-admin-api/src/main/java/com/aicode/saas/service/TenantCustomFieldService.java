package com.aicode.saas.service;

import com.aicode.saas.module.crm.mapper.CustomFieldDefinitionMapper;
import com.aicode.saas.module.crm.model.CustomFieldDefinition;
import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * 租户自定义字段定义服务，负责客户、线索和商机扩展字段配置。
 */
@Service
public class TenantCustomFieldService {
    private final ObjectProvider<CustomFieldDefinitionMapper> definitionMapperProvider;

    /**
     * 注入自定义字段定义 Mapper，字段配置必须按租户隔离。
     */
    @Autowired
    public TenantCustomFieldService(ObjectProvider<CustomFieldDefinitionMapper> definitionMapperProvider) {
        this.definitionMapperProvider = definitionMapperProvider;
    }

    /**
     * 创建自定义字段定义，字段编码在同租户同对象类型内唯一。
     */
    public Map<String, Object> createFieldDefinition(Long tenantId, Map<String, Object> body) {
        String objectType = normalizeObjectType(body.get("objectType"));
        String fieldCode = requiredString(body.get("fieldCode"), "字段编码不能为空");
        String fieldName = requiredString(body.get("fieldName"), "字段名称不能为空");
        String fieldType = normalizeFieldType(body.get("fieldType"));
        String optionConfig = optionalString(body.get("optionConfig"));
        Long count = requireDefinitionMapper().selectCount(new QueryWrapper<CustomFieldDefinition>()
                .eq("tenant_id", tenantId)
                .eq("object_type", objectType)
                .eq("field_code", fieldCode));
        if (count != null && count > 0) {
            throw new IllegalArgumentException("字段编码已存在");
        }
        CustomFieldDefinition definition = new CustomFieldDefinition(null, tenantId, objectType,
                fieldCode, fieldName, fieldType, optionConfig);
        requireDefinitionMapper().insert(definition);
        return definitionRow(definition);
    }

    /**
     * 查询租户指定对象类型的字段定义列表。
     */
    public List<Map<String, Object>> fieldDefinitions(Long tenantId, String objectType) {
        String normalizedObjectType = normalizeObjectType(objectType);
        List<CustomFieldDefinition> definitions = requireDefinitionMapper().selectList(new QueryWrapper<CustomFieldDefinition>()
                .eq("tenant_id", tenantId)
                .eq("object_type", normalizedObjectType)
                .eq("status", "active"));
        List<Map<String, Object>> rows = new ArrayList<>();
        if (definitions != null) {
            for (CustomFieldDefinition definition : definitions) {
                if (definition != null && tenantId.equals(definition.getTenantId())
                        && normalizedObjectType.equals(definition.getObjectType())) {
                    rows.add(definitionRow(definition));
                }
            }
        }
        return rows;
    }

    private Map<String, Object> definitionRow(CustomFieldDefinition definition) {
        return row("id", definition.getId(), "tenantId", definition.getTenantId(),
                "objectType", definition.getObjectType(), "fieldCode", definition.getFieldCode(),
                "fieldName", definition.getFieldName(), "fieldType", definition.getFieldType(),
                "optionConfig", definition.getOptionConfig(), "status", definition.getStatus());
    }

    private String normalizeObjectType(Object value) {
        String type = requiredString(value, "对象类型不能为空");
        if ("customer".equals(type) || "lead".equals(type) || "opportunity".equals(type)) {
            return type;
        }
        throw new IllegalArgumentException("对象类型只能是 customer、lead 或 opportunity");
    }

    private String normalizeFieldType(Object value) {
        String type = requiredString(value, "字段类型不能为空");
        if ("text".equals(type) || "number".equals(type) || "date".equals(type) || "select".equals(type)) {
            return type;
        }
        throw new IllegalArgumentException("字段类型只能是 text、number、date 或 select");
    }

    private String requiredString(Object value, String message) {
        String text = optionalString(value);
        if (text == null) {
            throw new IllegalArgumentException(message);
        }
        return text;
    }

    private String optionalString(Object value) {
        if (value == null || String.valueOf(value).trim().isEmpty()) {
            return null;
        }
        return String.valueOf(value).trim();
    }

    private CustomFieldDefinitionMapper requireDefinitionMapper() {
        CustomFieldDefinitionMapper mapper = definitionMapperProvider == null ? null : definitionMapperProvider.getIfAvailable();
        if (mapper == null) {
            throw new IllegalStateException("自定义字段定义组件不可用");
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
