package com.aicode.saas;

import com.aicode.saas.module.audit.mapper.AuditLogMapper;
import com.aicode.saas.module.audit.model.AuditLog;
import com.aicode.saas.service.support.PlatformAuditWriter;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.beans.factory.ObjectProvider;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * 平台审计写入组件测试，验证平台操作统一写入不绑定租户的审计记录。
 */
class PlatformAuditWriterTest {

    /**
     * 验证存在审计 Mapper 时写入平台级审计，并保留平台操作者和动作详情。
     */
    @Test
    @SuppressWarnings("unchecked")
    void shouldWritePlatformAuditWithoutTenantId() {
        AuditLogMapper auditLogMapper = mock(AuditLogMapper.class);
        ObjectProvider<AuditLogMapper> auditLogMapperProvider = mock(ObjectProvider.class);
        when(auditLogMapperProvider.getIfAvailable()).thenReturn(auditLogMapper);
        PlatformAuditWriter writer = new PlatformAuditWriter(auditLogMapperProvider);

        writer.write(2L, "platform.metrics_viewed", "平台查看指标");

        ArgumentCaptor<AuditLog> auditLogCaptor = ArgumentCaptor.forClass(AuditLog.class);
        verify(auditLogMapper).insert(auditLogCaptor.capture());
        AuditLog auditLog = auditLogCaptor.getValue();
        assertEquals(null, auditLog.getTenantId());
        assertEquals(2L, auditLog.getActorUserId());
        assertEquals("platform.metrics_viewed", auditLog.getAction());
        assertEquals("平台查看指标", auditLog.getDetail());
    }

    /**
     * 验证高风险平台动作写入结构化对象字段和风险等级，并在写入前脱敏联系方式。
     */
    @Test
    @SuppressWarnings("unchecked")
    void shouldWriteStructuredHighRiskAuditWithSanitizedDetail() {
        AuditLogMapper auditLogMapper = mock(AuditLogMapper.class);
        ObjectProvider<AuditLogMapper> auditLogMapperProvider = mock(ObjectProvider.class);
        when(auditLogMapperProvider.getIfAvailable()).thenReturn(auditLogMapper);
        PlatformAuditWriter writer = new PlatformAuditWriter(auditLogMapperProvider);

        writer.writeHighRisk(2L, "customer.merged", "customer", 501L,
                "合并客户，手机号=13812345678，邮箱=contact@example.com");

        ArgumentCaptor<AuditLog> auditLogCaptor = ArgumentCaptor.forClass(AuditLog.class);
        verify(auditLogMapper).insert(auditLogCaptor.capture());
        AuditLog auditLog = auditLogCaptor.getValue();
        assertEquals("customer", auditLog.getObjectType());
        assertEquals(501L, auditLog.getObjectId());
        assertEquals("high", auditLog.getRiskLevel());
        assertEquals("合并客户，手机号=138****5678，邮箱=co***@example.com", auditLog.getDetail());
    }

    /**
     * 验证无审计 Mapper 的演示或单测场景不会阻断业务主流程。
     */
    @Test
    @SuppressWarnings("unchecked")
    void shouldSkipWhenAuditMapperMissing() {
        ObjectProvider<AuditLogMapper> auditLogMapperProvider = mock(ObjectProvider.class);
        when(auditLogMapperProvider.getIfAvailable()).thenReturn(null);
        PlatformAuditWriter writer = new PlatformAuditWriter(auditLogMapperProvider);

        writer.write(2L, "platform.metrics_viewed", "平台查看指标");

        AuditLogMapper auditLogMapper = mock(AuditLogMapper.class);
        verify(auditLogMapper, never()).insert(org.mockito.ArgumentMatchers.any(AuditLog.class));
    }
}
