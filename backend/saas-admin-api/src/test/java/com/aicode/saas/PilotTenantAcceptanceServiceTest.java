package com.aicode.saas;

import com.aicode.saas.module.audit.mapper.AuditLogMapper;
import com.aicode.saas.module.audit.model.AuditLog;
import com.aicode.saas.module.crm.mapper.TenantImportJobMapper;
import com.aicode.saas.module.tenant.mapper.PilotTenantAcceptanceHistoryMapper;
import com.aicode.saas.module.tenant.mapper.PilotTenantAcceptanceStateMapper;
import com.aicode.saas.module.tenant.mapper.PilotFeedbackMapper;
import com.aicode.saas.module.tenant.mapper.PilotIssueMapper;
import com.aicode.saas.module.tenant.mapper.TenantMapper;
import com.aicode.saas.module.tenant.model.PilotTenantAcceptanceHistory;
import com.aicode.saas.module.tenant.model.PilotTenantAcceptanceState;
import com.aicode.saas.module.tenant.model.PilotIssue;
import com.aicode.saas.module.tenant.model.Tenant;
import com.aicode.saas.service.PlatformTenantUsageHealthService;
import com.aicode.saas.service.PilotTenantAcceptanceService;
import com.aicode.saas.service.RbacPermissionService;
import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.security.access.AccessDeniedException;

import java.time.LocalDateTime;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * 试点验收服务测试，验证阻塞试点的问题能进入验收摘要且不展示租户业务明细。
 */
class PilotTenantAcceptanceServiceTest {

    /**
     * 验证试点验收状态流转会更新当前状态、记录历史并写入平台审计。
     */
    @Test
    void shouldUpdateAcceptanceStatusWithHistoryAndAudit() {
        TenantMapper tenantMapper = mock(TenantMapper.class);
        PilotIssueMapper issueMapper = mock(PilotIssueMapper.class);
        PilotTenantAcceptanceStateMapper stateMapper = mock(PilotTenantAcceptanceStateMapper.class);
        PilotTenantAcceptanceHistoryMapper historyMapper = mock(PilotTenantAcceptanceHistoryMapper.class);
        AuditLogMapper auditLogMapper = mock(AuditLogMapper.class);
        RbacPermissionService rbacPermissionService = mock(RbacPermissionService.class);
        when(tenantMapper.selectById(88L)).thenReturn(new Tenant(88L, "真实企业"));
        PilotTenantAcceptanceState existing = new PilotTenantAcceptanceState(1L, 88L, "trial",
                9L, null, "试点中", "继续观察", 7L);
        when(stateMapper.selectOne(any(QueryWrapper.class))).thenReturn(existing);
        PilotTenantAcceptanceService service = acceptanceService(tenantMapper, issueMapper,
                mock(PilotFeedbackMapper.class), mock(TenantImportJobMapper.class),
                mock(PlatformTenantUsageHealthService.class), stateMapper, historyMapper,
                auditLogMapper, rbacPermissionService);

        Map<String, Object> result = service.updateAcceptanceStatus(7L, "platform", "platform_operator", 88L, row(
                "status", "accepted",
                "acceptanceOwnerUserId", 9L,
                "acceptanceAt", "2026-06-08T10:00:00",
                "conclusion", "核心指标达标",
                "remark", "准许转正式"
        ));

        assertEquals("accepted", result.get("acceptanceStatus"));
        assertEquals(9L, result.get("acceptanceOwnerUserId"));
        assertEquals("核心指标达标", result.get("conclusion"));
        ArgumentCaptor<PilotTenantAcceptanceState> stateCaptor =
                ArgumentCaptor.forClass(PilotTenantAcceptanceState.class);
        verify(stateMapper).updateById(stateCaptor.capture());
        assertEquals("accepted", stateCaptor.getValue().getAcceptanceStatus());
        assertEquals(LocalDateTime.parse("2026-06-08T10:00:00"), stateCaptor.getValue().getAcceptanceAt());
        ArgumentCaptor<PilotTenantAcceptanceHistory> historyCaptor =
                ArgumentCaptor.forClass(PilotTenantAcceptanceHistory.class);
        verify(historyMapper).insert(historyCaptor.capture());
        assertEquals("trial", historyCaptor.getValue().getPreviousStatus());
        assertEquals("accepted", historyCaptor.getValue().getTargetStatus());
        verify(auditLogMapper).insert(any(AuditLog.class));
        verify(rbacPermissionService).requirePermission("platform", "platform_operator", "platform.tenant.manage");
    }

    /**
     * 验证退出试点只变更验收状态，不删除租户数据。
     */
    @Test
    void shouldMarkPilotExitedWithoutDeletingTenant() {
        TenantMapper tenantMapper = mock(TenantMapper.class);
        PilotIssueMapper issueMapper = mock(PilotIssueMapper.class);
        PilotTenantAcceptanceStateMapper stateMapper = mock(PilotTenantAcceptanceStateMapper.class);
        PilotTenantAcceptanceHistoryMapper historyMapper = mock(PilotTenantAcceptanceHistoryMapper.class);
        RbacPermissionService rbacPermissionService = mock(RbacPermissionService.class);
        when(tenantMapper.selectById(88L)).thenReturn(new Tenant(88L, "真实企业"));
        when(stateMapper.selectOne(any(QueryWrapper.class))).thenReturn(null);
        PilotTenantAcceptanceService service = acceptanceService(tenantMapper, issueMapper,
                mock(PilotFeedbackMapper.class), mock(TenantImportJobMapper.class),
                mock(PlatformTenantUsageHealthService.class), stateMapper, historyMapper,
                mock(AuditLogMapper.class), rbacPermissionService);

        Map<String, Object> result = service.updateAcceptanceStatus(7L, "platform", "platform_operator", 88L, row(
                "status", "exited",
                "acceptanceOwnerUserId", 9L,
                "conclusion", "租户暂停试点",
                "remark", "保留数据等待后续恢复"
        ));

        assertEquals("exited", result.get("acceptanceStatus"));
        verify(stateMapper).insert(any(PilotTenantAcceptanceState.class));
        verify(historyMapper).insert(any(PilotTenantAcceptanceHistory.class));
        verify(tenantMapper, never()).deleteById(org.mockito.ArgumentMatchers.any(Long.class));
    }

    /**
     * 验证验收指标聚合活跃度、核心流程、导入、报表、反馈、阻塞问题和健康状态，且不泄露租户业务明细。
     */
    @Test
    @SuppressWarnings("unchecked")
    void shouldBuildAcceptanceMetricsWithAggregatedSignalsAndSuggestion() {
        TenantMapper tenantMapper = mock(TenantMapper.class);
        PilotIssueMapper issueMapper = mock(PilotIssueMapper.class);
        PilotFeedbackMapper feedbackMapper = mock(PilotFeedbackMapper.class);
        TenantImportJobMapper importJobMapper = mock(TenantImportJobMapper.class);
        PlatformTenantUsageHealthService usageHealthService = mock(PlatformTenantUsageHealthService.class);
        RbacPermissionService rbacPermissionService = mock(RbacPermissionService.class);
        when(tenantMapper.selectById(88L)).thenReturn(new Tenant(88L, "真实企业"));
        when(usageHealthService.usageHealthRows("platform", "platform_operator")).thenReturn(Arrays.asList(row(
                "tenantId", 88L,
                "recentLoginCount", 6L,
                "recentUsageCount", 22L,
                "activityTrend", "active",
                "customerCount", 30L,
                "opportunityCount", 12L,
                "contractCount", 3L,
                "ticketCount", 2L,
                "automationTriggerCount", 8L,
                "reportViewCount", 6L,
                "reportExportCount", 2L,
                "healthLevel", "healthy"
        )));
        when(feedbackMapper.selectCount(any(QueryWrapper.class))).thenReturn(2L);
        when(issueMapper.selectCount(any(QueryWrapper.class))).thenReturn(0L, 1L);
        when(importJobMapper.selectCount(any(QueryWrapper.class))).thenReturn(2L, 0L);
        PilotTenantAcceptanceService service = acceptanceService(tenantMapper, issueMapper, feedbackMapper,
                importJobMapper, usageHealthService, rbacPermissionService);

        Map<String, Object> metrics = service.acceptanceMetrics("platform", "platform_operator", 88L);

        assertEquals(88L, metrics.get("tenantId"));
        assertEquals("ready_to_convert", metrics.get("acceptanceSuggestion"));
        assertEquals("healthy", metrics.get("healthStatus"));
        Map<String, Object> activitySummary = (Map<String, Object>) metrics.get("activitySummary");
        assertEquals(6L, activitySummary.get("recentLoginCount"));
        assertEquals("active", activitySummary.get("activityTrend"));
        Map<String, Object> coreFlowSummary = (Map<String, Object>) metrics.get("coreFlowSummary");
        assertEquals(30L, coreFlowSummary.get("customerCount"));
        assertEquals(12L, coreFlowSummary.get("opportunityCount"));
        assertEquals(8L, coreFlowSummary.get("automationTriggerCount"));
        Map<String, Object> importSummary = (Map<String, Object>) metrics.get("importSummary");
        assertEquals(2L, importSummary.get("completedImportCount"));
        assertEquals("completed", importSummary.get("importCompletionStatus"));
        Map<String, Object> reportSummary = (Map<String, Object>) metrics.get("reportSummary");
        assertEquals(8L, reportSummary.get("reportUsageCount"));
        assertEquals(2L, ((Map<String, Object>) metrics.get("feedbackSummary")).get("feedbackCount"));
        assertEquals(0L, ((Map<String, Object>) metrics.get("issueSummary")).get("blockingIssueCount"));
        String responseText = String.valueOf(metrics);
        assertFalse(responseText.contains("真实企业"));
        assertFalse(responseText.contains("customerName"));
        assertFalse(responseText.contains("contractNo"));
        assertFalse(responseText.contains("attachmentPath"));
        verify(rbacPermissionService).requirePermission("platform", "platform_operator", "platform.tenant.manage");
        verify(usageHealthService).usageHealthRows("platform", "platform_operator");
    }

    /**
     * 验证验收阻塞问题摘要只读取 blockingPilot=true 且未关闭的问题。
     */
    @Test
    void shouldReturnBlockingIssuesForPilotAcceptanceSummary() {
        TenantMapper tenantMapper = mock(TenantMapper.class);
        PilotIssueMapper issueMapper = mock(PilotIssueMapper.class);
        RbacPermissionService rbacPermissionService = mock(RbacPermissionService.class);
        when(tenantMapper.selectById(88L)).thenReturn(new Tenant(88L, "真实企业"));
        PilotIssue blocking = new PilotIssue(20L, 88L, 5L, "platform_ops", "bug",
                "urgent", "blocker", "processing", "导入阻塞", "导入阻塞试点", "data_import");
        blocking.markHandling(9L, true, null, "处理中", null);
        when(issueMapper.selectList(any(QueryWrapper.class))).thenReturn(Arrays.asList(blocking));
        PilotTenantAcceptanceService service = acceptanceService(tenantMapper, issueMapper, rbacPermissionService);

        Map<String, Object> summary = service.blockingIssueSummary("platform", "platform_operator", 88L);

        assertEquals(88L, summary.get("tenantId"));
        assertEquals(1, summary.get("blockingIssueCount"));
        List<Map<String, Object>> rows = (List<Map<String, Object>>) summary.get("blockingIssues");
        assertEquals("blocker", rows.get(0).get("severity"));
        assertEquals("data_import", rows.get(0).get("relatedModule"));
        assertTrue(!String.valueOf(summary).contains("customerName"));
        assertTrue(!String.valueOf(summary).contains("contractNo"));
        verify(rbacPermissionService).requirePermission("platform", "platform_operator", "platform.tenant.manage");
    }

    /**
     * 验证租户侧角色不能读取平台试点验收阻塞摘要。
     */
    @Test
    void shouldRejectTenantScopeWhenReadingAcceptanceBlockingIssues() {
        TenantMapper tenantMapper = mock(TenantMapper.class);
        PilotIssueMapper issueMapper = mock(PilotIssueMapper.class);
        PilotTenantAcceptanceService service = acceptanceService(tenantMapper, issueMapper,
                mock(RbacPermissionService.class));

        assertThrows(AccessDeniedException.class,
                () -> service.blockingIssueSummary("tenant", "tenant_admin", 88L));

        verify(tenantMapper, never()).selectById(any());
        verify(issueMapper, never()).selectList(any(QueryWrapper.class));
    }

    /**
     * 创建试点验收服务测试实例，注入可控依赖。
     */
    private PilotTenantAcceptanceService acceptanceService(TenantMapper tenantMapper,
                                                           PilotIssueMapper issueMapper,
                                                           RbacPermissionService rbacPermissionService) {
        return new PilotTenantAcceptanceService(provider(tenantMapper), provider(issueMapper), rbacPermissionService);
    }

    /**
     * 创建带完整指标依赖的试点验收服务测试实例。
     */
    private PilotTenantAcceptanceService acceptanceService(TenantMapper tenantMapper,
                                                           PilotIssueMapper issueMapper,
                                                           PilotFeedbackMapper feedbackMapper,
                                                           TenantImportJobMapper importJobMapper,
                                                           PlatformTenantUsageHealthService usageHealthService,
                                                           RbacPermissionService rbacPermissionService) {
        return acceptanceService(tenantMapper, issueMapper, feedbackMapper, importJobMapper, usageHealthService,
                mock(PilotTenantAcceptanceStateMapper.class), mock(PilotTenantAcceptanceHistoryMapper.class),
                mock(AuditLogMapper.class), rbacPermissionService);
    }

    /**
     * 创建带完整状态流转依赖的试点验收服务测试实例。
     */
    private PilotTenantAcceptanceService acceptanceService(TenantMapper tenantMapper,
                                                           PilotIssueMapper issueMapper,
                                                           PilotFeedbackMapper feedbackMapper,
                                                           TenantImportJobMapper importJobMapper,
                                                           PlatformTenantUsageHealthService usageHealthService,
                                                           PilotTenantAcceptanceStateMapper stateMapper,
                                                           PilotTenantAcceptanceHistoryMapper historyMapper,
                                                           AuditLogMapper auditLogMapper,
                                                           RbacPermissionService rbacPermissionService) {
        return new PilotTenantAcceptanceService(provider(tenantMapper), provider(issueMapper),
                provider(feedbackMapper), provider(importJobMapper), provider(usageHealthService),
                provider(stateMapper), provider(historyMapper), provider(auditLogMapper), rbacPermissionService);
    }

    /**
     * 构造保持插入顺序的测试 Map，便于模拟聚合服务返回值。
     */
    private Map<String, Object> row(Object... values) {
        Map<String, Object> data = new LinkedHashMap<>();
        for (int i = 0; i + 1 < values.length; i += 2) {
            data.put(String.valueOf(values[i]), values[i + 1]);
        }
        return data;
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
}
