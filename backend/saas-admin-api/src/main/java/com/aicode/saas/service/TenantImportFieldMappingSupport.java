package com.aicode.saas.service;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * 导入字段映射解析辅助类，统一处理对象导入阶段的表头别名和可视化字段映射。
 */
public final class TenantImportFieldMappingSupport {

    private TenantImportFieldMappingSupport() {
    }

    /**
     * 按 CSV 表头顺序输出目标字段编码，优先使用可视化映射，再回退到对象自身表头别名。
     */
    public static List<String> fieldsByIndex(List<String> headers, Map<String, String> aliases,
                                             Object fieldMappingValue) {
        Map<String, String> explicitMapping = normalizeFieldMapping(headers, new LinkedHashSet<>(aliases.values()),
                fieldMappingValue);
        List<String> fields = new ArrayList<>();
        for (String header : headers) {
            String normalizedHeader = optionalString(header);
            String mappedField = normalizedHeader == null ? null : explicitMapping.get(normalizedHeader);
            fields.add(mappedField == null ? aliases.get(normalizedHeader) : mappedField);
        }
        return fields;
    }

    /**
     * 解析显式字段映射；有 CSV 表头上下文时可识别旧版 targetField -> header 方向。
     */
    @SuppressWarnings("unchecked")
    public static Map<String, String> normalizeFieldMapping(List<String> headers, Set<String> allowedFields,
                                                            Object fieldMappingValue) {
        Map<String, String> mapping = new LinkedHashMap<>();
        if (!(fieldMappingValue instanceof Map)) {
            return mapping;
        }
        Set<String> sourceHeaders = normalizedSet(headers);
        for (Map.Entry<Object, Object> entry : ((Map<Object, Object>) fieldMappingValue).entrySet()) {
            String sourceHeader = optionalString(entry.getKey());
            String targetField = optionalString(entry.getValue());
            if (sourceHeader == null || targetField == null) {
                continue;
            }
            MappingDirection direction = resolveDirection(sourceHeader, targetField, sourceHeaders, allowedFields);
            if (direction == null) {
                throw new IllegalArgumentException("字段映射不在导入模板白名单内");
            }
            mapping.put(direction.sourceHeader, direction.targetField);
        }
        return mapping;
    }

    /**
     * 利用当前 CSV 表头消除新旧映射方向歧义，避免字段编码表头被误判为旧版目标字段。
     */
    private static MappingDirection resolveDirection(String sourceHeader, String targetField, Set<String> sourceHeaders,
                                                     Set<String> allowedFields) {
        boolean sourceHeaderExists = sourceHeaders.contains(sourceHeader);
        boolean legacyHeaderExists = sourceHeaders.contains(targetField);
        boolean sourceIsAllowed = allowedFields.contains(sourceHeader);
        boolean targetIsAllowed = allowedFields.contains(targetField);
        if (sourceHeaderExists && targetIsAllowed) {
            return new MappingDirection(sourceHeader, targetField);
        }
        if (legacyHeaderExists && sourceIsAllowed) {
            return new MappingDirection(targetField, sourceHeader);
        }
        if (targetIsAllowed && !sourceIsAllowed) {
            return new MappingDirection(sourceHeader, targetField);
        }
        if (sourceIsAllowed && !targetIsAllowed) {
            return new MappingDirection(targetField, sourceHeader);
        }
        if (sourceIsAllowed) {
            throw new IllegalArgumentException("字段映射方向存在歧义，请使用 CSV 表头到目标字段的映射");
        }
        if (targetIsAllowed) {
            return new MappingDirection(sourceHeader, targetField);
        }
        return null;
    }

    /**
     * 规范化表头集合，空白表头不参与映射方向判断。
     */
    private static Set<String> normalizedSet(List<String> values) {
        Set<String> normalized = new LinkedHashSet<>();
        if (values == null) {
            return normalized;
        }
        for (String value : values) {
            String text = optionalString(value);
            if (text != null) {
                normalized.add(text);
            }
        }
        return normalized;
    }

    /**
     * 将输入转换为去首尾空白的字符串，空字符串统一视为缺失。
     */
    private static String optionalString(Object value) {
        if (value == null) {
            return null;
        }
        String text = String.valueOf(value).trim();
        return text.isEmpty() ? null : text;
    }

    /**
     * 记录已判定方向的源表头和目标字段编码。
     */
    private static final class MappingDirection {
        private final String sourceHeader;
        private final String targetField;

        private MappingDirection(String sourceHeader, String targetField) {
            this.sourceHeader = sourceHeader;
            this.targetField = targetField;
        }
    }
}
