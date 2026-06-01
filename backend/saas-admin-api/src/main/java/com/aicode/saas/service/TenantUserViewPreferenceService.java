package com.aicode.saas.service;

import com.aicode.saas.module.crm.mapper.UserViewPreferenceMapper;
import com.aicode.saas.module.crm.model.UserViewPreference;
import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * 租户用户视图偏好服务，负责个人筛选视图和列表列配置保存。
 */
@Service
public class TenantUserViewPreferenceService {
    private final ObjectProvider<UserViewPreferenceMapper> preferenceMapperProvider;

    /**
     * 注入视图偏好 Mapper，视图配置必须按租户和用户隔离。
     */
    @Autowired
    public TenantUserViewPreferenceService(ObjectProvider<UserViewPreferenceMapper> preferenceMapperProvider) {
        this.preferenceMapperProvider = preferenceMapperProvider;
    }

    /**
     * 保存当前用户视图偏好，同一用户同一对象同名视图只影响本人。
     */
    public Map<String, Object> savePreference(Long tenantId, Long userId, Map<String, Object> body) {
        UserViewPreference preference = new UserViewPreference(null, tenantId, userId,
                requiredString(body.get("objectType"), "对象类型不能为空"),
                requiredString(body.get("viewName"), "视图名称不能为空"),
                optionalString(body.get("filterConfig")),
                optionalString(body.get("columnConfig")),
                optionalString(body.get("sortConfig")),
                optionalString(body.get("columnWidthConfig")),
                booleanValue(body.get("shared")));
        requirePreferenceMapper().insert(preference);
        return preferenceRow(preference);
    }

    /**
     * 查询当前用户保存的视图偏好，不能读取同租户其他用户配置。
     */
    public List<Map<String, Object>> currentUserPreferences(Long tenantId, Long userId, String objectType) {
        QueryWrapper<UserViewPreference> query = new QueryWrapper<UserViewPreference>()
                .eq("tenant_id", tenantId)
                .eq("user_id", userId);
        if (objectType != null && !objectType.trim().isEmpty()) {
            query.eq("object_type", objectType.trim());
        }
        List<UserViewPreference> rows = requirePreferenceMapper().selectList(query);
        List<Map<String, Object>> result = new ArrayList<>();
        if (rows != null) {
            for (UserViewPreference row : rows) {
                if (row != null && tenantId.equals(row.getTenantId())
                        && (userId.equals(row.getUserId()) || Boolean.TRUE.equals(row.getShared()))) {
                    result.add(preferenceRow(row));
                }
            }
        }
        return result;
    }

    private Map<String, Object> preferenceRow(UserViewPreference preference) {
        return row("id", preference.getId(), "tenantId", preference.getTenantId(), "userId", preference.getUserId(),
                "objectType", preference.getObjectType(), "viewName", preference.getViewName(),
                "filterConfig", preference.getFilterConfig(), "columnConfig", preference.getColumnConfig(),
                "sortConfig", preference.getSortConfig(), "columnWidthConfig", preference.getColumnWidthConfig(),
                "shared", Boolean.TRUE.equals(preference.getShared()));
    }

    private Boolean booleanValue(Object value) {
        if (value instanceof Boolean) {
            return (Boolean) value;
        }
        return value != null && "true".equalsIgnoreCase(String.valueOf(value));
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

    private UserViewPreferenceMapper requirePreferenceMapper() {
        UserViewPreferenceMapper mapper = preferenceMapperProvider == null ? null : preferenceMapperProvider.getIfAvailable();
        if (mapper == null) {
            throw new IllegalStateException("视图偏好组件不可用");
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
