package com.aicode.saas;

import com.aicode.saas.module.audit.mapper.AuditLogMapper;
import com.aicode.saas.module.audit.model.AuditLog;
import com.aicode.saas.module.tenant.mapper.PilotIssueMapper;
import com.aicode.saas.module.tenant.mapper.PilotRegressionChecklistItemMapper;
import com.aicode.saas.module.tenant.mapper.TenantMapper;
import com.aicode.saas.module.tenant.model.PilotIssue;
import com.aicode.saas.module.tenant.model.PilotRegressionChecklistItem;
import com.aicode.saas.module.tenant.model.Tenant;
import com.aicode.saas.service.PilotRegressionChecklistService;
import com.aicode.saas.service.RbacPermissionService;
import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.security.access.AccessDeniedException;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * 试点发布回归清单服务测试，验证清单按版本和租户保存并能关联失败问题。
 */
class PilotRegressionChecklistServiceTest {

    /**
     * 验证初始化回归清单会创建固定范围的待检查项，并按租户和版本保存。
     */
    @Test
    void shouldInitializeRegressionChecklistForTenantVersion() {
        TenantMapper tenantMapper = mock(TenantMapper.class);
        PilotRegressionChecklistItemMapper checklistMapper = mock(PilotRegressionChecklistItemMapper.class);
        AuditLogMapper auditLogMapper = mock(AuditLogMapper.class);
        RbacPermissionService rbacPermissionService = mock(RbacPermissionService.class);
        when(tenantMapper.selectById(88L)).thenReturn(new Tenant(88L, "真实企业"));
        when(checklistMapper.selectOne(any(QueryWrapper.class))).thenReturn(null);
        PilotRegressionChecklistService service = checklistService(tenantMapper, checklistMapper,
                mock(PilotIssueMapper.class), auditLogMapper, rbacPermissionService);

        List<Map<String, Object>> rows = service.initializeChecklist(7L, "platform", "platform_operator",
                88L, "1.2.0");

        assertEquals(12, rows.size());
        assertEquals("login", rows.get(0).get("checklistItem"));
        assertEquals("pending", rows.get(0).get("status"));
        assertEquals("1.2.0", rows.get(0).get("versionNo"));
        assertEquals(88L, rows.get(0).get("tenantId"));
        ArgumentCaptor<PilotRegressionChecklistItem> captor =
                ArgumentCaptor.forClass(PilotRegressionChecklistItem.class);
        verify(checklistMapper, org.mockito.Mockito.times(12)).insert(captor.capture());
        assertTrue(captor.getAllValues().stream().anyMatch(item -> "import_rollback".equals(item.getChecklistItem())));
        verify(auditLogMapper).insert(any(AuditLog.class));
        verify(rbacPermissionService).requirePermission("platform", "platform_operator", "platform.tenant.manage");
    }

    /**
     * 验证失败清单项必须关联同租户问题，并保存状态、备注和检查人。
     */
    @Test
    void shouldUpdateFailedChecklistItemWithSameTenantIssue() {
        TenantMapper tenantMapper = mock(TenantMapper.class);
        PilotRegressionChecklistItemMapper checklistMapper = mock(PilotRegressionChecklistItemMapper.class);
        PilotIssueMapper issueMapper = mock(PilotIssueMapper.class);
        AuditLogMapper auditLogMapper = mock(AuditLogMapper.class);
        RbacPermissionService rbacPermissionService = mock(RbacPermissionService.class);
        when(tenantMapper.selectById(88L)).thenReturn(new Tenant(88L, "真实企业"));
        PilotRegressionChecklistItem item = new PilotRegressionChecklistItem(null, 88L, "1.2.0",
                "report_export", "报表导出");
        when(checklistMapper.selectById(30L)).thenReturn(item);
        PilotIssue issue = new PilotIssue(20L, 88L, 7L, "platform_ops", "bug",
                "high", "critical", "processing", "导出失败", "导出失败", "report");
        when(issueMapper.selectById(20L)).thenReturn(issue);
        PilotRegressionChecklistService service = checklistService(tenantMapper, checklistMapper,
                issueMapper, auditLogMapper, rbacPermissionService);

        Map<String, Object> result = service.updateChecklistItem(7L, "platform", "platform_operator",
                88L, 30L, row("status", "failed", "remark", "导出按钮异常", "issueId", 20L));

        assertEquals("failed", result.get("status"));
        assertEquals(20L, result.get("linkedIssueId"));
        ArgumentCaptor<PilotRegressionChecklistItem> captor =
                ArgumentCaptor.forClass(PilotRegressionChecklistItem.class);
        verify(checklistMapper).updateById(captor.capture());
        assertEquals("failed", captor.getValue().getStatus());
        assertEquals("导出按钮异常", captor.getValue().getRemark());
        assertEquals(20L, captor.getValue().getLinkedIssueId());
        verify(auditLogMapper).insert(any(AuditLog.class));
    }

    /**
     * 验证失败状态缺少问题关联时拒绝保存，避免回归失败项无法追踪。
     */
    @Test
    void shouldRejectFailedChecklistItemWithoutIssueLink() {
        TenantMapper tenantMapper = mock(TenantMapper.class);
        PilotRegressionChecklistItemMapper checklistMapper = mock(PilotRegressionChecklistItemMapper.class);
        RbacPermissionService rbacPermissionService = mock(RbacPermissionService.class);
        when(tenantMapper.selectById(88L)).thenReturn(new Tenant(88L, "真实企业"));
        when(checklistMapper.selectById(30L)).thenReturn(new PilotRegressionChecklistItem(null, 88L,
                "1.2.0", "login", "登录"));
        PilotRegressionChecklistService service = checklistService(tenantMapper, checklistMapper,
                mock(PilotIssueMapper.class), mock(AuditLogMapper.class), rbacPermissionService);

        assertThrows(IllegalArgumentException.class, () -> service.updateChecklistItem(7L, "platform",
                "platform_operator", 88L, 30L, row("status", "failed", "remark", "登录失败")));

        verify(checklistMapper, never()).updateById(any(PilotRegressionChecklistItem.class));
    }

    /**
     * 验证租户侧角色不能维护平台发布回归清单。
     */
    @Test
    void shouldRejectTenantScopeBeforeTouchingRegressionChecklist() {
        TenantMapper tenantMapper = mock(TenantMapper.class);
        PilotRegressionChecklistItemMapper checklistMapper = mock(PilotRegressionChecklistItemMapper.class);
        PilotRegressionChecklistService service = checklistService(tenantMapper, checklistMapper,
                mock(PilotIssueMapper.class), mock(AuditLogMapper.class), mock(RbacPermissionService.class));

        assertThrows(AccessDeniedException.class, () -> service.initializeChecklist(7L, "tenant",
                "owner", 88L, "1.2.0"));

        verify(tenantMapper, never()).selectById(any());
        verify(checklistMapper, never()).insert(any(PilotRegressionChecklistItem.class));
    }

    /**
     * 创建回归清单服务测试实例，注入可控 Mapper 和权限服务。
     */
    private PilotRegressionChecklistService checklistService(TenantMapper tenantMapper,
                                                             PilotRegressionChecklistItemMapper checklistMapper,
                                                             PilotIssueMapper issueMapper,
                                                             AuditLogMapper auditLogMapper,
                                                             RbacPermissionService rbacPermissionService) {
        return new PilotRegressionChecklistService(provider(tenantMapper), provider(checklistMapper),
                provider(issueMapper), provider(auditLogMapper), rbacPermissionService);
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
     * 构造保持插入顺序的测试 Map。
     */
    private Map<String, Object> row(Object... values) {
        Map<String, Object> data = new LinkedHashMap<>();
        for (int i = 0; i + 1 < values.length; i += 2) {
            data.put(String.valueOf(values[i]), values[i + 1]);
        }
        return data;
    }
}
