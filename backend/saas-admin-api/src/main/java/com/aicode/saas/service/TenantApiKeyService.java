package com.aicode.saas.service;

import com.aicode.saas.module.audit.mapper.AuditLogMapper;
import com.aicode.saas.module.audit.model.AuditLog;
import com.aicode.saas.module.integration.mapper.ApiKeyMapper;
import com.aicode.saas.module.integration.model.ApiKey;
import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import com.baomidou.mybatisplus.core.conditions.update.UpdateWrapper;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;

import java.security.MessageDigest;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * 租户 API Key 服务，负责密钥创建、哈希保存和开发者设置页列表展示。
 */
@Service
public class TenantApiKeyService {
    private final ObjectProvider<ApiKeyMapper> apiKeyMapperProvider;
    private final ObjectProvider<AuditLogMapper> auditLogMapperProvider;

    /**
     * 注入 API Key 依赖，审计内容只记录密钥名称和范围，不记录明文密钥。
     */
    @Autowired
    public TenantApiKeyService(ObjectProvider<ApiKeyMapper> apiKeyMapperProvider,
                               ObjectProvider<AuditLogMapper> auditLogMapperProvider) {
        this.apiKeyMapperProvider = apiKeyMapperProvider;
        this.auditLogMapperProvider = auditLogMapperProvider;
    }

    /**
     * 创建 API Key，明文只在本次响应返回，后续列表只展示元数据。
     */
    public Map<String, Object> createKey(Long tenantId, Long actorUserId, Map<String, Object> body) {
        String plainKey = "ak_" + UUID.randomUUID().toString().replace("-", "");
        ApiKeyScopePolicy.ResolvedScopes scopes = ApiKeyScopePolicy.resolve(body.get("scopeConfig"));
        ApiKey key = new ApiKey(null, tenantId, required(body.get("keyName"), "密钥名称不能为空"),
                hashKey(plainKey), scopes.getNormalizedConfig(), "active", actorUserId);
        requireApiKeyMapper().insert(key);
        writeAudit(tenantId, actorUserId, "api_key.created", "创建 API Key：" + key.getKeyName());
        Map<String, Object> row = keyRow(key);
        row.put("plainKey", plainKey);
        return row;
    }

    /**
     * 更新 API Key 权限，按租户校验密钥归属并只保存白名单内的规范 JSON。
     */
    public Map<String, Object> updateScope(Long tenantId, Long actorUserId, Long apiKeyId, Map<String, Object> body) {
        ApiKey key = findTenantKey(tenantId, apiKeyId);
        ApiKeyScopePolicy.ResolvedScopes scopes = ApiKeyScopePolicy.resolve(body.get("scopeConfig"));
        int updated = requireApiKeyMapper().update(null, new UpdateWrapper<ApiKey>()
                .eq("tenant_id", tenantId)
                .eq("id", apiKeyId)
                .set("scope_config", scopes.getNormalizedConfig()));
        if (updated != 1) {
            throw new IllegalStateException("API Key 权限更新失败");
        }
        key.replaceScopeConfig(scopes.getNormalizedConfig());
        writeAudit(tenantId, actorUserId, "api_key.scope_updated", "更新 API Key 权限：" + key.getKeyName());
        return keyRow(key);
    }

    /**
     * 查询 API Key 列表，永远不返回明文密钥。
     */
    public Map<String, Object> keys(Long tenantId) {
        List<Map<String, Object>> rows = new ArrayList<>();
        for (ApiKey key : requireApiKeyMapper().selectList(new QueryWrapper<ApiKey>().eq("tenant_id", tenantId))) {
            if (key != null && tenantId.equals(key.getTenantId())) {
                rows.add(keyRow(key));
            }
        }
        return row("records", rows, "total", rows.size());
    }

    /**
     * 使用 SHA-256 保存密钥哈希，避免数据库泄露时暴露明文。
     */
    public static String hashKey(String plainKey) {
        try {
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            byte[] bytes = digest.digest(plainKey.getBytes(java.nio.charset.StandardCharsets.UTF_8));
            StringBuilder builder = new StringBuilder();
            for (byte b : bytes) {
                builder.append(String.format("%02x", b));
            }
            return builder.toString();
        } catch (Exception exception) {
            throw new IllegalStateException("API Key 哈希失败");
        }
    }

    private Map<String, Object> keyRow(ApiKey key) {
        // API Key 哈希属于凭证验证材料，只返回管理页需要展示的非敏感元数据。
        return row("id", key.getId(), "tenantId", key.getTenantId(), "keyName", key.getKeyName(),
                "scopeConfig", key.getScopeConfig(), "keyStatus", key.getKeyStatus(), "lastUsedAt", key.getLastUsedAt());
    }

    private ApiKeyMapper requireApiKeyMapper() {
        ApiKeyMapper mapper = apiKeyMapperProvider == null ? null : apiKeyMapperProvider.getIfAvailable();
        if (mapper == null) {
            throw new IllegalStateException("API Key 组件不可用");
        }
        return mapper;
    }

    /**
     * 在当前租户内加载 API Key，避免管理接口通过伪造 ID 修改其他租户密钥。
     */
    private ApiKey findTenantKey(Long tenantId, Long apiKeyId) {
        List<ApiKey> keys = requireApiKeyMapper().selectList(new QueryWrapper<ApiKey>()
                .eq("tenant_id", tenantId).eq("id", apiKeyId));
        for (ApiKey key : keys) {
            if (key != null && tenantId.equals(key.getTenantId()) && apiKeyId.equals(key.getId())) {
                return key;
            }
        }
        throw new IllegalArgumentException("API Key 不存在");
    }

    private void writeAudit(Long tenantId, Long actorUserId, String action, String detail) {
        AuditLogMapper mapper = auditLogMapperProvider == null ? null : auditLogMapperProvider.getIfAvailable();
        if (mapper != null) {
            mapper.insert(new AuditLog(null, tenantId, actorUserId, action, detail));
        }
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
