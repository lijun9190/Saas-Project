package com.aicode.saas;

import com.aicode.saas.module.audit.mapper.AuditLogMapper;
import com.aicode.saas.module.audit.model.AuditLog;
import com.aicode.saas.service.RbacPermissionService;
import com.aicode.saas.service.TenantActionPermissionService;
import org.junit.jupiter.api.Test;
import org.springframework.security.access.AccessDeniedException;

import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;

/**
 * 租户动作权限服务测试，验证高风险动作在后端有稳定权限编码和拒绝审计。
 */
class TenantActionPermissionServiceTest {

    /**
     * 验证客户转移动作映射到明确权限编码，后端不依赖前端按钮隐藏作为安全边界。
     */
    @Test
    void shouldRequireStablePermissionForCustomerTransferAction() {
        RbacPermissionService rbacPermissionService = mock(RbacPermissionService.class);
        AuditLogMapper auditLogMapper = mock(AuditLogMapper.class);
        TenantActionPermissionService service = new TenantActionPermissionService(rbacPermissionService, auditLogMapper);

        service.requireAction(88L, 20L, "tenant_manager", "customer.transfer", "customer", 501L);

        verify(rbacPermissionService).requirePermission("tenant", "tenant_manager", "crm.customer.transfer");
    }

    /**
     * 验证报表查看和导出细分动作映射到独立权限编码，便于后续按字段做脱敏和拒绝。
     */
    @Test
    void shouldRequireStablePermissionsForReportExportActions() {
        RbacPermissionService rbacPermissionService = mock(RbacPermissionService.class);
        AuditLogMapper auditLogMapper = mock(AuditLogMapper.class);
        TenantActionPermissionService service = new TenantActionPermissionService(rbacPermissionService, auditLogMapper);

        service.requireAction(88L, 20L, "tenant_manager", "report.view", "report", null);
        service.requireAction(88L, 20L, "tenant_manager", "report.export.detail", "report", null);
        service.requireAction(88L, 20L, "tenant_manager", "report.export.amount", "report", null);
        service.requireAction(88L, 20L, "tenant_manager", "report.export.contact", "report", null);

        verify(rbacPermissionService).requirePermission("tenant", "tenant_manager", "crm.report.view");
        verify(rbacPermissionService).requirePermission("tenant", "tenant_manager", "crm.report.export.detail");
        verify(rbacPermissionService).requirePermission("tenant", "tenant_manager", "crm.report.export.amount");
        verify(rbacPermissionService).requirePermission("tenant", "tenant_manager", "crm.report.export.contact");
    }

    /**
     * 验证导入上传、预检、正式导入、错误报告下载、重试和回滚执行都映射到后端导入管理权限。
     */
    @Test
    void shouldRequireStablePermissionsForImportActions() {
        RbacPermissionService rbacPermissionService = mock(RbacPermissionService.class);
        AuditLogMapper auditLogMapper = mock(AuditLogMapper.class);
        TenantActionPermissionService service = new TenantActionPermissionService(rbacPermissionService, auditLogMapper);

        service.requireAction(88L, 20L, "tenant_manager", "import.upload", "import_job", null);
        service.requireAction(88L, 20L, "tenant_manager", "import.preview", "import_job", 1001L);
        service.requireAction(88L, 20L, "tenant_manager", "import.execute", "import_job", 1001L);
        service.requireAction(88L, 20L, "tenant_manager", "import.error_report.download", "import_job", 1001L);
        service.requireAction(88L, 20L, "tenant_manager", "import.retry", "import_job", 1001L);
        service.requireAction(88L, 20L, "tenant_manager", "import.rollback.preview", "import_job", 1001L);
        service.requireAction(88L, 20L, "tenant_manager", "import.rollback.execute", "import_job", 1001L);

        verify(rbacPermissionService, times(7)).requirePermission("tenant", "tenant_manager", "crm.import.manage");
    }

    /**
     * 验证权限拒绝会写入风险审计，并继续向调用方返回稳定拒绝异常。
     */
    @Test
    void shouldAuditDeniedHighRiskAction() {
        RbacPermissionService rbacPermissionService = mock(RbacPermissionService.class);
        AuditLogMapper auditLogMapper = mock(AuditLogMapper.class);
        doThrow(new AccessDeniedException("当前角色无权执行该操作"))
                .when(rbacPermissionService).requirePermission("tenant", "member", "crm.contract.amount.edit");
        TenantActionPermissionService service = new TenantActionPermissionService(rbacPermissionService, auditLogMapper);

        assertThrows(AccessDeniedException.class,
                () -> service.requireAction(88L, 20L, "member", "contract.amount.edit", "contract", 9001L));

        verify(auditLogMapper).insert(any(AuditLog.class));
    }
}
