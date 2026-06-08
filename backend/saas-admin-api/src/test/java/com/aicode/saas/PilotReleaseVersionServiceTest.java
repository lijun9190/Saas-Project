package com.aicode.saas;

import com.aicode.saas.module.audit.mapper.AuditLogMapper;
import com.aicode.saas.module.audit.model.AuditLog;
import com.aicode.saas.module.tenant.mapper.PilotReleaseVersionMapper;
import com.aicode.saas.module.tenant.mapper.PilotTenantVersionHistoryMapper;
import com.aicode.saas.module.tenant.mapper.PilotTenantVersionStateMapper;
import com.aicode.saas.module.tenant.mapper.TenantMapper;
import com.aicode.saas.module.tenant.model.PilotReleaseVersion;
import com.aicode.saas.module.tenant.model.PilotTenantVersionHistory;
import com.aicode.saas.module.tenant.model.PilotTenantVersionState;
import com.aicode.saas.module.tenant.model.Tenant;
import com.aicode.saas.service.PilotReleaseVersionService;
import com.aicode.saas.service.RbacPermissionService;
import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.security.access.AccessDeniedException;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * 试点版本发布服务测试，验证版本记录、适用租户、当前版本和最近升级记录的租户隔离与安全校验。
 */
class PilotReleaseVersionServiceTest {

    /**
     * 验证平台发布版本时会保存发布记录，并同步更新每个适用租户的当前版本和升级历史。
     */
    @Test
    @SuppressWarnings("unchecked")
    void shouldCreateReleaseVersionAndUpdateApplicableTenantVersions() {
        TenantMapper tenantMapper = mock(TenantMapper.class);
        PilotReleaseVersionMapper versionMapper = mock(PilotReleaseVersionMapper.class);
        PilotTenantVersionStateMapper stateMapper = mock(PilotTenantVersionStateMapper.class);
        PilotTenantVersionHistoryMapper historyMapper = mock(PilotTenantVersionHistoryMapper.class);
        AuditLogMapper auditLogMapper = mock(AuditLogMapper.class);
        RbacPermissionService rbacPermissionService = mock(RbacPermissionService.class);
        when(tenantMapper.selectBatchIds(Arrays.asList(88L, 99L))).thenReturn(Arrays.asList(
                new Tenant(88L, "真实企业A"),
                new Tenant(99L, "真实企业B")
        ));
        PilotTenantVersionState existingState = new PilotTenantVersionState(7L, 88L, "1.1.0", 3L, 5L);
        existingState.upgradeTo("1.1.0", 3L, 5L);
        when(stateMapper.selectOne(any(QueryWrapper.class))).thenReturn(existingState).thenReturn(null);
        PilotReleaseVersionService service = versionService(tenantMapper, versionMapper, stateMapper,
                historyMapper, auditLogMapper, rbacPermissionService);

        Map<String, Object> row = service.createReleaseVersion(5L, "platform", "platform_operator", map(
                "versionNo", "1.2.0",
                "releaseDate", "2026-06-08",
                "changeSummary", "新增试点门禁聚合和版本追踪能力",
                "affectedModules", Arrays.asList("试点发布", "租户运营"),
                "rollbackInstruction", "按版本记录回退到 1.1.0 并复核门禁快照",
                "applicableTenantIds", Arrays.asList(88L, 99L)
        ));

        assertEquals("1.2.0", row.get("versionNo"));
        assertEquals(LocalDate.parse("2026-06-08"), row.get("releaseDate"));
        assertEquals(Arrays.asList(88L, 99L), row.get("applicableTenantIds"));
        ArgumentCaptor<PilotReleaseVersion> versionCaptor = ArgumentCaptor.forClass(PilotReleaseVersion.class);
        verify(versionMapper).insert(versionCaptor.capture());
        PilotReleaseVersion version = versionCaptor.getValue();
        assertEquals("1.2.0", version.getVersionNo());
        assertEquals("试点发布,租户运营", version.getAffectedModules());
        assertEquals("88,99", version.getApplicableTenantIds());
        assertEquals(5L, version.getReleasedByUserId());
        ArgumentCaptor<PilotTenantVersionState> stateCaptor =
                ArgumentCaptor.forClass(PilotTenantVersionState.class);
        verify(stateMapper).updateById(stateCaptor.capture());
        assertEquals("1.2.0", stateCaptor.getValue().getCurrentVersionNo());
        verify(stateMapper).insert(any(PilotTenantVersionState.class));
        ArgumentCaptor<PilotTenantVersionHistory> historyCaptor =
                ArgumentCaptor.forClass(PilotTenantVersionHistory.class);
        verify(historyMapper, org.mockito.Mockito.times(2)).insert(historyCaptor.capture());
        List<PilotTenantVersionHistory> histories = historyCaptor.getAllValues();
        assertEquals("1.1.0", histories.get(0).getPreviousVersionNo());
        assertEquals("1.2.0", histories.get(0).getVersionNo());
        assertEquals("1.2.0", histories.get(1).getVersionNo());
        verify(auditLogMapper).insert(any(AuditLog.class));
        verify(rbacPermissionService).requirePermission("platform", "platform_operator", "platform.tenant.manage");
    }

    /**
     * 验证版本号必须符合语义化数字格式，避免任意字符串污染试点版本记录。
     */
    @Test
    void shouldRejectInvalidVersionNoBeforeWritingRelease() {
        PilotReleaseVersionMapper versionMapper = mock(PilotReleaseVersionMapper.class);
        PilotReleaseVersionService service = versionService(mock(TenantMapper.class), versionMapper,
                mock(PilotTenantVersionStateMapper.class), mock(PilotTenantVersionHistoryMapper.class),
                mock(AuditLogMapper.class), mock(RbacPermissionService.class));

        assertThrows(IllegalArgumentException.class, () -> service.createReleaseVersion(5L, "platform",
                "platform_operator", map(
                        "versionNo", "release-candidate",
                        "releaseDate", "2026-06-08",
                        "changeSummary", "新增版本发布记录",
                        "affectedModules", Collections.singletonList("试点发布"),
                        "rollbackInstruction", "按上一版本回退",
                        "applicableTenantIds", Collections.singletonList(88L)
                )));

        verify(versionMapper, never()).insert(any(PilotReleaseVersion.class));
    }

    /**
     * 验证版本发布记录拒绝保存密码、Token、连接串或堆栈等敏感内容。
     */
    @Test
    void shouldRejectSensitiveReleaseText() {
        PilotReleaseVersionMapper versionMapper = mock(PilotReleaseVersionMapper.class);
        PilotReleaseVersionService service = versionService(mock(TenantMapper.class), versionMapper,
                mock(PilotTenantVersionStateMapper.class), mock(PilotTenantVersionHistoryMapper.class),
                mock(AuditLogMapper.class), mock(RbacPermissionService.class));

        assertThrows(IllegalArgumentException.class, () -> service.createReleaseVersion(5L, "platform",
                "platform_operator", map(
                        "versionNo", "1.2.1",
                        "releaseDate", "2026-06-08",
                        "changeSummary", "修复 jdbc:mysql://localhost/saas_project 连接异常",
                        "affectedModules", Collections.singletonList("试点发布"),
                        "rollbackInstruction", "NullPointerException at com.aicode.saas.Service:42",
                        "applicableTenantIds", Collections.singletonList(88L)
                )));

        verify(versionMapper, never()).insert(any(PilotReleaseVersion.class));
    }

    /**
     * 验证租户版本摘要只返回当前版本和最近升级记录，不暴露发布说明中的敏感明细。
     */
    @Test
    void shouldReturnTenantCurrentVersionAndRecentUpgradeHistory() {
        TenantMapper tenantMapper = mock(TenantMapper.class);
        PilotReleaseVersionMapper versionMapper = mock(PilotReleaseVersionMapper.class);
        PilotTenantVersionStateMapper stateMapper = mock(PilotTenantVersionStateMapper.class);
        PilotTenantVersionHistoryMapper historyMapper = mock(PilotTenantVersionHistoryMapper.class);
        RbacPermissionService rbacPermissionService = mock(RbacPermissionService.class);
        when(tenantMapper.selectById(88L)).thenReturn(new Tenant(88L, "真实企业A"));
        PilotTenantVersionState state = new PilotTenantVersionState(8L, 88L, "1.2.0", 10L, 5L);
        when(stateMapper.selectOne(any(QueryWrapper.class))).thenReturn(state);
        PilotTenantVersionHistory history = new PilotTenantVersionHistory(20L, 88L, 10L,
                "1.1.0", "1.2.0", 5L);
        when(historyMapper.selectList(any(QueryWrapper.class))).thenReturn(Collections.singletonList(history));
        when(versionMapper.selectById(10L)).thenReturn(new PilotReleaseVersion(10L, "1.2.0",
                LocalDate.parse("2026-06-08"), "新增试点版本追踪", "试点发布",
                "按 1.1.0 回退并复核门禁", 5L, "88"));
        PilotReleaseVersionService service = versionService(tenantMapper, versionMapper, stateMapper,
                historyMapper, mock(AuditLogMapper.class), rbacPermissionService);

        Map<String, Object> summary = service.tenantVersionSummary("platform", "platform_operator", 88L);

        assertEquals("1.2.0", summary.get("currentVersionNo"));
        assertEquals(10L, summary.get("lastReleaseVersionId"));
        List<Map<String, Object>> recentUpgrades = (List<Map<String, Object>>) summary.get("recentUpgrades");
        assertEquals(1, recentUpgrades.size());
        assertEquals("1.1.0", recentUpgrades.get(0).get("previousVersionNo"));
        assertEquals("1.2.0", recentUpgrades.get(0).get("versionNo"));
        assertEquals("新增试点版本追踪", recentUpgrades.get(0).get("changeSummary"));
        assertTrue(!String.valueOf(summary).contains("jdbc:mysql"));
        verify(rbacPermissionService).requirePermission("platform", "platform_operator", "platform.tenant.manage");
    }

    /**
     * 验证租户侧角色不能创建或查询平台试点版本记录，防止越权读取其他租户版本状态。
     */
    @Test
    void shouldRejectTenantScopeBeforeTouchingVersionData() {
        PilotReleaseVersionMapper versionMapper = mock(PilotReleaseVersionMapper.class);
        PilotReleaseVersionService service = versionService(mock(TenantMapper.class), versionMapper,
                mock(PilotTenantVersionStateMapper.class), mock(PilotTenantVersionHistoryMapper.class),
                mock(AuditLogMapper.class), mock(RbacPermissionService.class));

        assertThrows(AccessDeniedException.class, () -> service.tenantVersionSummary("tenant",
                "tenant_admin", 88L));

        verify(versionMapper, never()).selectById(any());
    }

    /**
     * 创建试点版本发布服务测试实例，注入可控 Mapper 和平台权限服务。
     */
    private PilotReleaseVersionService versionService(TenantMapper tenantMapper,
                                                      PilotReleaseVersionMapper versionMapper,
                                                      PilotTenantVersionStateMapper stateMapper,
                                                      PilotTenantVersionHistoryMapper historyMapper,
                                                      AuditLogMapper auditLogMapper,
                                                      RbacPermissionService rbacPermissionService) {
        return new PilotReleaseVersionService(provider(tenantMapper), provider(versionMapper), provider(stateMapper),
                provider(historyMapper), provider(auditLogMapper), rbacPermissionService);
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
