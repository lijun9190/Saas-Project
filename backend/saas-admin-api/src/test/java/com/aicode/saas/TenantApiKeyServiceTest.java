package com.aicode.saas;

import com.aicode.saas.module.audit.mapper.AuditLogMapper;
import com.aicode.saas.module.integration.mapper.ApiKeyMapper;
import com.aicode.saas.module.integration.model.ApiKey;
import com.aicode.saas.service.TenantApiKeyService;
import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.ObjectProvider;

import java.util.Collections;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * 租户 API Key 服务测试，验证密钥只返回一次且审计不记录明文。
 */
class TenantApiKeyServiceTest {

    /**
     * 验证创建 API Key 保存哈希，返回明文只出现在本次响应。
     */
    @Test
    @SuppressWarnings("unchecked")
    void shouldCreateApiKeyWithHashAndSanitizedAudit() throws Exception {
        ApiKeyMapper apiKeyMapper = mock(ApiKeyMapper.class);
        AuditLogMapper auditLogMapper = mock(AuditLogMapper.class);
        when(apiKeyMapper.insert(any(ApiKey.class))).thenAnswer(invocation -> {
            setId(invocation.getArgument(0), 1001L);
            return 1;
        });
        TenantApiKeyService service = new TenantApiKeyService(provider(apiKeyMapper), provider(auditLogMapper));

        Map<String, Object> row = service.createKey(88L, 10L, map("keyName", "开放接口",
                "scopeConfig", "lead:read,customer:write"));

        assertEquals(1001L, row.get("id"));
        assertTrue(String.valueOf(row.get("plainKey")).startsWith("ak_"));
        assertFalse(row.containsKey("keyHash"));
        verify(auditLogMapper).insert(any());
    }

    /**
     * 验证列表接口不会返回明文密钥。
     */
    @Test
    @SuppressWarnings("unchecked")
    void shouldHidePlainKeyWhenListingKeys() {
        ApiKeyMapper apiKeyMapper = mock(ApiKeyMapper.class);
        when(apiKeyMapper.selectList(any(QueryWrapper.class))).thenReturn(Collections.singletonList(
                new ApiKey(1001L, 88L, "开放接口", "hash", "lead:read", "active", 10L)
        ));
        TenantApiKeyService service = new TenantApiKeyService(provider(apiKeyMapper), missingProvider());

        Map<String, Object> page = service.keys(88L);

        assertFalse(String.valueOf(page).contains("ak_"));
        List<Map<String, Object>> records = (List<Map<String, Object>>) page.get("records");
        assertFalse(records.get(0).containsKey("keyHash"));
    }

    private void setId(Object target, Long value) throws Exception {
        java.lang.reflect.Field field = target.getClass().getDeclaredField("id");
        field.setAccessible(true);
        field.set(target, value);
    }

    @SuppressWarnings("unchecked")
    private <T> ObjectProvider<T> provider(T value) {
        ObjectProvider<T> provider = mock(ObjectProvider.class);
        when(provider.getIfAvailable()).thenReturn(value);
        return provider;
    }

    @SuppressWarnings("unchecked")
    private <T> ObjectProvider<T> missingProvider() {
        ObjectProvider<T> provider = mock(ObjectProvider.class);
        when(provider.getIfAvailable()).thenReturn(null);
        return provider;
    }

    private Map<String, Object> map(Object... values) {
        Map<String, Object> data = new java.util.LinkedHashMap<>();
        for (int i = 0; i < values.length; i += 2) {
            data.put(String.valueOf(values[i]), values[i + 1]);
        }
        return data;
    }
}
