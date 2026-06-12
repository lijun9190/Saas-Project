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
import com.aicode.saas.service.ExternalTenantStatusGuard;
import com.aicode.saas.service.TenantSqlScopeExecutor;
import com.aicode.saas.security.TenantSqlContext;
import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import com.baomidou.mybatisplus.core.conditions.update.UpdateWrapper;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.beans.factory.ObjectProvider;

import java.util.Collections;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.mockito.Mockito.never;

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
        when(apiKeyMapper.selectList(any(QueryWrapper.class))).thenAnswer(invocation -> {
            assertEquals("open-crm-api-key-hash-bootstrap", TenantSqlContext.currentBypassReason());
            return Collections.singletonList(key);
        });
        when(customerMapper.selectList(any(QueryWrapper.class))).thenAnswer(invocation -> {
            assertEquals(88L, TenantSqlContext.requireTenantId());
            return Collections.singletonList(new Customer(501L, 88L, "开放客户", 10L, null, "陈总"));
        });
        when(usageLogMapper.selectCount(any(QueryWrapper.class))).thenAnswer(invocation -> {
            assertEquals(88L, TenantSqlContext.requireTenantId());
            return 0L;
        });
        when(usageLogMapper.insert(any(ApiUsageLog.class))).thenAnswer(invocation -> {
            assertEquals(88L, TenantSqlContext.requireTenantId());
            return 1;
        });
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
                "[\"lead:write\"]", "active", 10L);
        when(apiKeyMapper.selectList(any(QueryWrapper.class))).thenReturn(Collections.singletonList(key));
        when(usageLogMapper.selectCount(any(QueryWrapper.class))).thenReturn(0L);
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
                "[\"customer:read\"]", "active", 10L);
        when(apiKeyMapper.selectList(any(QueryWrapper.class))).thenReturn(Collections.singletonList(key));
        when(usageLogMapper.selectCount(any(QueryWrapper.class))).thenReturn(60L);
        OpenCrmApiService service = new OpenCrmApiService(provider(apiKeyMapper), missingProvider(),
                missingProvider(), provider(usageLogMapper));

        IllegalStateException exception = assertThrows(IllegalStateException.class,
                () -> service.query("ak_read", "customer", Collections.emptyMap()));
        assertEquals("开放 API 调用过于频繁", exception.getMessage());
        ArgumentCaptor<QueryWrapper<ApiUsageLog>> captor = ArgumentCaptor.forClass(QueryWrapper.class);
        verify(usageLogMapper).selectCount(captor.capture());
        assertTrue(captor.getValue().getSqlSegment().contains("api_key_id"));
        assertTrue(captor.getValue().getSqlSegment().contains("created_at"));
    }

    /**
     * 验证窗口内达到阈值会限流，旧日志退出窗口后同一密钥可以自动恢复。
     */
    @Test
    @SuppressWarnings("unchecked")
    void shouldRecoverAfterUsageWindowExpires() {
        ApiKeyMapper apiKeyMapper = mock(ApiKeyMapper.class);
        CustomerMapper customerMapper = mock(CustomerMapper.class);
        ApiUsageLogMapper usageLogMapper = mock(ApiUsageLogMapper.class);
        ApiKey key = new ApiKey(1L, 88L, "读客户", OpenCrmApiService.hashKey("ak_window"),
                "[\"customer:read\"]", "active", 10L);
        when(apiKeyMapper.selectList(any(QueryWrapper.class))).thenReturn(Collections.singletonList(key));
        when(usageLogMapper.selectCount(any(QueryWrapper.class))).thenReturn(60L, 0L);
        when(customerMapper.selectList(any(QueryWrapper.class))).thenReturn(Collections.emptyList());
        OpenCrmApiService service = new OpenCrmApiService(provider(apiKeyMapper), provider(customerMapper),
                missingProvider(), provider(usageLogMapper));

        assertThrows(IllegalStateException.class,
                () -> service.query("ak_window", "customer", Collections.emptyMap()));
        assertEquals(Collections.emptyList(),
                service.query("ak_window", "customer", Collections.emptyMap()));
    }

    /**
     * 验证合法历史逗号格式会兼容读取并原地规范化，授权仍使用精确集合匹配。
     */
    @Test
    @SuppressWarnings("unchecked")
    void shouldMigrateLegacyScopeAndRejectMissingExactPermission() {
        ApiKeyMapper apiKeyMapper = mock(ApiKeyMapper.class);
        ApiKey key = new ApiKey(1L, 88L, "历史密钥", OpenCrmApiService.hashKey("ak_legacy"),
                "customer:read,lead:write", "active", 10L);
        when(apiKeyMapper.selectList(any(QueryWrapper.class))).thenReturn(Collections.singletonList(key));
        when(apiKeyMapper.update(any(), any(UpdateWrapper.class))).thenReturn(1);
        OpenCrmApiService service = new OpenCrmApiService(provider(apiKeyMapper), missingProvider(),
                missingProvider(), missingProvider());

        assertThrows(IllegalStateException.class,
                () -> service.create("ak_legacy", "customer", Collections.emptyMap()));
        verify(apiKeyMapper).update(any(), any(UpdateWrapper.class));
    }

    /**
     * 验证相似 scope 和非法星号不会被子字符串逻辑放大，并会停用历史异常密钥。
     */
    @Test
    @SuppressWarnings("unchecked")
    void shouldDisableInvalidHistoricalScope() {
        ApiKeyMapper apiKeyMapper = mock(ApiKeyMapper.class);
        ApiUsageLogMapper usageLogMapper = mock(ApiUsageLogMapper.class);
        ApiKey key = new ApiKey(1L, 88L, "异常密钥", OpenCrmApiService.hashKey("ak_invalid_scope"),
                "customer:read-extra,lead:*", "active", 10L);
        when(apiKeyMapper.selectList(any(QueryWrapper.class))).thenReturn(Collections.singletonList(key));
        when(apiKeyMapper.update(any(), any(UpdateWrapper.class))).thenReturn(1);
        OpenCrmApiService service = new OpenCrmApiService(provider(apiKeyMapper), missingProvider(),
                missingProvider(), provider(usageLogMapper));

        IllegalStateException exception = assertThrows(IllegalStateException.class,
                () -> service.query("ak_invalid_scope", "customer", Collections.emptyMap()));

        assertEquals("API Key 权限配置无效", exception.getMessage());
        verify(apiKeyMapper).update(any(), any(UpdateWrapper.class));
        verify(usageLogMapper).insert(any(ApiUsageLog.class));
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
                "[\"customer:read\"]", "active", 10L);
        when(apiKeyMapper.selectList(any(QueryWrapper.class))).thenReturn(Collections.singletonList(key));
        when(usageLogMapper.selectCount(any(QueryWrapper.class))).thenReturn(0L);
        OpenCrmApiService service = new OpenCrmApiService(provider(apiKeyMapper), missingProvider(),
                missingProvider(), provider(usageLogMapper));

        assertThrows(IllegalStateException.class,
                () -> service.create("ak_read", "lead", map("name", "开放线索", "source", "key=secret")));
        verify(usageLogMapper).insert(any(ApiUsageLog.class));
    }

    /**
     * 验证 active API Key 所属租户停用时读写均拒绝，并且不访问客户或线索数据。
     */
    @Test
    @SuppressWarnings("unchecked")
    void shouldRejectInactiveTenantBeforeOpenApiDataAccess() {
        ApiKeyMapper apiKeyMapper = mock(ApiKeyMapper.class);
        CustomerMapper customerMapper = mock(CustomerMapper.class);
        LeadMapper leadMapper = mock(LeadMapper.class);
        ExternalTenantStatusGuard tenantStatusGuard = mock(ExternalTenantStatusGuard.class);
        ApiKey key = new ApiKey(1L, 88L, "停用企业密钥", OpenCrmApiService.hashKey("ak_inactive"),
                "[\"customer:read\",\"lead:write\"]", "active", 10L);
        when(apiKeyMapper.selectList(any(QueryWrapper.class))).thenReturn(Collections.singletonList(key));
        org.mockito.Mockito.doThrow(new IllegalStateException("企业已停用，请联系平台运营"))
                .when(tenantStatusGuard).requireActive(88L);
        OpenCrmApiService service = new OpenCrmApiService(provider(apiKeyMapper), provider(customerMapper),
                provider(leadMapper), missingProvider(), new TenantSqlScopeExecutor(), tenantStatusGuard);

        assertThrows(IllegalStateException.class,
                () -> service.query("ak_inactive", "customer", Collections.emptyMap()));
        assertThrows(IllegalStateException.class,
                () -> service.create("ak_inactive", "lead", map("name", "线索", "source", "open_api")));

        verify(customerMapper, never()).selectList(any(QueryWrapper.class));
        verify(leadMapper, never()).insert(any(Lead.class));
        verify(apiKeyMapper, never()).updateById(any(ApiKey.class));
    }

    /**
     * 验证开放写入组件缺失时明确失败，禁止返回未落库的成功结果。
     */
    @Test
    @SuppressWarnings("unchecked")
    void shouldRejectLeadWriteWhenMapperUnavailable() {
        ApiKeyMapper apiKeyMapper = mock(ApiKeyMapper.class);
        ExternalTenantStatusGuard tenantStatusGuard = mock(ExternalTenantStatusGuard.class);
        ApiKey key = new ApiKey(1L, 88L, "写线索", OpenCrmApiService.hashKey("ak_write_missing"),
                "[\"lead:write\"]", "active", 10L);
        when(apiKeyMapper.selectList(any(QueryWrapper.class))).thenReturn(Collections.singletonList(key));
        OpenCrmApiService service = new OpenCrmApiService(provider(apiKeyMapper), missingProvider(),
                missingProvider(), missingProvider(), new TenantSqlScopeExecutor(), tenantStatusGuard);

        IllegalStateException error = assertThrows(IllegalStateException.class,
                () -> service.create("ak_write_missing", "lead",
                        map("name", "开放线索", "source", "open_api")));

        assertEquals("线索组件不可用", error.getMessage());
    }

    /**
     * 验证调用日志写入失败不会覆盖已经完成的开放查询结果。
     */
    @Test
    @SuppressWarnings("unchecked")
    void shouldKeepBusinessResultWhenUsageLogInsertFails() {
        ApiKeyMapper apiKeyMapper = mock(ApiKeyMapper.class);
        CustomerMapper customerMapper = mock(CustomerMapper.class);
        ApiUsageLogMapper usageLogMapper = mock(ApiUsageLogMapper.class);
        ApiKey key = new ApiKey(1L, 88L, "读客户", OpenCrmApiService.hashKey("ak_log_failure"),
                "[\"customer:read\"]", "active", 10L);
        when(apiKeyMapper.selectList(any(QueryWrapper.class))).thenReturn(Collections.singletonList(key));
        when(usageLogMapper.selectCount(any(QueryWrapper.class))).thenReturn(0L);
        when(customerMapper.selectList(any(QueryWrapper.class))).thenReturn(Collections.emptyList());
        when(usageLogMapper.insert(any(ApiUsageLog.class)))
                .thenThrow(new IllegalStateException("INSERT INTO integration_api_usage_log failed"));
        OpenCrmApiService service = new OpenCrmApiService(provider(apiKeyMapper), provider(customerMapper),
                missingProvider(), provider(usageLogMapper));

        assertEquals(Collections.emptyList(),
                service.query("ak_log_failure", "customer", Collections.emptyMap()));
    }

    /**
     * 验证底层查询异常不会把 SQL、连接信息或内部类路径返回给开放 API 调用方。
     */
    @Test
    @SuppressWarnings("unchecked")
    void shouldHidePersistenceDiagnosticsFromOpenApiCaller() {
        ApiKeyMapper apiKeyMapper = mock(ApiKeyMapper.class);
        CustomerMapper customerMapper = mock(CustomerMapper.class);
        ApiKey key = new ApiKey(1L, 88L, "读客户", OpenCrmApiService.hashKey("ak_sql_failure"),
                "[\"customer:read\"]", "active", 10L);
        when(apiKeyMapper.selectList(any(QueryWrapper.class))).thenReturn(Collections.singletonList(key));
        when(customerMapper.selectList(any(QueryWrapper.class)))
                .thenThrow(new IllegalStateException("SELECT * FROM crm_customer jdbc:mysql://internal"));
        OpenCrmApiService service = new OpenCrmApiService(provider(apiKeyMapper), provider(customerMapper),
                missingProvider(), missingProvider());

        IllegalStateException error = assertThrows(IllegalStateException.class,
                () -> service.query("ak_sql_failure", "customer", Collections.emptyMap()));

        assertEquals("开放 API 调用失败", error.getMessage());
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
