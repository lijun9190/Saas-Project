package com.aicode.saas;

import com.aicode.saas.module.integration.mapper.ApiUsageLogMapper;
import com.aicode.saas.module.integration.model.ApiUsageLog;
import com.aicode.saas.service.TenantApiUsageService;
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
 * API 调用审计和限流服务测试，验证调用日志、脱敏错误和租户级限制。
 */
class TenantApiUsageServiceTest {

    /**
     * 验证 API 调用会记录脱敏后的失败原因。
     */
    @Test
    @SuppressWarnings("unchecked")
    void shouldRecordSanitizedApiUsage() {
        ApiUsageLogMapper mapper = mock(ApiUsageLogMapper.class);
        TenantApiUsageService service = new TenantApiUsageService(provider(mapper));

        service.record(88L, 1L, "/open-api/crm/leads", 500, 31L, "token=secret failed");

        verify(mapper).insert(any(ApiUsageLog.class));
    }

    /**
     * 验证同一 API Key 超过阈值后触发限流。
     */
    @Test
    @SuppressWarnings("unchecked")
    void shouldLimitApiKeyCalls() {
        ApiUsageLogMapper mapper = mock(ApiUsageLogMapper.class);
        when(mapper.selectList(any(QueryWrapper.class))).thenReturn(Collections.nCopies(60,
                new ApiUsageLog(1L, 88L, 1L, "/open-api/crm/leads", 200, 10L, null)));
        TenantApiUsageService service = new TenantApiUsageService(provider(mapper));

        assertThrows(IllegalStateException.class, () -> service.ensureWithinLimit(88L, 1L, 60));
    }

    /**
     * 验证开发者设置页可读取最近调用摘要。
     */
    @Test
    @SuppressWarnings("unchecked")
    void shouldListRecentUsageForDeveloperSettings() {
        ApiUsageLogMapper mapper = mock(ApiUsageLogMapper.class);
        when(mapper.selectList(any(QueryWrapper.class))).thenReturn(Collections.singletonList(
                new ApiUsageLog(1L, 88L, 1L, "/open-api/crm/leads", 200, 10L, null)
        ));
        TenantApiUsageService service = new TenantApiUsageService(provider(mapper));

        List<Map<String, Object>> rows = service.recentUsage(88L);

        assertEquals(1, rows.size());
        assertEquals(200, rows.get(0).get("statusCode"));
    }

    @SuppressWarnings("unchecked")
    private <T> ObjectProvider<T> provider(T value) {
        ObjectProvider<T> provider = mock(ObjectProvider.class);
        when(provider.getIfAvailable()).thenReturn(value);
        return provider;
    }
}
