package com.aicode.saas.service;

import com.aicode.saas.module.crm.mapper.ImportMappingTemplateMapper;
import com.aicode.saas.module.crm.model.ImportMappingTemplate;
import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * 租户导入字段映射模板服务，负责模板保存和租户内复用。
 */
@Service
public class TenantImportMappingTemplateService {
    private static final ObjectMapper JSON_MAPPER = new ObjectMapper();
    private static final TypeReference<Map<String, Object>> MAPPING_TYPE = new TypeReference<Map<String, Object>>() { };
    private static final List<String> IMPORT_OBJECT_TYPES = Arrays.asList(
            "customer", "contact", "lead", "opportunity", "contract", "ticket", "visit", "follow_record");

    private final ObjectProvider<ImportMappingTemplateMapper> templateMapperProvider;
    private final ObjectProvider<TenantImportTemplateService> importTemplateServiceProvider;

    /**
     * 注入模板 Mapper 和导入模板服务，映射保存前必须复用字段白名单校验。
     */
    @Autowired
    public TenantImportMappingTemplateService(ObjectProvider<ImportMappingTemplateMapper> templateMapperProvider,
                                              ObjectProvider<TenantImportTemplateService> importTemplateServiceProvider) {
        this.templateMapperProvider = templateMapperProvider;
        this.importTemplateServiceProvider = importTemplateServiceProvider;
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
                rows.add(templateRow(template, parsedFieldMapping(tenantId, normalizedType, template.getFieldMappingJson())));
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
        Map<String, Object> normalizedMapping = normalizedFieldMapping(tenantId, objectType,
                (Map<String, Object>) mappingValue);
        ImportMappingTemplate template = new ImportMappingTemplate(null, tenantId, objectType,
                templateName, mappingJson(normalizedMapping), actorUserId);
        requireTemplateMapper().insert(template);
        return templateRow(template, normalizedMapping);
    }

    /**
     * 构造模板响应行，保留原始 JSON 的同时返回解析后的字段映射。
     */
    private Map<String, Object> templateRow(ImportMappingTemplate template, Map<String, Object> fieldMapping) {
        return row("id", template.getId(), "tenantId", template.getTenantId(),
                "objectType", template.getObjectType(), "templateName", template.getTemplateName(),
                "fieldMappingJson", template.getFieldMappingJson(), "fieldMapping", fieldMapping,
                "createdAt", template.getCreatedAt());
    }

    /**
     * 调用导入模板服务校验字段白名单，并读取统一后的 header -> targetField 映射。
     */
    @SuppressWarnings("unchecked")
    private Map<String, Object> normalizedFieldMapping(Long tenantId, String objectType, Map<String, Object> mapping) {
        Map<String, Object> validated = requireImportTemplateService().validateFieldMapping(tenantId, objectType, mapping);
        Object normalized = validated.get("fieldMapping");
        if (!(normalized instanceof Map)) {
            throw new IllegalStateException("字段映射校验结果不可用");
        }
        return new LinkedHashMap<>((Map<String, Object>) normalized);
    }

    /**
     * 解析数据库中的映射 JSON，列表接口也按模板服务规范化旧方向映射。
     */
    private Map<String, Object> parsedFieldMapping(Long tenantId, String objectType, String fieldMappingJson) {
        Map<String, Object> parsed = parseMappingJson(fieldMappingJson);
        if (parsed.isEmpty()) {
            return parsed;
        }
        return normalizedFieldMapping(tenantId, objectType, parsed);
    }

    /**
     * 将字段映射 JSON 解析为有序 Map，错误消息不包含 JSON 原文、路径或堆栈。
     */
    private Map<String, Object> parseMappingJson(String fieldMappingJson) {
        String json = optionalString(fieldMappingJson);
        if (json == null) {
            return new LinkedHashMap<>();
        }
        try {
            return new LinkedHashMap<>(JSON_MAPPER.readValue(json, MAPPING_TYPE));
        } catch (JsonProcessingException ex) {
            throw new IllegalStateException("字段映射模板格式不正确");
        }
    }

    /**
     * 将字段映射写为稳定 JSON 字符串，避免返回或持久化额外敏感字段。
     */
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

    /**
     * 规范化导入对象类型，字段映射模板覆盖导入中心首批八类对象。
     */
    private String normalizeObjectType(String objectType) {
        String normalized = stringValue(objectType, "导入对象类型不能为空").toLowerCase(Locale.ROOT);
        if ("follow".equals(normalized) || "follow_task".equals(normalized) || "followrecord".equals(normalized)) {
            normalized = "follow_record";
        }
        if (IMPORT_OBJECT_TYPES.contains(normalized)) {
            return normalized;
        }
        throw new IllegalArgumentException("导入对象类型无效");
    }

    /**
     * 读取必填字符串。
     */
    private String stringValue(Object value, String message) {
        if (value == null || String.valueOf(value).trim().isEmpty()) {
            throw new IllegalArgumentException(message);
        }
        return String.valueOf(value).trim();
    }

    /**
     * 读取可选字符串。
     */
    private String optionalString(Object value) {
        return value == null || String.valueOf(value).trim().isEmpty() ? null : String.valueOf(value).trim();
    }

    /**
     * 转义 JSON 字符串值。
     */
    private String escapeJson(String value) {
        return value.replace("\\", "\\\\").replace("\"", "\\\"");
    }

    /**
     * 获取字段映射模板 Mapper。
     */
    private ImportMappingTemplateMapper requireTemplateMapper() {
        ImportMappingTemplateMapper mapper = templateMapperProvider == null ? null : templateMapperProvider.getIfAvailable();
        if (mapper == null) {
            throw new IllegalStateException("导入模板组件不可用");
        }
        return mapper;
    }

    /**
     * 获取导入模板服务，保存映射模板时不能绕过后端白名单。
     */
    private TenantImportTemplateService requireImportTemplateService() {
        TenantImportTemplateService service = importTemplateServiceProvider == null
                ? null : importTemplateServiceProvider.getIfAvailable();
        if (service == null) {
            throw new IllegalStateException("导入模板服务不可用");
        }
        return service;
    }

    /**
     * 构造接口返回 Map。
     */
    private Map<String, Object> row(Object... values) {
        Map<String, Object> data = new LinkedHashMap<>();
        for (int i = 0; i < values.length; i += 2) {
            data.put(String.valueOf(values[i]), values[i + 1]);
        }
        return data;
    }
}
