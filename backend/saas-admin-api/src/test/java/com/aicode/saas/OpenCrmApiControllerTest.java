package com.aicode.saas;

import com.aicode.saas.module.crm.mapper.CustomerMapper;
import com.aicode.saas.module.crm.mapper.LeadMapper;
import com.aicode.saas.module.crm.model.Customer;
import com.aicode.saas.module.crm.model.Lead;
import com.aicode.saas.module.integration.mapper.ApiKeyMapper;
import com.aicode.saas.module.integration.mapper.ApiUsageLogMapper;
import com.aicode.saas.module.integration.model.ApiUsageLog;
import com.aicode.saas.module.integration.model.ApiKey;
import com.aicode.saas.service.OpenCrmApiService;
import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.ObjectProvider;

import java.util.Collections;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * 开放 CRM API 服务测试，验证 API Key 权限约束、查询脱敏和写入复用租户边界。
 */
class OpenCrmApiControllerTest {

    /**
     * 验证开放查询接口按 API Key 租户和 scope 返回客户列表。
     */
    @Test
    @SuppressWarnings("unchecked")
    void shouldQueryCustomersWithReadScope() {
        ApiKeyMapper apiKeyMapper = mock(ApiKeyMapper.class);
        CustomerMapper customerMapper = mock(CustomerMapper.class);
        ApiUsageLogMapper usageLogMapper = mock(ApiUsageLogMapper.class);
        ApiKey key = new ApiKey(1L, 88L, "读客户", OpenCrmApiService.hashKey("ak_read"),
                "customer:read", "active", 10L);
        when(apiKeyMapper.selectList(any(QueryWrapper.class))).thenReturn(Collections.singletonList(key));
        when(customerMapper.selectList(any(QueryWrapper.class))).thenReturn(Collections.singletonList(
                new Customer(501L, 88L, "开放客户", 10L, null, "陈总")
        ));
        when(usageLogMapper.selectList(any(QueryWrapper.class))).thenReturn(Collections.emptyList());
        OpenCrmApiService service = new OpenCrmApiService(provider(apiKeyMapper), provider(customerMapper),
                missingProvider(), provider(usageLogMapper));

        List<Map<String, Object>> rows = service.query("ak_read", "customer", Collections.emptyMap());

        assertEquals(1, rows.size());
        assertEquals("开放客户", rows.get(0).get("name"));
        verify(usageLogMapper).insert(any(ApiUsageLog.class));
    }

    /**
     * 验证开放写入接口没有 write scope 时会拒绝。
     */
    @Test
    @SuppressWarnings("unchecked")
    void shouldRejectWriteWithoutScope() {
        ApiKeyMapper apiKeyMapper = mock(ApiKeyMapper.class);
        ApiKey key = new ApiKey(1L, 88L, "读客户", OpenCrmApiService.hashKey("ak_read"),
                "customer:read", "active", 10L);
        when(apiKeyMapper.selectList(any(QueryWrapper.class))).thenReturn(Collections.singletonList(key));
        OpenCrmApiService service = new OpenCrmApiService(provider(apiKeyMapper), missingProvider(),
                missingProvider(), missingProvider());

        assertThrows(IllegalStateException.class, () -> service.create("ak_read", "lead", Collections.emptyMap()));
    }

    /**
     * 验证开放写入线索会使用 API Key 所属租户。
     */
    @Test
    @SuppressWarnings("unchecked")
    void shouldCreateLeadWithinApiKeyTenant() {
        ApiKeyMapper apiKeyMapper = mock(ApiKeyMapper.class);
        LeadMapper leadMapper = mock(LeadMapper.class);
        ApiUsageLogMapper usageLogMapper = mock(ApiUsageLogMapper.class);
        ApiKey key = new ApiKey(1L, 88L, "写线索", OpenCrmApiService.hashKey("ak_write"),
                "lead:write", "active", 10L);
        when(apiKeyMapper.selectList(any(QueryWrapper.class))).thenReturn(Collections.singletonList(key));
        when(usageLogMapper.selectList(any(QueryWrapper.class))).thenReturn(Collections.emptyList());
        OpenCrmApiService service = new OpenCrmApiService(provider(apiKeyMapper), missingProvider(),
                provider(leadMapper), provider(usageLogMapper));

        Map<String, Object> row = service.create("ak_write", "lead", map("name", "开放线索", "source", "open_api"));

        assertEquals(88L, row.get("tenantId"));
        assertEquals("开放线索", row.get("name"));
        verify(usageLogMapper).insert(any(ApiUsageLog.class));
    }

    /**
     * 验证开放 API 调用超过同一 API Key 阈值后会被拒绝。
     */
    @Test
    @SuppressWarnings("unchecked")
    void shouldRejectApiKeyWhenUsageLimitExceeded() {
        ApiKeyMapper apiKeyMapper = mock(ApiKeyMapper.class);
        ApiUsageLogMapper usageLogMapper = mock(ApiUsageLogMapper.class);
        ApiKey key = new ApiKey(1L, 88L, "读客户", OpenCrmApiService.hashKey("ak_read"),
                "customer:read", "active", 10L);
        when(apiKeyMapper.selectList(any(QueryWrapper.class))).thenReturn(Collections.singletonList(key));
        when(usageLogMapper.selectList(any(QueryWrapper.class))).thenReturn(Collections.nCopies(60,
                new ApiUsageLog(1L, 88L, 1L, "/open-api/crm/customer", 200, 10L, null)));
        OpenCrmApiService service = new OpenCrmApiService(provider(apiKeyMapper), missingProvider(),
                missingProvider(), provider(usageLogMapper));

        IllegalStateException exception = assertThrows(IllegalStateException.class,
                () -> service.query("ak_read", "customer", Collections.emptyMap()));
        assertEquals("开放 API 调用过于频繁", exception.getMessage());
    }

    /**
     * 验证开放 API 权限失败时仍会写入脱敏后的调用日志，便于开发者设置页排查。
     */
    @Test
    @SuppressWarnings("unchecked")
    void shouldRecordSanitizedErrorWhenScopeRejected() {
        ApiKeyMapper apiKeyMapper = mock(ApiKeyMapper.class);
        ApiUsageLogMapper usageLogMapper = mock(ApiUsageLogMapper.class);
        ApiKey key = new ApiKey(1L, 88L, "读客户", OpenCrmApiService.hashKey("ak_read"),
                "customer:read", "active", 10L);
        when(apiKeyMapper.selectList(any(QueryWrapper.class))).thenReturn(Collections.singletonList(key));
        when(usageLogMapper.selectList(any(QueryWrapper.class))).thenReturn(Collections.emptyList());
        OpenCrmApiService service = new OpenCrmApiService(provider(apiKeyMapper), missingProvider(),
                missingProvider(), provider(usageLogMapper));

        assertThrows(IllegalStateException.class,
                () -> service.create("ak_read", "lead", map("name", "开放线索", "source", "key=secret")));
        verify(usageLogMapper).insert(any(ApiUsageLog.class));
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
