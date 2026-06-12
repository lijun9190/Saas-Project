package com.aicode.saas.service;

import com.aicode.saas.module.crm.mapper.CustomerMapper;
import com.aicode.saas.module.crm.mapper.LeadMapper;
import com.aicode.saas.module.crm.model.Customer;
import com.aicode.saas.module.crm.model.Lead;
import com.aicode.saas.module.integration.mapper.ApiKeyMapper;
import com.aicode.saas.module.integration.mapper.ApiUsageLogMapper;
import com.aicode.saas.module.integration.model.ApiKey;
import com.aicode.saas.module.integration.model.ApiUsageLog;
import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import com.baomidou.mybatisplus.core.conditions.update.UpdateWrapper;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * 开放 CRM API 服务，负责 API Key 鉴权、scope 校验和轻量开放读写接口。
 */
@Service
public class OpenCrmApiService {
    private static final String API_KEY_BOOTSTRAP_BYPASS_REASON = "open-crm-api-key-hash-bootstrap";
    private static final int API_KEY_CALL_LIMIT = 60;

    private final ObjectProvider<ApiKeyMapper> apiKeyMapperProvider;
    private final ObjectProvider<CustomerMapper> customerMapperProvider;
    private final ObjectProvider<LeadMapper> leadMapperProvider;
    private final ObjectProvider<ApiUsageLogMapper> apiUsageLogMapperProvider;
    private final TenantSqlScopeExecutor tenantSqlScopeExecutor;
    private final ExternalTenantStatusGuard externalTenantStatusGuard;

    /**
     * 注入开放 API 依赖，所有数据读写都从 API Key 所属租户推导边界。
     */
    public OpenCrmApiService(ObjectProvider<ApiKeyMapper> apiKeyMapperProvider,
                             ObjectProvider<CustomerMapper> customerMapperProvider,
                             ObjectProvider<LeadMapper> leadMapperProvider,
                             ObjectProvider<ApiUsageLogMapper> apiUsageLogMapperProvider) {
        this(apiKeyMapperProvider, customerMapperProvider, leadMapperProvider,
                apiUsageLogMapperProvider, new TenantSqlScopeExecutor(),
                ExternalTenantStatusGuard.testBypass());
    }

    /**
     * 注入开放 API 依赖和租户 SQL 执行器，匿名开放请求必须由 API Key 建立可信租户作用域。
     */
    @Autowired
    public OpenCrmApiService(ObjectProvider<ApiKeyMapper> apiKeyMapperProvider,
                             ObjectProvider<CustomerMapper> customerMapperProvider,
                             ObjectProvider<LeadMapper> leadMapperProvider,
                             ObjectProvider<ApiUsageLogMapper> apiUsageLogMapperProvider,
                             TenantSqlScopeExecutor tenantSqlScopeExecutor,
                             ExternalTenantStatusGuard externalTenantStatusGuard) {
        this.apiKeyMapperProvider = apiKeyMapperProvider;
        this.customerMapperProvider = customerMapperProvider;
        this.leadMapperProvider = leadMapperProvider;
        this.apiUsageLogMapperProvider = apiUsageLogMapperProvider;
        this.tenantSqlScopeExecutor = tenantSqlScopeExecutor == null
                ? new TenantSqlScopeExecutor() : tenantSqlScopeExecutor;
        this.externalTenantStatusGuard = externalTenantStatusGuard;
    }

    /**
     * 开放查询接口，按对象和 read scope 返回脱敏字段。
     */
    public List<Map<String, Object>> query(String plainKey, String objectType, Map<String, Object> params) {
        long startedAt = System.currentTimeMillis();
        ApiKey key = null;
        String path = usagePath(objectType);
        try {
            key = authenticate(plainKey);
            final ApiKey authenticatedKey = key;
            return tenantSqlScopeExecutor.withTenant(authenticatedKey.getTenantId(), () -> {
                requireExternalTenantActive(authenticatedKey.getTenantId());
                ApiKeyScopePolicy.ResolvedScopes scopes = resolveScopes(authenticatedKey);
                ensureWithinLimit(authenticatedKey);
                requireScope(scopes.getScopes(), objectType + ":read");
                if ("customer".equals(objectType)) {
                    List<Map<String, Object>> rows = new ArrayList<>();
                    List<Customer> customers = requireCustomerMapper().selectList(
                            new QueryWrapper<Customer>().eq("tenant_id", authenticatedKey.getTenantId()));
                    for (Customer customer : customers) {
                        if (customer != null && authenticatedKey.getTenantId().equals(customer.getTenantId())) {
                            rows.add(row("id", customer.getId(), "tenantId", customer.getTenantId(),
                                    "name", customer.getName(), "contactName", customer.getContactName(),
                                    "ownerUserId", customer.getOwnerUserId()));
                        }
                    }
                    recordUsageSafely(authenticatedKey, path, 200, startedAt, null);
                    return rows;
                }
                recordUsageSafely(authenticatedKey, path, 200, startedAt, null);
                return Collections.emptyList();
            });
        } catch (RuntimeException exception) {
            recordUsageWithinTenantSafely(key, path, statusCode(exception), startedAt, exception.getMessage());
            throw safeOpenApiException(exception);
        }
    }

    /**
     * 开放写入接口，写入租户来自 API Key，不能由请求体覆盖。
     */
    public Map<String, Object> create(String plainKey, String objectType, Map<String, Object> body) {
        long startedAt = System.currentTimeMillis();
        ApiKey key = null;
        String path = usagePath(objectType);
        try {
            key = authenticate(plainKey);
            final ApiKey authenticatedKey = key;
            return tenantSqlScopeExecutor.withTenant(authenticatedKey.getTenantId(), () -> {
                requireExternalTenantActive(authenticatedKey.getTenantId());
                ApiKeyScopePolicy.ResolvedScopes scopes = resolveScopes(authenticatedKey);
                ensureWithinLimit(authenticatedKey);
                requireScope(scopes.getScopes(), objectType + ":write");
                if ("lead".equals(objectType)) {
                    Lead lead = new Lead(null, authenticatedKey.getTenantId(),
                            required(body.get("name"), "线索名称不能为空"),
                            required(body.get("source"), "线索来源不能为空"),
                            authenticatedKey.getCreatedByUserId());
                    requireLeadMapper().insert(lead);
                    Map<String, Object> result = row("id", lead.getId(), "tenantId", lead.getTenantId(),
                            "name", lead.getName(), "source", lead.getSource());
                    recordUsageSafely(authenticatedKey, path, 200, startedAt, null);
                    return result;
                }
                throw new IllegalArgumentException("开放写入对象不支持");
            });
        } catch (RuntimeException exception) {
            recordUsageWithinTenantSafely(key, path, statusCode(exception), startedAt, exception.getMessage());
            throw safeOpenApiException(exception);
        }
    }

    /**
     * 复用 API Key 服务的哈希算法，测试和控制器可用同一口径。
     */
    public static String hashKey(String plainKey) {
        return TenantApiKeyService.hashKey(plainKey);
    }

    private ApiKey authenticate(String plainKey) {
        String hash = hashKey(plainKey);
        // 匿名鉴权只按不可逆哈希和固定状态精确查询，不允许请求参数扩大跨租户范围。
        List<ApiKey> keys = tenantSqlScopeExecutor.withBypass(API_KEY_BOOTSTRAP_BYPASS_REASON,
                () -> requireApiKeyMapper().selectList(new QueryWrapper<ApiKey>()
                        .eq("key_hash", hash)
                        .eq("key_status", "active")));
        for (ApiKey key : keys) {
            if (key != null && hash.equals(key.getKeyHash()) && "active".equals(key.getKeyStatus())) {
                return key;
            }
        }
        throw new IllegalArgumentException("API Key 无效");
    }

    /**
     * 使用结构化集合执行精确授权，禁止相似字符串或通配符扩大权限。
     */
    private void requireScope(Set<String> grantedScopes, String scope) {
        if (!grantedScopes.contains(scope)) {
            throw new IllegalStateException("API Key 权限不足");
        }
    }

    /**
     * 兼容读取历史逗号配置并原地迁移；非法历史配置会立即停用并由调用日志记录。
     */
    private ApiKeyScopePolicy.ResolvedScopes resolveScopes(ApiKey key) {
        ApiKeyScopePolicy.ResolvedScopes scopes;
        try {
            scopes = ApiKeyScopePolicy.resolve(key.getScopeConfig());
        } catch (IllegalArgumentException exception) {
            requireApiKeyMapper().update(null, new UpdateWrapper<ApiKey>()
                    .eq("tenant_id", key.getTenantId())
                    .eq("id", key.getId())
                    .eq("key_status", "active")
                    .set("key_status", "disabled"));
            throw new IllegalStateException("API Key 权限配置无效");
        }
        if (!scopes.getNormalizedConfig().equals(key.getScopeConfig())) {
            int updated = requireApiKeyMapper().update(null, new UpdateWrapper<ApiKey>()
                    .eq("tenant_id", key.getTenantId())
                    .eq("id", key.getId())
                    .eq("key_status", "active")
                    .eq("scope_config", key.getScopeConfig())
                    .set("scope_config", scopes.getNormalizedConfig()));
            if (updated == 1) {
                key.replaceScopeConfig(scopes.getNormalizedConfig());
            }
        }
        return scopes;
    }

    /**
     * 在进入对象读写前按 API Key 最近调用数量做轻量限流，避免开放接口被单一密钥持续刷爆。
     */
    private void ensureWithinLimit(ApiKey key) {
        ApiUsageLogMapper mapper = optionalApiUsageLogMapper();
        if (mapper == null) {
            return;
        }
        LocalDateTime windowStart = LocalDateTime.now().minusMinutes(1);
        Long usageCount = mapper.selectCount(new QueryWrapper<ApiUsageLog>()
                .eq("tenant_id", key.getTenantId())
                .eq("api_key_id", key.getId())
                .ge("created_at", windowStart));
        if (usageCount != null && usageCount >= API_KEY_CALL_LIMIT) {
            throw new IllegalStateException("开放 API 调用过于频繁");
        }
    }

    /**
     * 记录开放 API 调用摘要，错误信息只保留脱敏后的排查线索，不记录明文密钥或请求体。
     */
    private void recordUsage(ApiKey key, String path, Integer statusCode, long startedAt, String errorMessage) {
        ApiUsageLogMapper mapper = optionalApiUsageLogMapper();
        if (mapper == null || key == null) {
            return;
        }
        long durationMs = Math.max(0L, System.currentTimeMillis() - startedAt);
        mapper.insert(new ApiUsageLog(null, key.getTenantId(), key.getId(), path, statusCode, durationMs, sanitize(errorMessage)));
    }

    /**
     * 在当前租户作用域内尽力写入调用日志，审计组件故障不能覆盖原始业务结果。
     */
    private void recordUsageSafely(ApiKey key, String path, Integer statusCode, long startedAt,
                                   String errorMessage) {
        try {
            recordUsage(key, path, statusCode, startedAt, errorMessage);
        } catch (RuntimeException ignored) {
            // 调用日志仅用于审计辅助，失败时不暴露 SQL、连接信息或内部路径。
        }
    }

    /**
     * 异常退出租户作用域后按已认证租户补写调用日志，无效密钥不会触发任何租户表操作。
     */
    private void recordUsageWithinTenantSafely(ApiKey key, String path, Integer statusCode, long startedAt,
                                               String errorMessage) {
        if (key == null || key.getTenantId() == null) {
            return;
        }
        try {
            tenantSqlScopeExecutor.withTenant(key.getTenantId(),
                    () -> recordUsageSafely(key, path, statusCode, startedAt, errorMessage));
        } catch (RuntimeException ignored) {
            // 租户作用域或日志组件异常时保持失败关闭，并避免替换原始业务异常。
        }
    }

    /**
     * 把凭证形态和底层诊断细节替换为安全摘要，避免审计表保存密钥、SQL 或内部路径。
     */
    private String sanitize(String errorMessage) {
        if (errorMessage == null) {
            return null;
        }
        String sanitized = errorMessage.replaceAll("(?i)(token|key|secret)=\\S+", "$1=[REDACTED]");
        if (sanitized.matches("(?is).*(select|insert|update|delete)\\s+.*")
                || sanitized.matches("(?is).*(jdbc:|java\\.|org\\.|com\\.aicode\\.).*")) {
            return "开放 API 调用失败";
        }
        return sanitized.length() > 200 ? sanitized.substring(0, 200) : sanitized;
    }

    /**
     * 只记录服务端支持的固定开放接口路径，避免把任意路由片段写入审计数据。
     */
    private String usagePath(String objectType) {
        if ("customer".equals(objectType) || "lead".equals(objectType)) {
            return "/open-api/crm/" + objectType;
        }
        return "/open-api/crm/unsupported";
    }

    /**
     * 隐藏底层 SQL、JDBC 和内部类路径，保留既有稳定业务异常响应。
     */
    private RuntimeException safeOpenApiException(RuntimeException exception) {
        String message = exception == null ? null : exception.getMessage();
        if (message == null
                || message.matches("(?is).*(select|insert|update|delete)\\s+.*")
                || message.matches("(?is).*(jdbc:|java\\.|org\\.|com\\.aicode\\.|[/\\\\].*\\.java).*")) {
            return new IllegalStateException("开放 API 调用失败");
        }
        return exception;
    }

    private int statusCode(RuntimeException exception) {
        return exception != null && "开放 API 调用过于频繁".equals(exception.getMessage()) ? 429 : 400;
    }

    private ApiKeyMapper requireApiKeyMapper() {
        ApiKeyMapper mapper = apiKeyMapperProvider == null ? null : apiKeyMapperProvider.getIfAvailable();
        if (mapper == null) {
            throw new IllegalStateException("API Key 组件不可用");
        }
        return mapper;
    }

    private CustomerMapper requireCustomerMapper() {
        CustomerMapper mapper = customerMapperProvider == null ? null : customerMapperProvider.getIfAvailable();
        if (mapper == null) {
            throw new IllegalStateException("客户组件不可用");
        }
        return mapper;
    }

    /**
     * 获取线索 Mapper，开放写入必须真实落库，组件缺失时禁止返回假成功。
     */
    private LeadMapper requireLeadMapper() {
        LeadMapper mapper = leadMapperProvider == null ? null : leadMapperProvider.getIfAvailable();
        if (mapper == null) {
            throw new IllegalStateException("线索组件不可用");
        }
        return mapper;
    }

    /**
     * 在 scope、限流和对象访问前校验 API Key 所属企业状态。
     */
    private void requireExternalTenantActive(Long tenantId) {
        if (externalTenantStatusGuard == null) {
            throw new IllegalStateException("企业状态组件不可用");
        }
        externalTenantStatusGuard.requireActive(tenantId);
    }

    private ApiUsageLogMapper optionalApiUsageLogMapper() {
        return apiUsageLogMapperProvider == null ? null : apiUsageLogMapperProvider.getIfAvailable();
    }

    private String required(Object value, String message) {
        if (value == null || String.valueOf(value).trim().isEmpty()) {
            throw new IllegalArgumentException(message);
        }
        return String.valueOf(value).trim();
    }

    private Map<String, Object> row(Object... values) {
        Map<String, Object> data = new LinkedHashMap<>();
        for (int i = 0; i < values.length; i += 2) {
            data.put(String.valueOf(values[i]), values[i + 1]);
        }
        return data;
    }
}
