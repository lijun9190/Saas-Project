package com.aicode.saas;

import com.aicode.saas.module.audit.mapper.AuditLogMapper;
import com.aicode.saas.module.audit.model.AuditLog;
import com.aicode.saas.module.tenant.mapper.TenantMapper;
import com.aicode.saas.module.tenant.model.Tenant;
import com.aicode.saas.service.PlatformTenantLifecycleService;
import com.aicode.saas.service.RbacPermissionService;
import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.security.access.AccessDeniedException;

import java.util.Arrays;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * 平台租户生命周期服务测试，验证生命周期状态与交付状态、租户启停状态保持分离。
 */
class PlatformTenantLifecycleServiceTest {

    /**
     * 验证平台运营可变更内部生命周期状态，暂停状态只写审计不修改租户主表或触发商业动作。
     */
    @Test
    @SuppressWarnings("unchecked")
    void shouldChangeLifecycleStatusWithoutChangingTenantAccountOrDeliveryStatus() {
        TenantMapper tenantMapper = mock(TenantMapper.class);
        AuditLogMapper auditLogMapper = mock(AuditLogMapper.class);
        RbacPermissionService rbacPermissionService = mock(RbacPermissionService.class);
        Tenant tenant = new Tenant(88L, "敏感企业名");
        when(tenantMapper.selectById(88L)).thenReturn(tenant);
        when(auditLogMapper.selectOne(any(QueryWrapper.class))).thenReturn(lifecycleAudit(88L, "trial"));
        PlatformTenantLifecycleService service = lifecycleService(tenantMapper, auditLogMapper, rbacPermissionService);

        Map<String, Object> result = service.changeLifecycleStatus(2L, "platform", "platform_operator", 88L,
                map("lifecycleStatus", "suspended", "reason", "客户暂缓上线"));

        assertEquals(88L, result.get("tenantId"));
        assertEquals("tenant_lifecycle", result.get("statusDomain"));
        assertEquals("trial", result.get("previousLifecycleStatus"));
        assertEquals("suspended", result.get("lifecycleStatus"));
        assertEquals("客户暂缓上线", result.get("reason"));
        assertFalse(result.containsKey("deliveryStatus"));
        verify(rbacPermissionService).requirePermission("platform", "platform_operator", "platform.tenant.manage");
        verify(tenantMapper, never()).updateById(any(Tenant.class));

        ArgumentCaptor<AuditLog> auditCaptor = ArgumentCaptor.forClass(AuditLog.class);
        verify(auditLogMapper).insert(auditCaptor.capture());
        AuditLog audit = auditCaptor.getValue();
        assertEquals(88L, audit.getTenantId());
        assertEquals(2L, audit.getActorUserId());
        assertEquals("tenant.lifecycle_status_changed", audit.getAction());
        assertEquals("high", audit.getRiskLevel());
        assertEquals("tenant_lifecycle", audit.getObjectType());
        assertEquals(88L, audit.getObjectId());
        assertFalse(audit.getDetail().contains("deliveryStatus"));
        assertFalse(audit.getDetail().contains("支付"));
        assertFalse(audit.getDetail().contains("合同"));
        assertFalse(audit.getDetail().contains("发票"));
        assertFalse(audit.getDetail().contains("外部通知"));
        assertFalse(audit.getDetail().contains("敏感企业名"));
    }

    /**
     * 验证生命周期状态历史只返回生命周期字段、原因、操作者和时间。
     */
    @Test
    @SuppressWarnings("unchecked")
    void shouldListLifecycleStatusHistoryRows() {
        TenantMapper tenantMapper = mock(TenantMapper.class);
        AuditLogMapper auditLogMapper = mock(AuditLogMapper.class);
        RbacPermissionService rbacPermissionService = mock(RbacPermissionService.class);
        when(tenantMapper.selectById(88L)).thenReturn(new Tenant(88L, "敏感企业名"));
        when(auditLogMapper.selectList(any(QueryWrapper.class))).thenReturn(Arrays.asList(
                lifecycleAudit(88L, "trial", "formal", "试用完成", 2L),
                lifecycleAudit(88L, "formal", "expiry_reminder", "即将到期提醒", 3L)
        ));
        PlatformTenantLifecycleService service = lifecycleService(tenantMapper, auditLogMapper, rbacPermissionService);

        List<Map<String, Object>> rows = service.lifecycleStatusHistory("platform", "platform_operator", 88L);

        assertEquals(2, rows.size());
        assertEquals(88L, rows.get(0).get("tenantId"));
        assertEquals("trial", rows.get(0).get("fromStatus"));
        assertEquals("formal", rows.get(0).get("toStatus"));
        assertEquals("试用完成", rows.get(0).get("reason"));
        assertEquals(2L, rows.get(0).get("changedByUserId"));
        assertFalse(String.valueOf(rows).contains("deliveryStatus"));
        assertFalse(String.valueOf(rows).contains("contactEmail"));
        verify(rbacPermissionService).requirePermission("platform", "platform_operator", "platform.tenant.manage");
    }

    /**
     * 验证租户侧角色不能变更平台内部生命周期状态。
     */
    @Test
    void shouldRejectTenantScopeBeforeTouchingLifecycleData() {
        TenantMapper tenantMapper = mock(TenantMapper.class);
        AuditLogMapper auditLogMapper = mock(AuditLogMapper.class);
        RbacPermissionService rbacPermissionService = mock(RbacPermissionService.class);
        PlatformTenantLifecycleService service = lifecycleService(tenantMapper, auditLogMapper, rbacPermissionService);

        assertThrows(AccessDeniedException.class, () -> service.changeLifecycleStatus(2L, "tenant", "owner", 88L,
                map("lifecycleStatus", "formal", "reason", "租户侧误调用")));

        verify(tenantMapper, never()).selectById(any());
        verify(auditLogMapper, never()).insert(any(AuditLog.class));
        verify(rbacPermissionService, never()).requirePermission(any(), any(), any());
    }

    /**
     * 验证生命周期状态必须使用受控枚举和原因，避免复用交付状态 production 等字段。
     */
    @Test
    void shouldRejectUnsupportedLifecycleStatusAndBlankReason() {
        TenantMapper tenantMapper = mock(TenantMapper.class);
        AuditLogMapper auditLogMapper = mock(AuditLogMapper.class);
        RbacPermissionService rbacPermissionService = mock(RbacPermissionService.class);
        when(tenantMapper.selectById(88L)).thenReturn(new Tenant(88L, "敏感企业名"));
        PlatformTenantLifecycleService service = lifecycleService(tenantMapper, auditLogMapper, rbacPermissionService);

        assertThrows(IllegalArgumentException.class, () -> service.changeLifecycleStatus(2L, "platform",
                "platform_admin", 88L, map("lifecycleStatus", "production", "reason", "不能复用交付状态")));
        assertThrows(IllegalArgumentException.class, () -> service.changeLifecycleStatus(2L, "platform",
                "platform_admin", 88L, map("lifecycleStatus", "archived", "reason", "  ")));
    }

    /**
     * 创建生命周期服务测试实例。
     */
    private PlatformTenantLifecycleService lifecycleService(TenantMapper tenantMapper,
                                                            AuditLogMapper auditLogMapper,
                                                            RbacPermissionService rbacPermissionService) {
        return new PlatformTenantLifecycleService(provider(tenantMapper), provider(auditLogMapper),
                rbacPermissionService);
    }

    /**
     * 构造返回固定依赖的 Provider，用于隔离 Spring 注入行为。
     */
    @SuppressWarnings("unchecked")
    private <T> ObjectProvider<T> provider(T value) {
        ObjectProvider<T> provider = mock(ObjectProvider.class);
        when(provider.getIfAvailable()).thenReturn(value);
        return provider;
    }

    /**
     * 构造最近生命周期审计记录。
     */
    private AuditLog lifecycleAudit(Long tenantId, String toStatus) {
        return lifecycleAudit(tenantId, "unassigned", toStatus, "上一状态", 1L);
    }

    /**
     * 构造生命周期历史审计记录，详情格式与服务写入保持一致。
     */
    private AuditLog lifecycleAudit(Long tenantId, String fromStatus, String toStatus, String reason, Long actorUserId) {
        AuditLog audit = new AuditLog(null, tenantId, actorUserId, "tenant.lifecycle_status_changed",
                "statusDomain=tenant_lifecycle，tenantId=" + tenantId
                        + "，fromStatus=" + fromStatus
                        + "，toStatus=" + toStatus
                        + "，reason=" + reason
                        + "，internalOnly=true");
        audit.markObject("tenant_lifecycle", tenantId, "normal");
        return audit;
    }

    /**
     * 构造测试用 Map，保持请求体表达简洁稳定。
     */
    private Map<String, Object> map(Object... values) {
        Map<String, Object> data = new java.util.LinkedHashMap<>();
        for (int i = 0; i < values.length; i += 2) {
            data.put(String.valueOf(values[i]), values[i + 1]);
        }
        return data;
    }
}
