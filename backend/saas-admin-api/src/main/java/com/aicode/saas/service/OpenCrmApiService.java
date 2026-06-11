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
        String path = "/open-api/crm/" + objectType;
        try {
            key = authenticate(plainKey);
            requireExternalTenantActive(key.getTenantId());
            ApiKeyScopePolicy.ResolvedScopes scopes = resolveScopes(key);
            ensureWithinLimit(key);
            requireScope(scopes.getScopes(), objectType + ":read");
            if ("customer".equals(objectType)) {
                final Long tenantId = key.getTenantId();
                List<Map<String, Object>> rows = new ArrayList<>();
                List<Customer> customers = tenantSqlScopeExecutor.withTenant(tenantId,
                        () -> requireCustomerMapper().selectList(
                                new QueryWrapper<Customer>().eq("tenant_id", tenantId)));
                for (Customer customer : customers) {
                    if (customer != null && key.getTenantId().equals(customer.getTenantId())) {
                        rows.add(row("id", customer.getId(), "tenantId", customer.getTenantId(), "name", customer.getName(),
                                "contactName", customer.getContactName(), "ownerUserId", customer.getOwnerUserId()));
                    }
                }
                recordUsage(key, path, 200, startedAt, null);
                return rows;
            }
            recordUsage(key, path, 200, startedAt, null);
            return Collections.emptyList();
        } catch (RuntimeException exception) {
            recordUsage(key, path, statusCode(exception), startedAt, exception.getMessage());
            throw exception;
        }
    }

    /**
     * 开放写入接口，写入租户来自 API Key，不能由请求体覆盖。
     */
    public Map<String, Object> create(String plainKey, String objectType, Map<String, Object> body) {
        long startedAt = System.currentTimeMillis();
        ApiKey key = null;
        String path = "/open-api/crm/" + objectType;
        try {
            key = authenticate(plainKey);
            requireExternalTenantActive(key.getTenantId());
            ApiKeyScopePolicy.ResolvedScopes scopes = resolveScopes(key);
            ensureWithinLimit(key);
            requireScope(scopes.getScopes(), objectType + ":write");
            if ("lead".equals(objectType)) {
                final Long tenantId = key.getTenantId();
                Lead lead = new Lead(null, key.getTenantId(), required(body.get("name"), "线索名称不能为空"),
                        required(body.get("source"), "线索来源不能为空"), key.getCreatedByUserId());
                LeadMapper mapper = requireLeadMapper();
                tenantSqlScopeExecutor.withTenant(tenantId, () -> mapper.insert(lead));
                Map<String, Object> result = row("id", lead.getId(), "tenantId", lead.getTenantId(), "name", lead.getName(), "source", lead.getSource());
                recordUsage(key, path, 200, startedAt, null);
                return result;
            }
            throw new IllegalArgumentException("开放写入对象不支持");
        } catch (RuntimeException exception) {
            recordUsage(key, path, statusCode(exception), startedAt, exception.getMessage());
            throw exception;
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
        List<ApiKey> keys = requireApiKeyMapper().selectList(new QueryWrapper<ApiKey>().eq("key_hash", hash).eq("key_status", "active"));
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
     * 把常见凭证形态替换为占位符，避免调用失败原因把 token、key 或 secret 写入审计表。
     */
    private String sanitize(String errorMessage) {
        if (errorMessage == null) {
            return null;
        }
        return errorMessage.replaceAll("(?i)(token|key|secret)=\\S+", "$1=[REDACTED]");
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
