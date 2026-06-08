package com.aicode.saas;

import com.aicode.saas.module.audit.mapper.AuditLogMapper;
import com.aicode.saas.module.audit.model.AuditLog;
import com.aicode.saas.module.tenant.mapper.PilotFeedbackMapper;
import com.aicode.saas.module.tenant.mapper.TenantMapper;
import com.aicode.saas.module.tenant.model.PilotFeedback;
import com.aicode.saas.module.tenant.model.Tenant;
import com.aicode.saas.service.PilotFeedbackService;
import com.aicode.saas.service.RbacPermissionService;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.security.access.AccessDeniedException;

import java.util.Map;
import java.util.Collections;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * 试点反馈服务测试，验证反馈分类、优先级、严重级别、状态和敏感内容保护。
 */
class PilotFeedbackServiceTest {

    /**
     * 验证平台运营登记反馈时会校验租户、枚举字段、标题描述并写入脱敏审计。
     */
    @Test
    void shouldCreatePilotFeedbackWithAllowedFieldsAndAudit() {
        TenantMapper tenantMapper = mock(TenantMapper.class);
        PilotFeedbackMapper feedbackMapper = mock(PilotFeedbackMapper.class);
        AuditLogMapper auditLogMapper = mock(AuditLogMapper.class);
        RbacPermissionService rbacPermissionService = mock(RbacPermissionService.class);
        when(tenantMapper.selectById(88L)).thenReturn(new Tenant(88L, "真实企业"));
        PilotFeedbackService service = feedbackService(tenantMapper, feedbackMapper, auditLogMapper,
                rbacPermissionService);

        Map<String, Object> row = service.createFeedback(5L, "platform", "platform_operator", 88L, map(
                "source", "platform_ops",
                "category", "bug",
                "priority", "high",
                "severity", "major",
                "status", "new",
                "title", "导入预检提示不清晰",
                "description", "试点租户反馈导入预检错误报告需要更清晰的字段说明",
                "relatedModule", "data_import"
        ));

        assertEquals(88L, row.get("tenantId"));
        assertEquals("bug", row.get("category"));
        assertEquals("high", row.get("priority"));
        assertEquals("major", row.get("severity"));
        assertEquals("new", row.get("status"));
        ArgumentCaptor<PilotFeedback> feedbackCaptor = ArgumentCaptor.forClass(PilotFeedback.class);
        verify(feedbackMapper).insert(feedbackCaptor.capture());
        PilotFeedback feedback = feedbackCaptor.getValue();
        assertEquals(88L, feedback.getTenantId());
        assertEquals(5L, feedback.getSubmittedByUserId());
        assertEquals("platform_ops", feedback.getSource());
        assertEquals("data_import", feedback.getRelatedModule());
        assertNotNull(feedback.getCreatedAt());
        verify(auditLogMapper).insert(any(AuditLog.class));
        verify(rbacPermissionService).requirePermission("platform", "platform_operator", "platform.tenant.manage");
    }

    /**
     * 验证反馈内容拒绝明显密码、Token、密钥和连接串，避免敏感信息落库。
     */
    @Test
    void shouldRejectSensitiveFeedbackContentBeforeInsert() {
        PilotFeedbackMapper feedbackMapper = mock(PilotFeedbackMapper.class);
        PilotFeedbackService service = feedbackService(mock(TenantMapper.class), feedbackMapper,
                mock(AuditLogMapper.class), mock(RbacPermissionService.class));

        assertThrows(IllegalArgumentException.class, () -> service.createFeedback(5L, "platform",
                "platform_operator", 88L, map(
                        "source", "platform_ops",
                        "category", "bug",
                        "priority", "high",
                        "severity", "major",
                        "status", "new",
                        "title", "连接失败",
                        "description", "password=abc; jdbc:mysql://localhost/saas_project",
                        "relatedModule", "data_import"
                )));

        verify(feedbackMapper, never()).insert(any(PilotFeedback.class));
    }

    /**
     * 验证反馈分类和状态必须来自受控枚举，避免任意字符串污染试点反馈口径。
     */
    @Test
    void shouldRejectInvalidFeedbackCategoryAndStatus() {
        PilotFeedbackService service = feedbackService(mock(TenantMapper.class), mock(PilotFeedbackMapper.class),
                mock(AuditLogMapper.class), mock(RbacPermissionService.class));

        assertThrows(IllegalArgumentException.class, () -> service.createFeedback(5L, "platform",
                "platform_operator", 88L, map(
                        "source", "platform_ops",
                        "category", "random_text",
                        "priority", "high",
                        "severity", "major",
                        "status", "unknown",
                        "title", "枚举测试",
                        "description", "枚举测试描述",
                        "relatedModule", "pilot_release"
                )));
    }

    /**
     * 验证租户侧角色不能通过平台登记入口写入其他租户反馈。
     */
    @Test
    void shouldRejectTenantScopeWhenCreatingPlatformFeedback() {
        TenantMapper tenantMapper = mock(TenantMapper.class);
        PilotFeedbackMapper feedbackMapper = mock(PilotFeedbackMapper.class);
        PilotFeedbackService service = feedbackService(tenantMapper, feedbackMapper, mock(AuditLogMapper.class),
                mock(RbacPermissionService.class));

        assertThrows(AccessDeniedException.class, () -> service.createFeedback(5L, "tenant",
                "tenant_admin", 88L, map()));

        verify(tenantMapper, never()).selectById(any());
        verify(feedbackMapper, never()).insert(any(PilotFeedback.class));
    }

    /**
     * 验证租户管理员可以在站内提交本租户反馈，服务端租户边界来自登录态而非请求体。
     */
    @Test
    void shouldAllowTenantAdminSubmitFeedbackWithinCurrentTenant() {
        TenantMapper tenantMapper = mock(TenantMapper.class);
        PilotFeedbackMapper feedbackMapper = mock(PilotFeedbackMapper.class);
        AuditLogMapper auditLogMapper = mock(AuditLogMapper.class);
        when(tenantMapper.selectById(88L)).thenReturn(new Tenant(88L, "真实企业"));
        PilotFeedbackService service = feedbackService(tenantMapper, feedbackMapper, auditLogMapper,
                mock(RbacPermissionService.class));

        Map<String, Object> row = service.submitTenantFeedback(7L, 88L, "admin", map(
                "category", "requirement",
                "priority", "medium",
                "severity", "minor",
                "title", "希望增加试点说明",
                "description", "租户管理员希望在导入页面看到试点反馈说明",
                "relatedModule", "pilot_feedback"
        ));

        assertEquals(88L, row.get("tenantId"));
        assertEquals("tenant_admin", row.get("source"));
        ArgumentCaptor<PilotFeedback> feedbackCaptor = ArgumentCaptor.forClass(PilotFeedback.class);
        verify(feedbackMapper).insert(feedbackCaptor.capture());
        assertEquals(88L, feedbackCaptor.getValue().getTenantId());
        assertEquals(7L, feedbackCaptor.getValue().getSubmittedByUserId());
        verify(auditLogMapper).insert(any(AuditLog.class));
    }

    /**
     * 验证普通租户成员不能使用管理员反馈入口提交试点反馈。
     */
    @Test
    void shouldRejectTenantMemberWhenSubmittingPilotFeedback() {
        PilotFeedbackMapper feedbackMapper = mock(PilotFeedbackMapper.class);
        PilotFeedbackService service = feedbackService(mock(TenantMapper.class), feedbackMapper,
                mock(AuditLogMapper.class), mock(RbacPermissionService.class));

        assertThrows(AccessDeniedException.class, () -> service.submitTenantFeedback(7L, 88L,
                "member", map()));

        verify(feedbackMapper, never()).insert(any(PilotFeedback.class));
    }

    /**
     * 验证租户侧反馈列表只使用当前登录态租户编号查询，不允许传入其他租户编号。
     */
    @Test
    void shouldListTenantFeedbackOnlyWithinCurrentTenant() {
        PilotFeedbackMapper feedbackMapper = mock(PilotFeedbackMapper.class);
        when(feedbackMapper.selectList(any())).thenReturn(Collections.singletonList(
                new PilotFeedback(1L, 88L, 7L, "tenant_admin", "bug", "high", "major", "new",
                        "导入提示", "导入提示需要优化", "data_import")
        ));
        PilotFeedbackService service = feedbackService(mock(TenantMapper.class), feedbackMapper,
                mock(AuditLogMapper.class), mock(RbacPermissionService.class));

        List<Map<String, Object>> rows = service.tenantFeedbackRows(88L, "admin");

        assertEquals(1, rows.size());
        assertEquals(88L, rows.get(0).get("tenantId"));
        verify(feedbackMapper).selectList(any());
    }

    /**
     * 创建试点反馈服务测试实例，注入可控 Mapper 和平台权限服务。
     */
    private PilotFeedbackService feedbackService(TenantMapper tenantMapper,
                                                 PilotFeedbackMapper feedbackMapper,
                                                 AuditLogMapper auditLogMapper,
                                                 RbacPermissionService rbacPermissionService) {
        return new PilotFeedbackService(provider(tenantMapper), provider(feedbackMapper), provider(auditLogMapper),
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
