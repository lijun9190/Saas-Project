package com.aicode.saas.service;

import com.aicode.saas.module.audit.mapper.AuditLogMapper;
import com.aicode.saas.module.audit.model.AuditLog;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;

import java.util.LinkedHashMap;
import java.util.Map;

/**
 * 租户动作权限服务，将 CRM 高风险动作统一映射为后端权限编码并记录拒绝审计。
 */
@Service
public class TenantActionPermissionService {
    private final RbacPermissionService rbacPermissionService;
    private final AuditLogMapper auditLogMapper;
    private final Map<String, String> actionPermissions = new LinkedHashMap<>();

    /**
     * 注入 RBAC 和审计依赖，动作权限校验失败时必须保留风险轨迹。
     */
    public TenantActionPermissionService(RbacPermissionService rbacPermissionService, AuditLogMapper auditLogMapper) {
        this.rbacPermissionService = rbacPermissionService;
        this.auditLogMapper = auditLogMapper;
        register("customer.export", "crm.customer.export");
        register("customer.transfer", "crm.customer.transfer");
        register("attachment.delete", "crm.attachment.delete");
        register("contract.amount.edit", "crm.contract.amount.edit");
        register("contract.void", "crm.contract.void");
        register("approval.approve", "crm.approval.approve");
        register("report.view", "crm.report.view");
        register("metrics.amount.view", "crm.metrics.amount.view");
        register("report.export.detail", "crm.report.export.detail");
        register("report.export.amount", "crm.report.export.amount");
        register("report.export.contact", "crm.report.export.contact");
        register("config.view", "crm.config.view");
        register("config.update", "crm.config.manage");
        register("config.restore", "crm.config.restore");
        register("import.upload", "crm.import.manage");
        register("import.preview", "crm.import.manage");
        register("import.execute", "crm.import.manage");
        register("import.error_report.download", "crm.import.manage");
        register("import.retry", "crm.import.manage");
        register("import.rollback.preview", "crm.import.manage");
        register("import.rollback.execute", "crm.import.manage");
    }

    /**
     * 校验当前角色是否可执行指定业务动作，拒绝时写入高风险审计后继续抛出权限异常。
     */
    public void requireAction(Long tenantId, Long actorUserId, String roleCode, String actionCode,
                              String objectType, Long objectId) {
        String permissionCode = actionPermissions.get(actionCode);
        if (permissionCode == null) {
            throw new IllegalArgumentException("动作权限编码不存在");
        }
        try {
            rbacPermissionService.requirePermission("tenant", roleCode, permissionCode);
        } catch (AccessDeniedException ex) {
            AuditLog log = new AuditLog(null, tenantId, actorUserId, "permission.denied",
                    "拒绝动作 " + actionCode + "，权限编码 " + permissionCode);
            log.markObject(objectType, objectId, "high");
            auditLogMapper.insert(log);
            throw ex;
        }
    }

    /**
     * 注册动作到权限编码的映射，编码必须与前后端 RBAC 权限字典保持一致。
     */
    private void register(String actionCode, String permissionCode) {
        actionPermissions.put(actionCode, permissionCode);
    }
}
