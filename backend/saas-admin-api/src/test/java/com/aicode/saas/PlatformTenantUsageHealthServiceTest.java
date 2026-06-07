package com.aicode.saas;

import com.aicode.saas.module.audit.mapper.AuditLogMapper;
import com.aicode.saas.module.audit.model.AuditLog;
import com.aicode.saas.module.auth.mapper.LoginLogMapper;
import com.aicode.saas.module.auth.model.LoginLog;
import com.aicode.saas.module.crm.mapper.AttachmentMapper;
import com.aicode.saas.module.crm.mapper.AutomationExecutionLogMapper;
import com.aicode.saas.module.crm.mapper.ContractMapper;
import com.aicode.saas.module.crm.mapper.CustomerMapper;
import com.aicode.saas.module.crm.mapper.OpportunityMapper;
import com.aicode.saas.module.crm.mapper.TicketMapper;
import com.aicode.saas.module.crm.model.Attachment;
import com.aicode.saas.module.tenant.mapper.TenantMapper;
import com.aicode.saas.module.tenant.mapper.TenantMemberMapper;
import com.aicode.saas.module.tenant.model.Tenant;
import com.aicode.saas.service.PlatformTenantUsageHealthService;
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
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.atLeast;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * 平台租户使用健康度服务测试，验证平台侧只读取聚合用量并识别未使用起来的租户。
 */
class PlatformTenantUsageHealthServiceTest {

    /**
     * 验证使用健康度输出登录、成员、CRM、附件、自动化和报表聚合指标，不泄露租户业务明细。
     */
    @Test
    @SuppressWarnings("unchecked")
    void shouldBuildUsageHealthRowsWithAggregatedMetricsAndNoSensitiveFields() {
        TenantMapper tenantMapper = mock(TenantMapper.class);
        LoginLogMapper loginLogMapper = mock(LoginLogMapper.class);
        TenantMemberMapper tenantMemberMapper = mock(TenantMemberMapper.class);
        CustomerMapper customerMapper = mock(CustomerMapper.class);
        OpportunityMapper opportunityMapper = mock(OpportunityMapper.class);
        ContractMapper contractMapper = mock(ContractMapper.class);
        TicketMapper ticketMapper = mock(TicketMapper.class);
        AttachmentMapper attachmentMapper = mock(AttachmentMapper.class);
        AutomationExecutionLogMapper automationExecutionLogMapper = mock(AutomationExecutionLogMapper.class);
        AuditLogMapper auditLogMapper = mock(AuditLogMapper.class);
        RbacPermissionService rbacPermissionService = mock(RbacPermissionService.class);
        when(tenantMapper.selectList(any(QueryWrapper.class))).thenReturn(Arrays.asList(
                new Tenant(88L, "敏感企业名"),
                new Tenant(89L, "空转企业")
        ));
        when(loginLogMapper.selectOne(any(QueryWrapper.class)))
                .thenReturn(new LoginLog(88L, 301L, "admin@example.com", "tenant", "success", null, "127.0.0.1", "UA"))
                .thenReturn(null);
        when(loginLogMapper.selectCount(any(QueryWrapper.class))).thenReturn(6L, 0L);
        when(tenantMemberMapper.selectCount(any(QueryWrapper.class))).thenReturn(4L, 1L);
        when(customerMapper.selectCount(any(QueryWrapper.class))).thenReturn(30L, 0L);
        when(opportunityMapper.selectCount(any(QueryWrapper.class))).thenReturn(12L, 0L);
        when(contractMapper.selectCount(any(QueryWrapper.class))).thenReturn(3L, 0L);
        when(ticketMapper.selectCount(any(QueryWrapper.class))).thenReturn(2L, 0L);
        when(attachmentMapper.selectList(any(QueryWrapper.class))).thenReturn(
                Arrays.asList(
                        new Attachment(1L, 88L, "contract", 1L, 10L,
                                "合同原件.pdf", "application/pdf", 1024L, "tenant/secret/file-a", 301L),
                        new Attachment(2L, 88L, "ticket", 2L, 10L,
                                "工单截图.png", "image/png", 2048L, "tenant/secret/file-b", 301L)
                ),
                Arrays.asList()
        );
        when(automationExecutionLogMapper.selectCount(any(QueryWrapper.class))).thenReturn(8L, 0L);
        when(auditLogMapper.selectCount(any(QueryWrapper.class))).thenReturn(6L, 2L, 0L, 0L);
        PlatformTenantUsageHealthService service = usageHealthService(tenantMapper, loginLogMapper,
                tenantMemberMapper, customerMapper, opportunityMapper, contractMapper, ticketMapper,
                attachmentMapper, automationExecutionLogMapper, auditLogMapper, rbacPermissionService);

        List<Map<String, Object>> rows = service.usageHealthRows("platform", "platform_operator");

        assertEquals(2, rows.size());
        assertEquals(88L, rows.get(0).get("tenantId"));
        assertNotNull(rows.get(0).get("lastLoginAt"));
        assertEquals(6L, rows.get(0).get("recentLoginCount"));
        assertEquals(4L, rows.get(0).get("activeMemberCount"));
        assertEquals(30L, rows.get(0).get("customerCount"));
        assertEquals(12L, rows.get(0).get("opportunityCount"));
        assertEquals(3L, rows.get(0).get("contractCount"));
        assertEquals(2L, rows.get(0).get("ticketCount"));
        assertEquals(2L, rows.get(0).get("attachmentCount"));
        assertEquals(3072L, rows.get(0).get("attachmentStorageBytes"));
        assertEquals(8L, rows.get(0).get("automationTriggerCount"));
        assertEquals(6L, rows.get(0).get("reportViewCount"));
        assertEquals(2L, rows.get(0).get("reportExportCount"));
        assertEquals("healthy", rows.get(0).get("healthLevel"));
        assertEquals("active", rows.get(0).get("activityTrend"));
        assertEquals("high_risk", rows.get(1).get("healthLevel"));
        assertEquals("inactive", rows.get(1).get("activityTrend"));
        assertEquals(true, ((List<String>) rows.get(1).get("healthReasons")).contains("近30天无成功登录"));
        assertEquals(true, ((List<String>) rows.get(1).get("suggestedActions")).contains("联系租户管理员完成首次登录和基础数据导入"));
        String responseText = String.valueOf(rows);
        assertFalse(responseText.contains("敏感企业名"));
        assertFalse(responseText.contains("admin@example.com"));
        assertFalse(responseText.contains("合同原件.pdf"));
        assertFalse(responseText.contains("tenant/secret"));
        assertFalse(responseText.contains("customerName"));
        assertFalse(responseText.contains("contractNo"));
        verify(rbacPermissionService).requirePermission("platform", "platform_operator", "platform.tenant.manage");
    }

    /**
     * 验证租户侧用户不能读取平台使用健康度，避免普通租户越权查看运营聚合数据。
     */
    @Test
    void shouldRejectTenantScopeBeforeQueryingUsageHealthRows() {
        TenantMapper tenantMapper = mock(TenantMapper.class);
        RbacPermissionService rbacPermissionService = mock(RbacPermissionService.class);
        PlatformTenantUsageHealthService service = usageHealthService(tenantMapper, mock(LoginLogMapper.class),
                mock(TenantMemberMapper.class), mock(CustomerMapper.class), mock(OpportunityMapper.class),
                mock(ContractMapper.class), mock(TicketMapper.class), mock(AttachmentMapper.class),
                mock(AutomationExecutionLogMapper.class), mock(AuditLogMapper.class), rbacPermissionService);

        assertThrows(AccessDeniedException.class,
                () -> service.usageHealthRows("tenant", "owner"));

        verify(tenantMapper, never()).selectList(any(QueryWrapper.class));
        verify(rbacPermissionService, never()).requirePermission(any(), any(), any());
    }

    /**
     * 验证查看使用健康度会写入脱敏查看审计、趋势记录，并在降级为高风险时写入高风险记录。
     */
    @Test
    @SuppressWarnings("unchecked")
    void shouldRecordUsageHealthTrendViewAuditAndHighRiskDrop() {
        TenantMapper tenantMapper = mock(TenantMapper.class);
        LoginLogMapper loginLogMapper = mock(LoginLogMapper.class);
        TenantMemberMapper tenantMemberMapper = mock(TenantMemberMapper.class);
        CustomerMapper customerMapper = mock(CustomerMapper.class);
        OpportunityMapper opportunityMapper = mock(OpportunityMapper.class);
        ContractMapper contractMapper = mock(ContractMapper.class);
        TicketMapper ticketMapper = mock(TicketMapper.class);
        AttachmentMapper attachmentMapper = mock(AttachmentMapper.class);
        AutomationExecutionLogMapper automationExecutionLogMapper = mock(AutomationExecutionLogMapper.class);
        AuditLogMapper auditLogMapper = mock(AuditLogMapper.class);
        RbacPermissionService rbacPermissionService = mock(RbacPermissionService.class);
        when(tenantMapper.selectList(any(QueryWrapper.class))).thenReturn(Arrays.asList(
                new Tenant(88L, "敏感企业名")
        ));
        when(loginLogMapper.selectOne(any(QueryWrapper.class))).thenReturn(null);
        when(loginLogMapper.selectCount(any(QueryWrapper.class))).thenReturn(0L);
        when(tenantMemberMapper.selectCount(any(QueryWrapper.class))).thenReturn(1L);
        when(customerMapper.selectCount(any(QueryWrapper.class))).thenReturn(0L);
        when(opportunityMapper.selectCount(any(QueryWrapper.class))).thenReturn(0L);
        when(contractMapper.selectCount(any(QueryWrapper.class))).thenReturn(0L);
        when(ticketMapper.selectCount(any(QueryWrapper.class))).thenReturn(0L);
        when(attachmentMapper.selectList(any(QueryWrapper.class))).thenReturn(Arrays.asList());
        when(automationExecutionLogMapper.selectCount(any(QueryWrapper.class))).thenReturn(0L);
        when(auditLogMapper.selectCount(any(QueryWrapper.class))).thenReturn(0L, 0L);
        when(auditLogMapper.selectOne(any(QueryWrapper.class))).thenReturn(
                new AuditLog(null, 88L, 1L, "tenant.usage_health_trend_recorded",
                        "healthLevel=healthy，recentLoginCount=6，customerCount=20")
        );
        PlatformTenantUsageHealthService service = usageHealthService(tenantMapper, loginLogMapper,
                tenantMemberMapper, customerMapper, opportunityMapper, contractMapper, ticketMapper,
                attachmentMapper, automationExecutionLogMapper, auditLogMapper, rbacPermissionService);

        List<Map<String, Object>> rows = service.usageHealthRows(2L, "platform", "platform_operator");

        assertEquals("high_risk", rows.get(0).get("healthLevel"));
        ArgumentCaptor<AuditLog> auditCaptor = ArgumentCaptor.forClass(AuditLog.class);
        verify(auditLogMapper, atLeast(3)).insert(auditCaptor.capture());
        List<AuditLog> audits = auditCaptor.getAllValues();
        assertTrue(audits.stream().anyMatch(log -> "tenant.usage_health_viewed".equals(log.getAction())));
        assertTrue(audits.stream().anyMatch(log -> "tenant.usage_health_trend_recorded".equals(log.getAction())));
        assertTrue(audits.stream().anyMatch(log -> "tenant.usage_health_high_risk".equals(log.getAction())
                && "high".equals(log.getRiskLevel())));
        String auditText = Arrays.toString(audits.stream().map(AuditLog::getDetail).toArray());
        assertTrue(auditText.contains("healthLevel=high_risk"));
        assertTrue(auditText.contains("recentLoginCount=0"));
        assertFalse(auditText.contains("敏感企业名"));
        assertFalse(auditText.contains("customerName"));
        assertFalse(auditText.contains("contractNo"));
        assertFalse(auditText.contains("token"));
        assertFalse(auditText.contains("secret"));
    }

    /**
     * 创建使用健康度服务测试实例，统一注入可控 Mapper 和平台权限服务。
     */
    private PlatformTenantUsageHealthService usageHealthService(TenantMapper tenantMapper,
                                                                LoginLogMapper loginLogMapper,
                                                                TenantMemberMapper tenantMemberMapper,
                                                                CustomerMapper customerMapper,
                                                                OpportunityMapper opportunityMapper,
                                                                ContractMapper contractMapper,
                                                                TicketMapper ticketMapper,
                                                                AttachmentMapper attachmentMapper,
                                                                AutomationExecutionLogMapper automationExecutionLogMapper,
                                                                AuditLogMapper auditLogMapper,
                                                                RbacPermissionService rbacPermissionService) {
        return new PlatformTenantUsageHealthService(provider(tenantMapper), provider(loginLogMapper),
                provider(tenantMemberMapper), provider(customerMapper), provider(opportunityMapper),
                provider(contractMapper), provider(ticketMapper), provider(attachmentMapper),
                provider(automationExecutionLogMapper), provider(auditLogMapper), rbacPermissionService);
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
