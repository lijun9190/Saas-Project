package com.aicode.saas.service;

import com.aicode.saas.module.crm.mapper.CustomFieldDefinitionMapper;
import com.aicode.saas.module.crm.mapper.CustomFieldValueMapper;
import com.aicode.saas.module.crm.model.CustomFieldDefinition;
import com.aicode.saas.module.crm.model.CustomFieldValue;
import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;

import java.time.LocalDate;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * 租户自定义字段值服务，负责扩展字段值的类型校验和对象范围绑定。
 */
@Service
public class TenantCustomFieldValueService {
    private final ObjectProvider<CustomFieldDefinitionMapper> definitionMapperProvider;
    private final ObjectProvider<CustomFieldValueMapper> valueMapperProvider;

    /**
     * 注入字段定义和值 Mapper，字段值必须基于当前租户定义校验后才能保存。
     */
    @Autowired
    public TenantCustomFieldValueService(ObjectProvider<CustomFieldDefinitionMapper> definitionMapperProvider,
                                         ObjectProvider<CustomFieldValueMapper> valueMapperProvider) {
        this.definitionMapperProvider = definitionMapperProvider;
        this.valueMapperProvider = valueMapperProvider;
    }

    /**
     * 保存业务对象自定义字段值，未知字段会被拒绝，避免前端随意写入扩展数据。
     */
    public Map<String, Object> saveFieldValues(Long tenantId, String objectType, Long objectId,
                                               Map<String, Object> values) {
        if (values == null || values.isEmpty()) {
            return row("savedCount", 0);
        }
        Map<String, CustomFieldDefinition> definitions = definitionsByCode(tenantId, objectType);
        int savedCount = 0;
        for (Map.Entry<String, Object> entry : values.entrySet()) {
            CustomFieldDefinition definition = definitions.get(entry.getKey());
            if (definition == null) {
                throw new IllegalArgumentException("自定义字段不存在：" + entry.getKey());
            }
            String normalizedValue = normalizeValue(definition, entry.getValue());
            requireValueMapper().insert(new CustomFieldValue(null, tenantId, objectType, objectId,
                    definition.getId(), definition.getFieldCode(), normalizedValue));
            savedCount++;
        }
        return row("savedCount", savedCount);
    }

    /**
     * 加载当前租户对象类型下的字段定义，并按字段编码索引。
     */
    private Map<String, CustomFieldDefinition> definitionsByCode(Long tenantId, String objectType) {
        List<CustomFieldDefinition> rows = requireDefinitionMapper().selectList(new QueryWrapper<CustomFieldDefinition>()
                .eq("tenant_id", tenantId)
                .eq("object_type", objectType)
                .eq("status", "active"));
        Map<String, CustomFieldDefinition> definitions = new LinkedHashMap<>();
        if (rows != null) {
            for (CustomFieldDefinition definition : rows) {
                if (definition != null && tenantId.equals(definition.getTenantId())
                        && objectType.equals(definition.getObjectType())) {
                    definitions.put(definition.getFieldCode(), definition);
                }
            }
        }
        return definitions;
    }

    /**
     * 按字段类型规范化字段值，保证数字、日期和单选字段后续可用于筛选报表。
     */
    private String normalizeValue(CustomFieldDefinition definition, Object value) {
        String text = value == null ? "" : String.valueOf(value).trim();
        if ("number".equals(definition.getFieldType())) {
            try {
                Double.parseDouble(text);
            } catch (NumberFormatException ex) {
                throw new IllegalArgumentException("数字字段格式无效：" + definition.getFieldCode());
            }
        }
        if ("date".equals(definition.getFieldType())) {
            LocalDate.parse(text);
        }
        if ("select".equals(definition.getFieldType()) && definition.getOptionConfig() != null) {
            boolean matched = false;
            for (String option : definition.getOptionConfig().split(",")) {
                if (text.equals(option.trim())) {
                    matched = true;
                    break;
                }
            }
            if (!matched) {
                throw new IllegalArgumentException("单选字段值不在选项内：" + definition.getFieldCode());
            }
        }
        return text;
    }

    private CustomFieldDefinitionMapper requireDefinitionMapper() {
        CustomFieldDefinitionMapper mapper = definitionMapperProvider == null ? null : definitionMapperProvider.getIfAvailable();
        if (mapper == null) {
            throw new IllegalStateException("自定义字段定义组件不可用");
        }
        return mapper;
    }

    private CustomFieldValueMapper requireValueMapper() {
        CustomFieldValueMapper mapper = valueMapperProvider == null ? null : valueMapperProvider.getIfAvailable();
        if (mapper == null) {
            throw new IllegalStateException("自定义字段值组件不可用");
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
