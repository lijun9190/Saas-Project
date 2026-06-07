package com.aicode.saas;

import com.aicode.saas.module.audit.mapper.AuditLogMapper;
import com.aicode.saas.module.audit.model.AuditLog;
import com.aicode.saas.module.crm.mapper.AttachmentMapper;
import com.aicode.saas.module.crm.mapper.AutomationExecutionLogMapper;
import com.aicode.saas.module.crm.mapper.CustomerMapper;
import com.aicode.saas.module.crm.model.Attachment;
import com.aicode.saas.module.crm.model.AutomationExecutionLog;
import com.aicode.saas.module.crm.model.Customer;
import com.aicode.saas.module.tenant.mapper.PlatformOpsEventMapper;
import com.aicode.saas.module.tenant.mapper.TenantMapper;
import com.aicode.saas.module.tenant.mapper.TenantMemberMapper;
import com.aicode.saas.module.tenant.model.PlatformOpsEvent;
import com.aicode.saas.module.tenant.model.Tenant;
import com.aicode.saas.module.tenant.model.TenantMember;
import com.aicode.saas.service.PlatformOpsCapacityService;
import com.aicode.saas.service.RbacPermissionService;
import com.aicode.saas.service.StorageProperties;
import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.security.access.AccessDeniedException;

import java.time.LocalDateTime;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;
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
 * 平台容量限额摘要服务测试，验证平台侧只输出容量聚合指标和建议动作。
 */
class PlatformOpsCapacityServiceTest {

    /**
     * 验证容量摘要聚合附件容量、成员、客户、导出、自动化和异常事件数量，并脱敏响应。
     */
    @Test
    @SuppressWarnings("unchecked")
    void shouldBuildSanitizedCapacityRowsWithThresholdLevels() {
        TenantMapper tenantMapper = mock(TenantMapper.class);
        TenantMemberMapper memberMapper = mock(TenantMemberMapper.class);
        CustomerMapper customerMapper = mock(CustomerMapper.class);
        AttachmentMapper attachmentMapper = mock(AttachmentMapper.class);
        AutomationExecutionLogMapper automationMapper = mock(AutomationExecutionLogMapper.class);
        AuditLogMapper auditLogMapper = mock(AuditLogMapper.class);
        PlatformOpsEventMapper eventMapper = mock(PlatformOpsEventMapper.class);
        RbacPermissionService rbacPermissionService = mock(RbacPermissionService.class);
        StorageProperties storageProperties = new StorageProperties();
        storageProperties.setTenantQuotaBytes(1000L);
        when(tenantMapper.selectList(any(QueryWrapper.class))).thenReturn(Arrays.asList(new Tenant(88L, "敏感企业")));
        when(attachmentMapper.selectList(any(QueryWrapper.class))).thenReturn(Arrays.asList(
                new Attachment(7001L, 88L, "customer", 501L, 501L,
                        "contract.pdf", "application/pdf", 600L, "tenant/88/customer/501/contract.pdf", 2L),
                new Attachment(7002L, 88L, "ticket", 601L, 501L,
                        "log.txt", "text/plain", 500L, "tenant/88/ticket/601/log.txt", 2L),
                deletedAttachment()));
        when(memberMapper.selectCount(any(QueryWrapper.class))).thenReturn(7L);
        when(customerMapper.selectCount(any(QueryWrapper.class))).thenReturn(30L);
        when(auditLogMapper.selectCount(any(QueryWrapper.class))).thenReturn(11L);
        when(automationMapper.selectCount(any(QueryWrapper.class))).thenReturn(12L);
        when(eventMapper.selectCount(any(QueryWrapper.class))).thenReturn(2L);
        PlatformOpsCapacityService service = capacityService(tenantMapper, memberMapper, customerMapper,
                attachmentMapper, automationMapper, auditLogMapper, eventMapper, storageProperties,
                rbacPermissionService);

        List<Map<String, Object>> rows = service.capacityRows("platform", "platform_operator");

        assertEquals(1, rows.size());
        Map<String, Object> row = rows.get(0);
        assertEquals(88L, row.get("tenantId"));
        assertEquals("active", row.get("tenantStatus"));
        assertEquals(2L, row.get("attachmentCount"));
        assertEquals(1100L, row.get("attachmentStorageBytes"));
        assertEquals(1000L, row.get("attachmentQuotaBytes"));
        assertEquals(7L, row.get("activeMemberCount"));
        assertEquals(30L, row.get("customerCount"));
        assertEquals(11L, row.get("reportExportCount"));
        assertEquals(12L, row.get("automationExecutionCount"));
        assertEquals(2L, row.get("opsEventCount"));
        assertEquals("abnormal", row.get("capacityLevel"));
        Map<String, Object> metricLevels = (Map<String, Object>) row.get("metricLevels");
        assertEquals("abnormal", metricLevels.get("attachmentStorage"));
        assertEquals("normal", metricLevels.get("activeMember"));
        assertEquals("attention", metricLevels.get("opsEvent"));
        assertTrue(String.valueOf(row.get("suggestedActions")).contains("清理附件容量"));
        String serialized = String.valueOf(rows).toLowerCase(Locale.ROOT);
        assertFalse(serialized.contains("敏感企业"));
        assertFalse(serialized.contains("contract.pdf"));
        assertFalse(serialized.contains("tenant/88"));
        assertFalse(serialized.contains("storagekey"));
        assertFalse(serialized.contains("customerid"));
        verify(rbacPermissionService).requirePermission("platform", "platform_operator", "platform.tenant.manage");

        ArgumentCaptor<QueryWrapper<Attachment>> attachmentQueryCaptor = ArgumentCaptor.forClass(QueryWrapper.class);
        verify(attachmentMapper).selectList(attachmentQueryCaptor.capture());
        String attachmentSql = attachmentQueryCaptor.getValue().getTargetSql().toLowerCase(Locale.ROOT);
        assertTrue(attachmentSql.contains("tenant_id"));
        assertTrue(attachmentSql.contains("deleted"));
    }

    /**
     * 验证租户身份不能读取平台容量摘要，服务必须在触碰数据前拒绝。
     */
    @Test
    void shouldRejectTenantScopeBeforeReadingCapacityRows() {
        TenantMapper tenantMapper = mock(TenantMapper.class);
        RbacPermissionService rbacPermissionService = mock(RbacPermissionService.class);
        PlatformOpsCapacityService service = capacityService(tenantMapper, mock(TenantMemberMapper.class),
                mock(CustomerMapper.class), mock(AttachmentMapper.class), mock(AutomationExecutionLogMapper.class),
                mock(AuditLogMapper.class), mock(PlatformOpsEventMapper.class), new StorageProperties(),
                rbacPermissionService);

        AccessDeniedException exception = assertThrows(AccessDeniedException.class,
                () -> service.capacityRows("tenant", "tenant_admin"));

        assertEquals("当前角色无权访问平台容量摘要", exception.getMessage());
        verify(tenantMapper, never()).selectList(any(QueryWrapper.class));
    }

    /**
     * 构造已删除附件，容量摘要必须忽略这类元数据。
     */
    private Attachment deletedAttachment() {
        Attachment attachment = new Attachment(7003L, 88L, "customer", 501L, 501L,
                "deleted.pdf", "application/pdf", 9000L, "tenant/88/deleted.pdf", 2L);
        attachment.markDeletedForTest(LocalDateTime.parse("2026-06-08T09:00:00"));
        return attachment;
    }

    /**
     * 创建容量摘要服务测试实例。
     */
    private PlatformOpsCapacityService capacityService(TenantMapper tenantMapper,
                                                       TenantMemberMapper memberMapper,
                                                       CustomerMapper customerMapper,
                                                       AttachmentMapper attachmentMapper,
                                                       AutomationExecutionLogMapper automationMapper,
                                                       AuditLogMapper auditLogMapper,
                                                       PlatformOpsEventMapper eventMapper,
                                                       StorageProperties storageProperties,
                                                       RbacPermissionService rbacPermissionService) {
        return new PlatformOpsCapacityService(provider(tenantMapper), provider(memberMapper), provider(customerMapper),
                provider(attachmentMapper), provider(automationMapper), provider(auditLogMapper), provider(eventMapper),
                storageProperties, rbacPermissionService);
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
