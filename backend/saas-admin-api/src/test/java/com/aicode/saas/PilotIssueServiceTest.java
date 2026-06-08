package com.aicode.saas;

import com.aicode.saas.module.audit.mapper.AuditLogMapper;
import com.aicode.saas.module.audit.model.AuditLog;
import com.aicode.saas.module.tenant.mapper.PilotIssueHistoryMapper;
import com.aicode.saas.module.tenant.mapper.PilotIssueMapper;
import com.aicode.saas.module.tenant.mapper.TenantMapper;
import com.aicode.saas.module.tenant.model.PilotIssue;
import com.aicode.saas.module.tenant.model.PilotIssueHistory;
import com.aicode.saas.module.tenant.model.Tenant;
import com.aicode.saas.service.PilotIssueService;
import com.aicode.saas.service.RbacPermissionService;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.beans.factory.ObjectProvider;

import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * 试点问题服务测试，验证问题登记模型、受控枚举和敏感信息保护。
 */
class PilotIssueServiceTest {

    /**
     * 验证平台运营登记问题时会保存问题基础字段，并写入平台审计。
     */
    @Test
    void shouldCreatePilotIssueWithAllowedFieldsAndAudit() {
        TenantMapper tenantMapper = mock(TenantMapper.class);
        PilotIssueMapper issueMapper = mock(PilotIssueMapper.class);
        AuditLogMapper auditLogMapper = mock(AuditLogMapper.class);
        RbacPermissionService rbacPermissionService = mock(RbacPermissionService.class);
        when(tenantMapper.selectById(88L)).thenReturn(new Tenant(88L, "真实企业"));
        PilotIssueService service = issueService(tenantMapper, issueMapper, auditLogMapper, rbacPermissionService);

        Map<String, Object> row = service.createIssue(5L, "platform", "platform_operator", 88L, map(
                "source", "feedback_follow_up",
                "category", "data",
                "priority", "urgent",
                "severity", "blocker",
                "status", "new",
                "title", "导入批次阻塞试点验收",
                "description", "联系人导入失败需要在试点验收前修复",
                "relatedModule", "data_import"
        ));

        assertEquals(88L, row.get("tenantId"));
        assertEquals("data", row.get("category"));
        assertEquals("urgent", row.get("priority"));
        assertEquals("blocker", row.get("severity"));
        assertEquals("new", row.get("status"));
        ArgumentCaptor<PilotIssue> issueCaptor = ArgumentCaptor.forClass(PilotIssue.class);
        verify(issueMapper).insert(issueCaptor.capture());
        PilotIssue issue = issueCaptor.getValue();
        assertEquals(88L, issue.getTenantId());
        assertEquals(5L, issue.getSubmittedByUserId());
        assertEquals("feedback_follow_up", issue.getSource());
        assertEquals("data_import", issue.getRelatedModule());
        assertNotNull(issue.getCreatedAt());
        verify(auditLogMapper).insert(any(AuditLog.class));
        verify(rbacPermissionService).requirePermission("platform", "platform_operator", "platform.tenant.manage");
    }

    /**
     * 验证问题状态必须来自受控流程状态，避免处理流转口径失控。
     */
    @Test
    void shouldRejectInvalidIssueStatus() {
        PilotIssueMapper issueMapper = mock(PilotIssueMapper.class);
        PilotIssueService service = issueService(mock(TenantMapper.class), issueMapper, mock(AuditLogMapper.class),
                mock(RbacPermissionService.class));

        assertThrows(IllegalArgumentException.class, () -> service.createIssue(5L, "platform",
                "platform_operator", 88L, map(
                        "source", "platform_ops",
                        "category", "bug",
                        "priority", "high",
                        "severity", "major",
                        "status", "done",
                        "title", "状态测试",
                        "description", "状态测试描述",
                        "relatedModule", "pilot_release"
                )));

        verify(issueMapper, never()).insert(any(PilotIssue.class));
    }

    /**
     * 验证问题内容拒绝明显凭据和连接串，避免后续处理流程扩散敏感信息。
     */
    @Test
    void shouldRejectSensitiveIssueContentBeforeInsert() {
        PilotIssueMapper issueMapper = mock(PilotIssueMapper.class);
        PilotIssueService service = issueService(mock(TenantMapper.class), issueMapper, mock(AuditLogMapper.class),
                mock(RbacPermissionService.class));

        assertThrows(IllegalArgumentException.class, () -> service.createIssue(5L, "platform",
                "platform_operator", 88L, map(
                        "source", "platform_ops",
                        "category", "bug",
                        "priority", "high",
                        "severity", "critical",
                        "status", "new",
                        "title", "接口异常",
                        "description", "Bearer abcdef; private key leaked",
                        "relatedModule", "pilot_release"
                )));

        verify(issueMapper, never()).insert(any(PilotIssue.class));
    }

    /**
     * 验证平台运营可以更新问题处理字段，状态变更会写入处理历史和平台审计。
     */
    @Test
    void shouldUpdateIssueHandlingAndWriteHistoryWhenStatusChanges() {
        TenantMapper tenantMapper = mock(TenantMapper.class);
        PilotIssueMapper issueMapper = mock(PilotIssueMapper.class);
        PilotIssueHistoryMapper historyMapper = mock(PilotIssueHistoryMapper.class);
        AuditLogMapper auditLogMapper = mock(AuditLogMapper.class);
        RbacPermissionService rbacPermissionService = mock(RbacPermissionService.class);
        when(tenantMapper.selectById(88L)).thenReturn(new Tenant(88L, "真实企业"));
        PilotIssue existing = new PilotIssue(20L, 88L, 5L, "platform_ops", "bug",
                "high", "critical", "new", "导入阻塞", "导入阻塞试点", "data_import");
        when(issueMapper.selectById(20L)).thenReturn(existing);
        PilotIssueService service = issueService(tenantMapper, issueMapper, historyMapper, auditLogMapper,
                rbacPermissionService);

        Map<String, Object> row = service.updateIssueHandling(5L, "platform", "platform_operator",
                88L, 20L, map(
                        "priority", "urgent",
                        "status", "processing",
                        "ownerUserId", 9L,
                        "processingRemark", "已安排导入修复",
                        "blockingPilot", true,
                        "duplicateOfIssueId", 18L
                ));

        assertEquals("urgent", row.get("priority"));
        assertEquals("processing", row.get("status"));
        assertEquals(9L, row.get("ownerUserId"));
        assertEquals(true, row.get("blockingPilot"));
        assertEquals(18L, row.get("duplicateOfIssueId"));
        verify(issueMapper).updateById(existing);
        ArgumentCaptor<PilotIssueHistory> historyCaptor = ArgumentCaptor.forClass(PilotIssueHistory.class);
        verify(historyMapper).insert(historyCaptor.capture());
        assertEquals("new", historyCaptor.getValue().getFromStatus());
        assertEquals("processing", historyCaptor.getValue().getToStatus());
        verify(auditLogMapper).insert(any(AuditLog.class));
    }

    /**
     * 验证关闭问题必须填写关闭原因，避免处理流程缺少客户确认或暂不处理依据。
     */
    @Test
    void shouldRequireCloseReasonWhenClosingIssue() {
        TenantMapper tenantMapper = mock(TenantMapper.class);
        PilotIssueMapper issueMapper = mock(PilotIssueMapper.class);
        PilotIssueHistoryMapper historyMapper = mock(PilotIssueHistoryMapper.class);
        when(tenantMapper.selectById(88L)).thenReturn(new Tenant(88L, "真实企业"));
        when(issueMapper.selectById(21L)).thenReturn(new PilotIssue(21L, 88L, 5L,
                "platform_ops", "bug", "high", "critical", "processing",
                "关闭原因测试", "关闭原因测试描述", "pilot_release"));
        PilotIssueService service = issueService(tenantMapper, issueMapper, historyMapper,
                mock(AuditLogMapper.class), mock(RbacPermissionService.class));

        assertThrows(IllegalArgumentException.class, () -> service.updateIssueHandling(5L, "platform",
                "platform_operator", 88L, 21L, map("status", "closed", "closeReason", " ")));

        verify(issueMapper, never()).updateById(any(PilotIssue.class));
        verify(historyMapper, never()).insert(any(PilotIssueHistory.class));
    }

    /**
     * 验证问题处理必须限定在当前租户，不能用其他租户的问题编号更新处理状态。
     */
    @Test
    void shouldRejectCrossTenantIssueHandling() {
        TenantMapper tenantMapper = mock(TenantMapper.class);
        PilotIssueMapper issueMapper = mock(PilotIssueMapper.class);
        when(tenantMapper.selectById(88L)).thenReturn(new Tenant(88L, "真实企业"));
        when(issueMapper.selectById(22L)).thenReturn(new PilotIssue(22L, 99L, 5L,
                "platform_ops", "bug", "high", "critical", "new",
                "越权测试", "越权测试描述", "pilot_release"));
        PilotIssueService service = issueService(tenantMapper, issueMapper, mock(PilotIssueHistoryMapper.class),
                mock(AuditLogMapper.class), mock(RbacPermissionService.class));

        assertThrows(org.springframework.security.access.AccessDeniedException.class,
                () -> service.updateIssueHandling(5L, "platform", "platform_operator", 88L, 22L,
                        map("status", "processing")));

        verify(issueMapper, never()).updateById(any(PilotIssue.class));
    }

    /**
     * 创建试点问题服务测试实例，注入可控 Mapper 和平台权限服务。
     */
    private PilotIssueService issueService(TenantMapper tenantMapper,
                                           PilotIssueMapper issueMapper,
                                           AuditLogMapper auditLogMapper,
                                           RbacPermissionService rbacPermissionService) {
        return issueService(tenantMapper, issueMapper, mock(PilotIssueHistoryMapper.class), auditLogMapper,
                rbacPermissionService);
    }

    /**
     * 创建包含处理历史 Mapper 的试点问题服务测试实例。
     */
    private PilotIssueService issueService(TenantMapper tenantMapper,
                                           PilotIssueMapper issueMapper,
                                           PilotIssueHistoryMapper historyMapper,
                                           AuditLogMapper auditLogMapper,
                                           RbacPermissionService rbacPermissionService) {
        return new PilotIssueService(provider(tenantMapper), provider(issueMapper), provider(historyMapper),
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
        for (int i = 0; i + 1 < values.length; i += 2) {
            data.put(String.valueOf(values[i]), values[i + 1]);
        }
        return data;
    }
}
