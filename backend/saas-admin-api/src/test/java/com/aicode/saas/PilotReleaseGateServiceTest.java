package com.aicode.saas;

import com.aicode.saas.module.audit.mapper.AuditLogMapper;
import com.aicode.saas.module.audit.model.AuditLog;
import com.aicode.saas.module.tenant.mapper.PilotReleaseGateMapper;
import com.aicode.saas.module.tenant.mapper.TenantMapper;
import com.aicode.saas.module.tenant.model.PilotReleaseGate;
import com.aicode.saas.module.tenant.model.Tenant;
import com.aicode.saas.service.PilotReleaseGateService;
import com.aicode.saas.service.RbacPermissionService;
import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.security.access.AccessDeniedException;

import java.time.LocalDateTime;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * 试点发布门禁服务测试，验证准商业试点准入项、状态流转、豁免和平台权限边界。
 */
class PilotReleaseGateServiceTest {

    /**
     * 验证首次初始化会为租户补齐全部八类门禁项，并按租户编号写入独立记录。
     */
    @Test
    @SuppressWarnings("unchecked")
    void shouldInitializeDefaultGateItemsForTenantWithUncheckedStatus() {
        TenantMapper tenantMapper = mock(TenantMapper.class);
        PilotReleaseGateMapper gateMapper = mock(PilotReleaseGateMapper.class);
        AuditLogMapper auditLogMapper = mock(AuditLogMapper.class);
        RbacPermissionService rbacPermissionService = mock(RbacPermissionService.class);
        when(tenantMapper.selectById(88L)).thenReturn(new Tenant(88L, "真实企业"));
        when(gateMapper.selectList(any(QueryWrapper.class))).thenReturn(Collections.emptyList());
        PilotReleaseGateService service = gateService(tenantMapper, gateMapper, auditLogMapper, rbacPermissionService);

        List<Map<String, Object>> rows = service.ensureGateChecklist(2L, "platform", "platform_operator", 88L);

        assertEquals(8, rows.size());
        assertEquals("tenant_initialization", rows.get(0).get("gateItem"));
        assertEquals("core_flow_validation", rows.get(7).get("gateItem"));
        assertEquals("unchecked", rows.get(0).get("status"));
        verify(rbacPermissionService).requirePermission("platform", "platform_operator", "platform.tenant.manage");
        ArgumentCaptor<PilotReleaseGate> gateCaptor = ArgumentCaptor.forClass(PilotReleaseGate.class);
        verify(gateMapper, org.mockito.Mockito.times(8)).insert(gateCaptor.capture());
        List<PilotReleaseGate> inserted = gateCaptor.getAllValues();
        assertEquals(Arrays.asList(
                "tenant_initialization",
                "configuration_completion",
                "data_import",
                "permission_assignment",
                "system_health",
                "security_ops",
                "backup_drill_record",
                "core_flow_validation"
        ), inserted.stream().map(PilotReleaseGate::getGateItem).collect(java.util.stream.Collectors.toList()));
        for (PilotReleaseGate gate : inserted) {
            assertEquals(88L, gate.getTenantId());
            assertEquals("unchecked", gate.getStatus());
            assertNull(gate.getCheckedByUserId());
            assertNull(gate.getCheckedAt());
        }
        verify(auditLogMapper).insert(any(AuditLog.class));
    }

    /**
     * 验证平台运营更新门禁状态时会记录检查人、检查时间、备注并写入平台审计。
     */
    @Test
    void shouldUpdateGateStatusAndWriteAudit() {
        TenantMapper tenantMapper = mock(TenantMapper.class);
        PilotReleaseGateMapper gateMapper = mock(PilotReleaseGateMapper.class);
        AuditLogMapper auditLogMapper = mock(AuditLogMapper.class);
        RbacPermissionService rbacPermissionService = mock(RbacPermissionService.class);
        PilotReleaseGate existing = new PilotReleaseGate(10L, 88L, "data_import");
        when(tenantMapper.selectById(88L)).thenReturn(new Tenant(88L, "真实企业"));
        when(gateMapper.selectById(10L)).thenReturn(existing);
        PilotReleaseGateService service = gateService(tenantMapper, gateMapper, auditLogMapper, rbacPermissionService);

        Map<String, Object> row = service.updateGateStatus(2L, "platform", "platform_operator", 88L, 10L,
                map("status", "passed", "passRemark", "导入批次已回滚演练并核对错误报告"));

        assertEquals(88L, row.get("tenantId"));
        assertEquals("data_import", row.get("gateItem"));
        assertEquals("passed", row.get("status"));
        assertEquals(2L, existing.getCheckedByUserId());
        assertNotNull(existing.getCheckedAt());
        assertEquals("导入批次已回滚演练并核对错误报告", existing.getPassRemark());
        assertNull(existing.getBlockReason());
        verify(gateMapper).updateById(existing);
        ArgumentCaptor<AuditLog> auditCaptor = ArgumentCaptor.forClass(AuditLog.class);
        verify(auditLogMapper).insert(auditCaptor.capture());
        assertEquals("pilot_release_gate.status_changed", auditCaptor.getValue().getAction());
        assertTrue(auditCaptor.getValue().getDetail().contains("data_import"));
    }

    /**
     * 验证阻塞状态必须填写阻塞原因，防止试点准入判断缺少可执行的处理依据。
     */
    @Test
    void shouldRequireBlockReasonWhenGateIsBlocked() {
        TenantMapper tenantMapper = mock(TenantMapper.class);
        PilotReleaseGateMapper gateMapper = mock(PilotReleaseGateMapper.class);
        AuditLogMapper auditLogMapper = mock(AuditLogMapper.class);
        RbacPermissionService rbacPermissionService = mock(RbacPermissionService.class);
        when(tenantMapper.selectById(88L)).thenReturn(new Tenant(88L, "真实企业"));
        when(gateMapper.selectById(11L)).thenReturn(new PilotReleaseGate(11L, 88L, "system_health"));
        PilotReleaseGateService service = gateService(tenantMapper, gateMapper, auditLogMapper, rbacPermissionService);

        assertThrows(IllegalArgumentException.class, () -> service.updateGateStatus(2L, "platform",
                "platform_operator", 88L, 11L, map("status", "blocked", "blockReason", "  ")));

        verify(gateMapper, never()).updateById(any(PilotReleaseGate.class));
    }

    /**
     * 验证豁免状态必须填写原因、审批人和有效期，并保存到门禁记录。
     */
    @Test
    void shouldRequireAndPersistWaiverFields() {
        TenantMapper tenantMapper = mock(TenantMapper.class);
        PilotReleaseGateMapper gateMapper = mock(PilotReleaseGateMapper.class);
        AuditLogMapper auditLogMapper = mock(AuditLogMapper.class);
        RbacPermissionService rbacPermissionService = mock(RbacPermissionService.class);
        PilotReleaseGate existing = new PilotReleaseGate(12L, 88L, "backup_drill_record");
        LocalDateTime validUntil = LocalDateTime.now().plusDays(7);
        when(tenantMapper.selectById(88L)).thenReturn(new Tenant(88L, "真实企业"));
        when(gateMapper.selectById(12L)).thenReturn(existing);
        PilotReleaseGateService service = gateService(tenantMapper, gateMapper, auditLogMapper, rbacPermissionService);

        assertThrows(IllegalArgumentException.class, () -> service.updateGateStatus(2L, "platform",
                "platform_operator", 88L, 12L, map("status", "waived", "waiverReason", "演练窗口顺延")));

        Map<String, Object> row = service.updateGateStatus(2L, "platform", "platform_operator", 88L, 12L,
                map("status", "waived",
                        "waiverReason", "备份演练窗口顺延，已预约下周执行",
                        "waiverApprovedByUserId", 9L,
                        "waiverValidUntil", validUntil.toString(),
                        "passRemark", "只允许试点内部准入豁免"));

        assertEquals("waived", row.get("status"));
        assertEquals("备份演练窗口顺延，已预约下周执行", existing.getWaiverReason());
        assertEquals(9L, existing.getWaiverApprovedByUserId());
        assertEquals(validUntil, existing.getWaiverValidUntil());
        assertEquals("只允许试点内部准入豁免", existing.getPassRemark());
        verify(gateMapper).updateById(existing);
    }

    /**
     * 验证门禁记录必须归属当前租户，不能用其他租户的门禁编号完成越权状态流转。
     */
    @Test
    void shouldRejectCrossTenantGateUpdate() {
        TenantMapper tenantMapper = mock(TenantMapper.class);
        PilotReleaseGateMapper gateMapper = mock(PilotReleaseGateMapper.class);
        AuditLogMapper auditLogMapper = mock(AuditLogMapper.class);
        RbacPermissionService rbacPermissionService = mock(RbacPermissionService.class);
        when(tenantMapper.selectById(88L)).thenReturn(new Tenant(88L, "真实企业"));
        when(gateMapper.selectById(13L)).thenReturn(new PilotReleaseGate(13L, 99L, "security_ops"));
        PilotReleaseGateService service = gateService(tenantMapper, gateMapper, auditLogMapper, rbacPermissionService);

        assertThrows(AccessDeniedException.class, () -> service.updateGateStatus(2L, "platform",
                "platform_operator", 88L, 13L, map("status", "warning", "passRemark", "租户越权测试")));

        verify(gateMapper, never()).updateById(any(PilotReleaseGate.class));
        verify(auditLogMapper, never()).insert(any(AuditLog.class));
    }

    /**
     * 验证租户侧角色不能访问平台发布门禁能力，避免试点准入被租户自行放行。
     */
    @Test
    void shouldRejectTenantScopeBeforeTouchingGateData() {
        TenantMapper tenantMapper = mock(TenantMapper.class);
        PilotReleaseGateMapper gateMapper = mock(PilotReleaseGateMapper.class);
        AuditLogMapper auditLogMapper = mock(AuditLogMapper.class);
        RbacPermissionService rbacPermissionService = mock(RbacPermissionService.class);
        PilotReleaseGateService service = gateService(tenantMapper, gateMapper, auditLogMapper, rbacPermissionService);

        assertThrows(AccessDeniedException.class, () -> service.ensureGateChecklist(2L, "tenant", "owner", 88L));

        verify(tenantMapper, never()).selectById(any());
        verify(rbacPermissionService, never()).requirePermission(any(), any(), any());
        verify(gateMapper, never()).selectList(any(QueryWrapper.class));
    }

    /**
     * 创建试点发布门禁服务测试实例，统一注入可控 Mapper 和权限服务。
     */
    private PilotReleaseGateService gateService(TenantMapper tenantMapper,
                                                PilotReleaseGateMapper gateMapper,
                                                AuditLogMapper auditLogMapper,
                                                RbacPermissionService rbacPermissionService) {
        return new PilotReleaseGateService(provider(tenantMapper), provider(gateMapper),
                provider(auditLogMapper), rbacPermissionService);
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
