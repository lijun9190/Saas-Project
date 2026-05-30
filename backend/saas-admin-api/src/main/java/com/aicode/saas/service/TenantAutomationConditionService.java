package com.aicode.saas.service;

import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.stereotype.Service;

import java.util.Arrays;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * 自动化条件服务，使用白名单字段解析前端条件构建器输出，避免任意字段或 SQL 片段进入执行器。
 */
@Service
public class TenantAutomationConditionService {
    private static final ObjectMapper JSON_MAPPER = new ObjectMapper();
    private static final Set<String> ALLOWED_KEYS = new HashSet<>(Arrays.asList(
            "priority", "lifecycle", "source", "tags", "ownerUserId", "amountGte",
            "amountLte", "stage", "unfollowedDaysGte", "unfollowedDaysLte"
    ));

    /**
     * 判断业务对象事实是否命中自动化条件，空条件默认命中。
     */
    public boolean matches(String conditionConfig, Map<String, Object> facts) {
        Map<String, Object> conditions = parseConditions(conditionConfig);
        Map<String, Object> safeFacts = facts == null ? Collections.<String, Object>emptyMap() : facts;
        for (Map.Entry<String, Object> entry : conditions.entrySet()) {
            validateKeyAndValue(entry.getKey(), entry.getValue());
            if (!matchesOne(entry.getKey(), entry.getValue(), safeFacts)) {
                return false;
            }
        }
        return true;
    }

    /**
     * 解析条件 JSON，空对象代表无额外限制，非法 JSON 统一返回业务错误。
     */
    private Map<String, Object> parseConditions(String conditionConfig) {
        if (conditionConfig == null || conditionConfig.trim().isEmpty() || "{}".equals(conditionConfig.trim())) {
            return Collections.emptyMap();
        }
        try {
            return JSON_MAPPER.readValue(conditionConfig, new TypeReference<Map<String, Object>>() {});
        } catch (Exception ex) {
            throw new IllegalArgumentException("自动化条件配置不是有效 JSON");
        }
    }

    /**
     * 校验条件字段和文本值，阻断未知字段及明显 SQL 片段。
     */
    private void validateKeyAndValue(String key, Object value) {
        if (!ALLOWED_KEYS.contains(key)) {
            throw new IllegalArgumentException("自动化条件字段不允许：" + key);
        }
        String text = String.valueOf(value == null ? "" : value).toLowerCase();
        if (text.contains(";") || text.contains(" drop ") || text.contains(" delete ")
                || text.contains(" truncate ") || text.contains("--")) {
            throw new IllegalArgumentException("自动化条件包含不安全内容");
        }
    }

    /**
     * 根据字段类型执行单项匹配，数值区间和标签集合使用专门逻辑处理。
     */
    @SuppressWarnings("unchecked")
    private boolean matchesOne(String key, Object expected, Map<String, Object> facts) {
        if ("tags".equals(key)) {
            Object factTags = facts.get("tags");
            if (!(expected instanceof List) || !(factTags instanceof List)) {
                return false;
            }
            return ((List<Object>) factTags).containsAll((List<Object>) expected);
        }
        if ("amountGte".equals(key)) {
            return number(facts.get("amountCent")) >= number(expected);
        }
        if ("amountLte".equals(key)) {
            return number(facts.get("amountCent")) <= number(expected);
        }
        if ("unfollowedDaysGte".equals(key)) {
            return number(facts.get("unfollowedDays")) >= number(expected);
        }
        if ("unfollowedDaysLte".equals(key)) {
            return number(facts.get("unfollowedDays")) <= number(expected);
        }
        return String.valueOf(expected).equals(String.valueOf(facts.get(key)));
    }

    /**
     * 将条件值转换为数字，非法数字按条件配置错误处理。
     */
    private long number(Object value) {
        try {
            return Long.parseLong(String.valueOf(value));
        } catch (Exception ex) {
            throw new IllegalArgumentException("自动化条件数字格式无效");
        }
    }
}
