package com.aicode.saas;

import com.aicode.saas.module.audit.mapper.AuditLogMapper;
import com.aicode.saas.module.audit.model.AuditLog;
import com.aicode.saas.service.TenantConfigAuditService;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.beans.factory.ObjectProvider;

import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * 租户配置审计服务测试，验证配置变更留痕时不会泄露敏感配置或凭据。
 */
class TenantConfigAuditServiceTest {

    /**
     * 验证审计详情记录分类、键、来源和影响范围，但会脱敏密码、密钥和 token 类配置值。
     */
    @Test
    @SuppressWarnings("unchecked")
    void shouldWriteSanitizedTenantConfigAuditDetail() {
        AuditLogMapper auditLogMapper = mock(AuditLogMapper.class);
        TenantConfigAuditService service = new TenantConfigAuditService(provider(auditLogMapper));

        service.writeConfigAudit(88L, 20L, "tenant_config.updated", "integration",
                "api_token", "old-secret-token", "new-secret-token",
                "租户覆盖", "影响后续 API 调用");

        ArgumentCaptor<AuditLog> captor = ArgumentCaptor.forClass(AuditLog.class);
        verify(auditLogMapper).insert(captor.capture());
        AuditLog audit = captor.getValue();
        assertEquals(88L, audit.getTenantId());
        assertEquals("tenant_config.updated", audit.getAction());
        assertEquals("tenant_config", audit.getObjectType());
        assertEquals("high", audit.getRiskLevel());
        assertFalse(audit.getDetail().contains("old-secret-token"));
        assertFalse(audit.getDetail().contains("new-secret-token"));
        assertFalse(audit.getDetail().toLowerCase().contains("token"));
        assertFalse(audit.getDetail().toLowerCase().contains("secret"));
        assertFalse(audit.getDetail().contains("api_token"));
    }

    @SuppressWarnings("unchecked")
    private <T> ObjectProvider<T> provider(T value) {
        ObjectProvider<T> provider = mock(ObjectProvider.class);
        when(provider.getIfAvailable()).thenReturn(value);
        return provider;
    }
}
