package com.aicode.saas.service;

import com.aicode.saas.module.integration.mapper.ApiUsageLogMapper;
import com.aicode.saas.module.integration.model.ApiUsageLog;
import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * 租户 API 调用审计服务，负责调用日志、错误脱敏和简单限流。
 */
@Service
public class TenantApiUsageService {
    private final ObjectProvider<ApiUsageLogMapper> apiUsageLogMapperProvider;

    /**
     * 注入 API 调用日志 Mapper，用于开放接口审计和开发者设置展示。
     */
    @Autowired
    public TenantApiUsageService(ObjectProvider<ApiUsageLogMapper> apiUsageLogMapperProvider) {
        this.apiUsageLogMapperProvider = apiUsageLogMapperProvider;
    }

    /**
     * 记录 API 调用，错误消息进入日志前做简单脱敏。
     */
    public void record(Long tenantId, Long apiKeyId, String path, Integer statusCode, Long durationMs, String errorMessage) {
        requireMapper().insert(new ApiUsageLog(null, tenantId, apiKeyId, path, statusCode, durationMs, sanitize(errorMessage)));
    }

    /**
     * 校验当前 API Key 最近调用数量，超过限制时拒绝继续调用。
     */
    public void ensureWithinLimit(Long tenantId, Long apiKeyId, int limit) {
        List<ApiUsageLog> logs = requireMapper().selectList(new QueryWrapper<ApiUsageLog>()
                .eq("tenant_id", tenantId).eq("api_key_id", apiKeyId));
        if (logs != null && logs.size() >= limit) {
            throw new IllegalStateException("开放 API 调用过于频繁");
        }
    }

    /**
     * 查询最近调用摘要，开发者设置页展示脱敏后的失败原因。
     */
    public List<Map<String, Object>> recentUsage(Long tenantId) {
        List<Map<String, Object>> rows = new ArrayList<>();
        for (ApiUsageLog log : requireMapper().selectList(new QueryWrapper<ApiUsageLog>().eq("tenant_id", tenantId).orderByDesc("created_at"))) {
            if (log != null && tenantId.equals(log.getTenantId())) {
                rows.add(row("id", log.getId(), "apiKeyId", log.getApiKeyId(), "requestPath", log.getRequestPath(),
                        "statusCode", log.getStatusCode(), "durationMs", log.getDurationMs(),
                        "errorMessage", log.getErrorMessage(), "createdAt", log.getCreatedAt()));
            }
        }
        return rows;
    }

    private String sanitize(String errorMessage) {
        if (errorMessage == null) {
            return null;
        }
        return errorMessage.replaceAll("(?i)(token|key|secret)=\\S+", "$1=[REDACTED]");
    }

    private ApiUsageLogMapper requireMapper() {
        ApiUsageLogMapper mapper = apiUsageLogMapperProvider == null ? null : apiUsageLogMapperProvider.getIfAvailable();
        if (mapper == null) {
            throw new IllegalStateException("API 调用日志组件不可用");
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
