package com.aicode.saas;

import com.aicode.saas.module.audit.mapper.AuditLogMapper;
import com.aicode.saas.module.audit.model.AuditLog;
import com.aicode.saas.module.crm.mapper.TenantImportJobMapper;
import com.aicode.saas.module.crm.model.TenantImportJob;
import com.aicode.saas.module.rbac.mapper.RolePermissionMapper;
import com.aicode.saas.module.tenant.mapper.PilotReleaseReadinessSnapshotMapper;
import com.aicode.saas.module.tenant.mapper.PilotReleaseGateMapper;
import com.aicode.saas.module.tenant.mapper.PlatformTenantDeliveryStatusMapper;
import com.aicode.saas.module.tenant.mapper.TenantMapper;
import com.aicode.saas.module.tenant.model.PilotReleaseReadinessSnapshot;
import com.aicode.saas.module.tenant.model.PilotReleaseGate;
import com.aicode.saas.module.tenant.model.PlatformTenantDeliveryStatus;
import com.aicode.saas.module.tenant.model.Tenant;
import com.aicode.saas.service.PilotReleaseGateService;
import com.aicode.saas.service.PlatformOpsCapacityService;
import com.aicode.saas.service.PlatformOpsEventService;
import com.aicode.saas.service.PlatformSystemHealthService;
import com.aicode.saas.service.PlatformTenantDeliveryService;
import com.aicode.saas.service.RbacPermissionService;
import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.security.access.AccessDeniedException;

import java.time.LocalDateTime;
import java.util.ArrayList;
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
     * 验证发布前检查聚合会合并门禁、交付、导入、健康、安全、容量和权限摘要，并记录脱敏快照。
     */
    @Test
    @SuppressWarnings("unchecked")
    void shouldRefreshReleaseReadinessSnapshotWithBlockingWarningsAndSanitizedSummary() {
        TenantMapper tenantMapper = mock(TenantMapper.class);
        PilotReleaseGateMapper gateMapper = mock(PilotReleaseGateMapper.class);
        AuditLogMapper auditLogMapper = mock(AuditLogMapper.class);
        RbacPermissionService rbacPermissionService = mock(RbacPermissionService.class);
        PlatformTenantDeliveryStatusMapper deliveryStatusMapper = mock(PlatformTenantDeliveryStatusMapper.class);
        PilotReleaseReadinessSnapshotMapper snapshotMapper = mock(PilotReleaseReadinessSnapshotMapper.class);
        TenantImportJobMapper importJobMapper = mock(TenantImportJobMapper.class);
        RolePermissionMapper rolePermissionMapper = mock(RolePermissionMapper.class);
        PlatformTenantDeliveryService deliveryService = mock(PlatformTenantDeliveryService.class);
        PlatformSystemHealthService systemHealthService = mock(PlatformSystemHealthService.class);
        PlatformOpsEventService opsEventService = mock(PlatformOpsEventService.class);
        PlatformOpsCapacityService capacityService = mock(PlatformOpsCapacityService.class);
        when(tenantMapper.selectById(88L)).thenReturn(new Tenant(88L, "真实企业"));
        when(gateMapper.selectList(any(QueryWrapper.class))).thenReturn(gates(
                gate(1L, "tenant_initialization", "passed", null),
                gate(2L, "configuration_completion", "warning", null),
                gate(3L, "data_import", "blocked", "导入批次仍有失败数据"),
                gate(4L, "permission_assignment", "passed", null),
                gate(5L, "system_health", "passed", null),
                gate(6L, "security_ops", "passed", null),
                gate(7L, "backup_drill_record", "waived", null),
                gate(8L, "core_flow_validation", "passed", null)
        ));
        when(deliveryStatusMapper.selectOne(any(QueryWrapper.class))).thenReturn(
                new PlatformTenantDeliveryStatus(20L, 88L, "pending_training", "initialized",
                        "等待管理员培训", 2L));
        when(deliveryService.deliveryReadinessSummary("platform", "platform_operator", 88L))
                .thenReturn(map(
                        "initializationStatus", "success",
                        "configurationCompletionPercent", 80,
                        "administratorStatus", "active_logged_in",
                        "suggestions", Arrays.asList("补齐默认报表视图"),
                        "configValue", "password=secret"));
        when(importJobMapper.selectList(any(QueryWrapper.class))).thenReturn(Arrays.asList(
                new TenantImportJob(30L, 88L, "customer", "客户A.csv", 128L,
                        "digest", "import_success", null, "{\"created\":10}", 2L),
                new TenantImportJob(31L, 88L, "contact", "联系人.csv", 64L,
                        "digest", "import_failed", null, "{\"error\":\"jdbc:mysql://localhost\"}", 2L)
        ));
        when(systemHealthService.systemHealth()).thenReturn(map(
                "overallLevel", "异常",
                "items", Arrays.asList(
                        map("module", "database", "level", "异常",
                                "summary", "数据库连接异常", "errorSummary", "jdbc:mysql://localhost/saas_project"),
                        map("module", "local_storage", "level", "正常", "summary", "本地存储正常")
                )));
        when(opsEventService.eventSummaryRows("platform", "platform_operator")).thenReturn(Arrays.asList(
                map("tenantId", 88L, "module", "import", "severity", "critical",
                        "status", "pending", "eventCount", 2L, "occurrenceCount", 3L,
                        "suggestedAction", "优先处理高严重级别异常事件并跟进重复发生原因"),
                map("tenantId", 99L, "module", "other", "severity", "warning", "status", "pending",
                        "eventCount", 1L)
        ));
        when(capacityService.capacityRows("platform", "platform_operator")).thenReturn(Arrays.asList(
                map("tenantId", 88L, "capacityLevel", "attention",
                        "metricLevels", map("attachmentStorage", "normal", "opsEvent", "attention"),
                        "suggestedActions", Arrays.asList("处理未关闭异常事件并跟进原因收敛")),
                map("tenantId", 99L, "capacityLevel", "normal")
        ));
        when(rolePermissionMapper.selectCount(any(QueryWrapper.class))).thenReturn(2L);
        PilotReleaseGateService service = gateService(tenantMapper, gateMapper, auditLogMapper, rbacPermissionService,
                deliveryStatusMapper, snapshotMapper, importJobMapper, rolePermissionMapper, deliveryService,
                systemHealthService, opsEventService, capacityService);

        Map<String, Object> summary = service.refreshReleaseReadinessSnapshot(2L, "platform",
                "platform_operator", 88L);

        assertEquals(false, summary.get("canEnterPilot"));
        assertEquals("blocked", summary.get("readinessStatus"));
        assertEquals("pending_training", summary.get("deliveryStatus"));
        assertEquals(80, summary.get("configurationCompletionPercent"));
        assertEquals("success", summary.get("initializationStatus"));
        assertEquals("异常", summary.get("systemHealthLevel"));
        assertEquals("attention", summary.get("capacityLevel"));
        assertEquals(2L, summary.get("criticalOpsEventCount"));
        List<Map<String, Object>> blockingItems = (List<Map<String, Object>>) summary.get("blockingItems");
        assertTrue(blockingItems.stream().anyMatch(item -> "data_import".equals(item.get("item"))));
        assertTrue(blockingItems.stream().anyMatch(item -> "system_health".equals(item.get("item"))));
        assertTrue(blockingItems.stream().anyMatch(item -> "security_ops".equals(item.get("item"))));
        List<Map<String, Object>> warningItems = (List<Map<String, Object>>) summary.get("warningItems");
        assertTrue(warningItems.stream().anyMatch(item -> "configuration_completion".equals(item.get("item"))));
        assertTrue(warningItems.stream().anyMatch(item -> "permission_assignment".equals(item.get("item"))));
        assertTrue(warningItems.stream().anyMatch(item -> "capacity_limit".equals(item.get("item"))));
        assertTrue(((List<String>) summary.get("suggestedActions")).contains("处理阻塞门禁项后再进入试点"));

        String responseText = String.valueOf(summary);
        assertTrue(!responseText.contains("客户A"));
        assertTrue(!responseText.contains("jdbc:mysql"));
        assertTrue(!responseText.contains("password=secret"));
        assertTrue(!responseText.contains("configValue"));
        ArgumentCaptor<PilotReleaseReadinessSnapshot> snapshotCaptor =
                ArgumentCaptor.forClass(PilotReleaseReadinessSnapshot.class);
        verify(snapshotMapper).insert(snapshotCaptor.capture());
        PilotReleaseReadinessSnapshot snapshot = snapshotCaptor.getValue();
        assertEquals(88L, snapshot.getTenantId());
        assertEquals("blocked", snapshot.getReadinessStatus());
        assertEquals(3, snapshot.getBlockingCount());
        assertEquals(3, snapshot.getWarningCount());
        assertEquals(2L, snapshot.getRefreshedByUserId());
        assertTrue(!snapshot.getSummaryJson().contains("客户A"));
        assertTrue(!snapshot.getSummaryJson().contains("jdbc:mysql"));
        verify(auditLogMapper).insert(any(AuditLog.class));
        verify(rbacPermissionService).requirePermission("platform", "platform_operator", "platform.tenant.manage");
    }

    /**
     * 验证所有聚合信号正常时允许进入试点，且只读聚合不会写入快照。
     */
    @Test
    @SuppressWarnings("unchecked")
    void shouldReturnReadySummaryWithoutSnapshotWhenAllSignalsPass() {
        TenantMapper tenantMapper = mock(TenantMapper.class);
        PilotReleaseGateMapper gateMapper = mock(PilotReleaseGateMapper.class);
        AuditLogMapper auditLogMapper = mock(AuditLogMapper.class);
        RbacPermissionService rbacPermissionService = mock(RbacPermissionService.class);
        PlatformTenantDeliveryStatusMapper deliveryStatusMapper = mock(PlatformTenantDeliveryStatusMapper.class);
        PilotReleaseReadinessSnapshotMapper snapshotMapper = mock(PilotReleaseReadinessSnapshotMapper.class);
        TenantImportJobMapper importJobMapper = mock(TenantImportJobMapper.class);
        RolePermissionMapper rolePermissionMapper = mock(RolePermissionMapper.class);
        PlatformTenantDeliveryService deliveryService = mock(PlatformTenantDeliveryService.class);
        PlatformSystemHealthService systemHealthService = mock(PlatformSystemHealthService.class);
        PlatformOpsEventService opsEventService = mock(PlatformOpsEventService.class);
        PlatformOpsCapacityService capacityService = mock(PlatformOpsCapacityService.class);
        when(tenantMapper.selectById(88L)).thenReturn(new Tenant(88L, "真实企业"));
        when(gateMapper.selectList(any(QueryWrapper.class))).thenReturn(gates(
                gate(1L, "tenant_initialization", "passed", null),
                gate(2L, "configuration_completion", "passed", null),
                gate(3L, "data_import", "passed", null),
                gate(4L, "permission_assignment", "passed", null),
                gate(5L, "system_health", "passed", null),
                gate(6L, "security_ops", "passed", null),
                gate(7L, "backup_drill_record", "waived", null),
                gate(8L, "core_flow_validation", "passed", null)
        ));
        when(deliveryStatusMapper.selectOne(any(QueryWrapper.class))).thenReturn(
                new PlatformTenantDeliveryStatus(20L, 88L, "trial", "pending_training", "进入试点", 2L));
        when(deliveryService.deliveryReadinessSummary("platform", "platform_operator", 88L))
                .thenReturn(map("initializationStatus", "success",
                        "configurationCompletionPercent", 100,
                        "administratorStatus", "active_logged_in",
                        "suggestions", Collections.emptyList()));
        when(importJobMapper.selectList(any(QueryWrapper.class))).thenReturn(Arrays.asList(
                new TenantImportJob(30L, 88L, "customer", "客户.csv", 128L,
                        "digest", "import_success", null, "{\"created\":10}", 2L)
        ));
        when(systemHealthService.systemHealth()).thenReturn(map("overallLevel", "正常",
                "items", Collections.emptyList()));
        when(opsEventService.eventSummaryRows("platform", "platform_operator")).thenReturn(Collections.emptyList());
        when(capacityService.capacityRows("platform", "platform_operator")).thenReturn(Arrays.asList(
                map("tenantId", 88L, "capacityLevel", "normal",
                        "metricLevels", map("attachmentStorage", "normal"),
                        "suggestedActions", Collections.emptyList())
        ));
        when(rolePermissionMapper.selectCount(any(QueryWrapper.class))).thenReturn(3L);
        PilotReleaseGateService service = gateService(tenantMapper, gateMapper, auditLogMapper, rbacPermissionService,
                deliveryStatusMapper, snapshotMapper, importJobMapper, rolePermissionMapper, deliveryService,
                systemHealthService, opsEventService, capacityService);

        Map<String, Object> summary = service.releaseReadinessSummary("platform", "platform_operator", 88L);

        assertEquals(true, summary.get("canEnterPilot"));
        assertEquals("ready", summary.get("readinessStatus"));
        assertEquals(0, ((List<?>) summary.get("blockingItems")).size());
        assertEquals(0, ((List<?>) summary.get("warningItems")).size());
        assertTrue(((List<String>) summary.get("suggestedActions")).contains("可进入准商业试点"));
        verify(snapshotMapper, never()).insert(any(PilotReleaseReadinessSnapshot.class));
    }

    /**
     * 验证租户侧角色不能刷新发布前检查聚合，避免租户自行改写试点准入快照。
     */
    @Test
    void shouldRejectTenantScopeWhenRefreshingReleaseReadiness() {
        TenantMapper tenantMapper = mock(TenantMapper.class);
        PilotReleaseGateMapper gateMapper = mock(PilotReleaseGateMapper.class);
        AuditLogMapper auditLogMapper = mock(AuditLogMapper.class);
        RbacPermissionService rbacPermissionService = mock(RbacPermissionService.class);
        PilotReleaseReadinessSnapshotMapper snapshotMapper = mock(PilotReleaseReadinessSnapshotMapper.class);
        PilotReleaseGateService service = gateService(tenantMapper, gateMapper, auditLogMapper, rbacPermissionService,
                mock(PlatformTenantDeliveryStatusMapper.class), snapshotMapper, mock(TenantImportJobMapper.class),
                mock(RolePermissionMapper.class), mock(PlatformTenantDeliveryService.class),
                mock(PlatformSystemHealthService.class), mock(PlatformOpsEventService.class),
                mock(PlatformOpsCapacityService.class));

        assertThrows(AccessDeniedException.class,
                () -> service.refreshReleaseReadinessSnapshot(2L, "tenant", "tenant_admin", 88L));

        verify(tenantMapper, never()).selectById(any());
        verify(snapshotMapper, never()).insert(any(PilotReleaseReadinessSnapshot.class));
        verify(rbacPermissionService, never()).requirePermission(any(), any(), any());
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
     * 创建包含发布前检查聚合依赖的门禁服务测试实例。
     */
    private PilotReleaseGateService gateService(TenantMapper tenantMapper,
                                                PilotReleaseGateMapper gateMapper,
                                                AuditLogMapper auditLogMapper,
                                                RbacPermissionService rbacPermissionService,
                                                PlatformTenantDeliveryStatusMapper deliveryStatusMapper,
                                                PilotReleaseReadinessSnapshotMapper snapshotMapper,
                                                TenantImportJobMapper importJobMapper,
                                                RolePermissionMapper rolePermissionMapper,
                                                PlatformTenantDeliveryService deliveryService,
                                                PlatformSystemHealthService systemHealthService,
                                                PlatformOpsEventService opsEventService,
                                                PlatformOpsCapacityService capacityService) {
        return new PilotReleaseGateService(provider(tenantMapper), provider(gateMapper), provider(auditLogMapper),
                rbacPermissionService, provider(deliveryStatusMapper), provider(snapshotMapper),
                provider(importJobMapper), provider(rolePermissionMapper), provider(deliveryService),
                provider(systemHealthService), provider(opsEventService), provider(capacityService));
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

    /**
     * 构造指定状态的门禁项，便于测试发布前检查聚合。
     */
    private PilotReleaseGate gate(Long id, String gateItem, String status, String blockReason) {
        PilotReleaseGate gate = new PilotReleaseGate(id, 88L, gateItem);
        if ("waived".equals(status)) {
            gate.markWaived(2L, "试点内部豁免", 9L, LocalDateTime.now().plusDays(3), null);
        } else {
            gate.markStatus(status, 2L, blockReason, null);
        }
        return gate;
    }

    /**
     * 构造门禁列表，保留调用处顺序。
     */
    private List<PilotReleaseGate> gates(PilotReleaseGate... gates) {
        return new ArrayList<>(Arrays.asList(gates));
    }
}
