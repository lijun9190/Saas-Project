package com.aicode.saas.service;

import com.aicode.saas.module.audit.mapper.AuditLogMapper;
import com.aicode.saas.module.audit.model.AuditLog;
import com.aicode.saas.module.rbac.mapper.PermissionMapper;
import com.aicode.saas.module.rbac.mapper.RoleMapper;
import com.aicode.saas.module.rbac.mapper.RolePermissionMapper;
import com.aicode.saas.module.rbac.model.Permission;
import com.aicode.saas.module.rbac.model.Role;
import com.aicode.saas.module.rbac.model.RolePermission;
import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * RBAC 权限服务，优先读取真实权限表，数据库未初始化时返回内置角色权限兜底。
 */
@Service
public class RbacPermissionService {
    private final ObjectProvider<RolePermissionMapper> rolePermissionMapperProvider;
    private final ObjectProvider<PermissionMapper> permissionMapperProvider;
    private final ObjectProvider<RoleMapper> roleMapperProvider;
    private final ObjectProvider<AuditLogMapper> auditLogMapperProvider;
    private final Map<String, List<String>> fallbackPermissions = new LinkedHashMap<>();
    private final Map<String, Permission> fallbackPermissionDefinitions = new LinkedHashMap<>();
    private final Map<String, String> fallbackDataScopes = new LinkedHashMap<>();
    private RuntimeModeGuard runtimeModeGuard;

    /**
     * 注入角色权限和权限 Mapper，构造内置租户/平台角色权限作为迁移期兜底。
     */
    public RbacPermissionService(ObjectProvider<RolePermissionMapper> rolePermissionMapperProvider,
                                 ObjectProvider<PermissionMapper> permissionMapperProvider,
                                 ObjectProvider<RoleMapper> roleMapperProvider,
                                 ObjectProvider<AuditLogMapper> auditLogMapperProvider) {
        this.rolePermissionMapperProvider = rolePermissionMapperProvider;
        this.permissionMapperProvider = permissionMapperProvider;
        this.roleMapperProvider = roleMapperProvider;
        this.auditLogMapperProvider = auditLogMapperProvider;
        registerFallback("tenant", "owner", "tenant.profile.manage", "member.manage", "crm.manage",
                "crm.lead.manage", "crm.customer.manage", "crm.follow.manage", "crm.assignment.manage",
                "crm.opportunity.manage", "crm.customer.export", "crm.customer.transfer",
                "crm.attachment.delete", "crm.contract.amount.edit", "crm.contract.void",
                "crm.approval.approve", "crm.metrics.amount.view", "crm.config.view",
                "crm.config.manage", "crm.config.restore", "crm.import.manage", "billing.manage",
                "customer.export", "dashboard.view");
        registerFallback("tenant", "admin", "tenant.profile.manage", "member.manage", "crm.manage",
                "crm.lead.manage", "crm.customer.manage", "crm.follow.manage", "crm.assignment.manage",
                "crm.opportunity.manage", "crm.customer.export", "crm.customer.transfer",
                "crm.attachment.delete", "crm.contract.amount.edit", "crm.contract.void",
                "crm.approval.approve", "crm.metrics.amount.view", "crm.config.view",
                "crm.config.manage", "crm.config.restore", "crm.import.manage", "customer.export", "dashboard.view");
        registerFallback("tenant", "member", "crm.lead.manage", "crm.customer.manage",
                "crm.follow.manage", "crm.opportunity.manage", "dashboard.view");
        registerFallbackDataScope("tenant", "owner", "all");
        registerFallbackDataScope("tenant", "admin", "all");
        registerFallbackDataScope("tenant", "tenant_admin", "all");
        registerFallbackDataScope("tenant", "department_manager", "department_and_children");
        registerFallbackDataScope("tenant", "member", "self");
        registerFallback("platform", "platform_admin", "platform.tenant.manage", "platform.user.manage",
                "platform.order.manage", "platform.plan.manage", "platform.audit.view", "platform.rbac.manage");
        registerFallback("platform", "platform_operator", "platform.tenant.manage", "platform.order.manage",
                "platform.audit.view");
        registerFallbackPermission("tenant.profile.manage", "企业资料管理", "tenant");
        registerFallbackPermission("member.manage", "成员管理", "member");
        registerFallbackPermission("crm.manage", "CRM 管理", "crm");
        registerFallbackPermission("crm.lead.manage", "线索管理", "crm");
        registerFallbackPermission("crm.customer.manage", "客户管理", "crm");
        registerFallbackPermission("crm.follow.manage", "跟进记录管理", "crm");
        registerFallbackPermission("crm.assignment.manage", "线索分配管理", "crm");
        registerFallbackPermission("crm.opportunity.manage", "商机管理", "crm");
        registerFallbackPermission("crm.customer.export", "客户导出动作", "crm");
        registerFallbackPermission("crm.customer.transfer", "客户转移动作", "crm");
        registerFallbackPermission("crm.attachment.delete", "附件删除动作", "crm");
        registerFallbackPermission("crm.contract.amount.edit", "合同金额修改动作", "crm");
        registerFallbackPermission("crm.contract.void", "合同作废动作", "crm");
        registerFallbackPermission("crm.approval.approve", "审批通过动作", "crm");
        registerFallbackPermission("crm.metrics.amount.view", "经营金额查看动作", "crm");
        registerFallbackPermission("crm.config.view", "配置中心查看", "crm");
        registerFallbackPermission("crm.config.manage", "配置中心维护", "crm");
        registerFallbackPermission("crm.config.restore", "配置恢复默认值", "crm");
        registerFallbackPermission("crm.import.manage", "导入任务管理", "crm");
        registerFallbackPermission("billing.manage", "订阅账单管理", "billing");
        registerFallbackPermission("customer.export", "客户导出", "crm");
        registerFallbackPermission("dashboard.view", "经营看板查看", "dashboard");
        registerFallbackPermission("platform.tenant.manage", "平台租户管理", "platform");
        registerFallbackPermission("platform.user.manage", "平台用户管理", "platform");
        registerFallbackPermission("platform.order.manage", "平台订单管理", "platform");
        registerFallbackPermission("platform.plan.manage", "平台套餐管理", "platform");
        registerFallbackPermission("platform.audit.view", "平台审计查看", "platform");
        registerFallbackPermission("platform.rbac.manage", "平台权限管理", "platform");
    }

    /**
     * 查询平台可授权权限字典，优先读取启用权限定义，数据库不可用时返回内置权限兜底。
     */
    public List<Map<String, Object>> permissionDictionary() {
        PermissionMapper permissionMapper = permissionMapperProvider.getIfAvailable();
        requireRuntimeDependency(permissionMapper, "权限字典数据源不可用");
        if (permissionMapper == null) {
            return sortedPermissionRows(fallbackPermissionDefinitions.values());
        }
        List<Permission> permissions;
        try {
            permissions = permissionMapper.selectList(new QueryWrapper<Permission>());
        } catch (RuntimeException ex) {
            if (runtimeModeGuard != null && runtimeModeGuard.isRealMode()) {
                throw new com.aicode.saas.common.RuntimeDependencyUnavailableException("权限字典读取失败，请稍后重试");
            }
            return sortedPermissionRows(fallbackPermissionDefinitions.values());
        }
        if (permissions == null || permissions.isEmpty()) {
            return sortedPermissionRows(fallbackPermissionDefinitions.values());
        }
        return sortedPermissionRows(permissions);
    }

    /**
     * 更新权限字典的名称、描述分组和状态，平台运营可停用废弃权限但保留历史授权可见性。
     */
    public Map<String, Object> updatePermissionDefinition(Long actorUserId, String permissionCode,
                                                          Map<String, Object> body) {
        PermissionMapper permissionMapper = requiredPermissionMapper();
        String normalizedCode = normalize(permissionCode, "");
        if (normalizedCode.isEmpty()) {
            throw new IllegalArgumentException("权限编码不能为空");
        }
        Permission permission = permissionMapper.selectOne(new QueryWrapper<Permission>()
                .eq("permission_code", normalizedCode));
        if (permission == null) {
            throw new IllegalArgumentException("权限不存在");
        }
        String permissionName = normalize(String.valueOf(body.getOrDefault("permissionName",
                permission.getPermissionName())), "");
        String permissionDescription = normalize(String.valueOf(body.getOrDefault("permissionDescription",
                body.getOrDefault("permissionGroup", permission.getPermissionGroup()))), "");
        String status = normalize(String.valueOf(body.getOrDefault("status", permission.getStatus())), "active");
        if (permissionName.isEmpty()) {
            throw new IllegalArgumentException("权限名称不能为空");
        }
        if (permissionDescription.isEmpty()) {
            throw new IllegalArgumentException("权限描述不能为空");
        }
        ensurePermissionStatus(status);
        permission.changeDefinition(permissionName, permissionDescription, status);
        permissionMapper.updateById(permission);
        writePlatformAuditLog(actorUserId, "rbac.permission_updated",
                "权限 " + normalizedCode + " 状态变更为 " + status);
        return permissionRow(permission);
    }

    /**
     * 新增权限字典定义，权限编码作为前后端授权契约必须唯一且创建后立即可授权。
     */
    public Map<String, Object> createPermissionDefinition(Long actorUserId, Map<String, Object> body) {
        PermissionMapper permissionMapper = requiredPermissionMapper();
        String permissionCode = normalize(String.valueOf(body.getOrDefault("permissionCode", "")), "");
        String permissionName = normalize(String.valueOf(body.getOrDefault("permissionName", "")), "");
        String permissionGroup = normalize(String.valueOf(body.getOrDefault("permissionDescription",
                body.getOrDefault("permissionGroup", ""))), "");
        String status = normalize(String.valueOf(body.getOrDefault("status", "active")), "active");
        if (permissionCode.isEmpty()) {
            throw new IllegalArgumentException("权限编码不能为空");
        }
        ensurePermissionCodeFormat(permissionCode);
        if (permissionName.isEmpty()) {
            throw new IllegalArgumentException("权限名称不能为空");
        }
        if (permissionGroup.isEmpty()) {
            throw new IllegalArgumentException("权限描述不能为空");
        }
        ensurePermissionStatus(status);
        Permission existing = permissionMapper.selectOne(new QueryWrapper<Permission>()
                .eq("permission_code", permissionCode));
        if (existing != null) {
            throw new IllegalArgumentException("权限编码已存在");
        }
        Permission permission = new Permission(null, permissionCode, permissionName, permissionGroup);
        permission.changeDefinition(permissionName, permissionGroup, status);
        permissionMapper.insert(permission);
        writePlatformAuditLog(actorUserId, "rbac.permission_created",
                "创建权限 code=" + permissionCode + ", status=" + status);
        return permissionRow(permission);
    }

    /**
     * 查询角色权限摘要，平台授权维护页可在变更前核对角色当前拥有的权限集合。
     */
    public List<Map<String, Object>> rolePermissionSummaries(String roleScope) {
        String normalizedScope = normalize(roleScope, "platform");
        RoleMapper roleMapper = roleMapperProvider.getIfAvailable();
        if (roleMapper == null) {
            return fallbackRolePermissionSummaries(normalizedScope);
        }
        List<Role> roles = roleMapper.selectList(new QueryWrapper<Role>()
                .eq("role_scope", normalizedScope));
        List<Map<String, Object>> summaries = new ArrayList<>();
        if (roles == null) {
            return summaries;
        }
        for (Role role : roles) {
            Map<String, Object> row = new LinkedHashMap<>();
            List<String> permissionCodes = persistedPermissionCodesWithoutFallback(role.getRoleScope(), role.getRoleCode());
            row.put("roleCode", role.getRoleCode());
            row.put("roleName", role.getRoleName());
            row.put("roleScope", role.getRoleScope());
            row.put("status", role.getStatus());
            row.put("builtIn", role.getBuiltIn());
            row.put("permissionCodes", permissionCodes);
            row.put("permissions", permissionRows(permissionCodes));
            summaries.add(row);
        }
        return summaries;
    }

    /**
     * 创建平台或租户角色定义，角色编码在同一范围内必须唯一，成功后写入平台审计。
     */
    public Map<String, Object> createRole(Long actorUserId, Map<String, Object> body) {
        RoleMapper roleMapper = requiredRoleMapper();
        String roleScope = normalize(String.valueOf(body.getOrDefault("roleScope", "platform")), "platform");
        String roleCode = normalize(String.valueOf(body.getOrDefault("roleCode", "")), "");
        String roleName = normalize(String.valueOf(body.getOrDefault("roleName", "")), "");
        ensureRoleScope(roleScope);
        if (roleCode.isEmpty()) {
            throw new IllegalArgumentException("角色编码不能为空");
        }
        if (roleName.isEmpty()) {
            throw new IllegalArgumentException("角色名称不能为空");
        }
        Role existing = roleMapper.selectOne(new QueryWrapper<Role>()
                .eq("role_scope", roleScope)
                .eq("role_code", roleCode));
        if (existing != null) {
            throw new IllegalArgumentException("角色编码已存在");
        }
        Role role = new Role(null, roleCode, roleName, roleScope, 0, "active");
        roleMapper.insert(role);
        writePlatformAuditLog(actorUserId, "rbac.role_created",
                "创建角色 scope=" + roleScope + ", code=" + roleCode);
        return roleRow(role);
    }

    /**
     * 启用或停用平台角色定义，停用角色会继续展示但不能作为授权保存目标。
     */
    public Map<String, Object> updateRoleStatus(Long actorUserId, String roleScope, String roleCode, String status) {
        RoleMapper roleMapper = requiredRoleMapper();
        String normalizedScope = normalize(roleScope, "platform");
        String normalizedRole = normalize(roleCode, "");
        String normalizedStatus = normalize(status, "");
        ensureRoleScope(normalizedScope);
        if (normalizedRole.isEmpty()) {
            throw new IllegalArgumentException("角色编码不能为空");
        }
        ensureRoleStatus(normalizedStatus);
        Role role = roleMapper.selectOne(new QueryWrapper<Role>()
                .eq("role_scope", normalizedScope)
                .eq("role_code", normalizedRole));
        if (role == null) {
            throw new IllegalArgumentException("角色不存在");
        }
        role.changeStatus(normalizedStatus);
        roleMapper.updateById(role);
        writePlatformAuditLog(actorUserId, "rbac.role_status_changed",
                "角色 " + normalizedRole + " 状态变更为 " + normalizedStatus);
        return roleRow(role);
    }

    /**
     * 更新指定角色的权限编码集合，先校验角色和权限都启用，再重建关系并写入平台审计。
     */
    @Transactional(rollbackFor = Exception.class)
    public Map<String, Object> updateRolePermissions(Long actorUserId, String roleScope, String roleCode,
                                                     List<String> permissionCodes) {
        String normalizedScope = normalize(roleScope, "platform");
        String normalizedRole = normalize(roleCode, "");
        if (normalizedRole.isEmpty()) {
            throw new IllegalArgumentException("角色编码不能为空");
        }
        Role role = activeRole(normalizedScope, normalizedRole);
        List<String> normalizedPermissionCodes = normalizePermissionCodes(permissionCodes);
        Map<String, Permission> activePermissions = activePermissions(normalizedPermissionCodes);
        ensureAllPermissionsActive(normalizedPermissionCodes, activePermissions);
        RolePermissionMapper rolePermissionMapper = requiredRolePermissionMapper();

        // 授权集合以本次提交为准，先清理旧关系再重建，避免残留已取消的权限。
        rolePermissionMapper.delete(new QueryWrapper<RolePermission>()
                .eq("role_scope", normalizedScope)
                .eq("role_code", normalizedRole));
        for (String permissionCode : normalizedPermissionCodes) {
            rolePermissionMapper.insert(new RolePermission(null, normalizedRole, normalizedScope, permissionCode));
        }
        writePlatformAuditLog(actorUserId, "rbac.role_permissions_updated",
                "角色 " + normalizedRole + " 权限更新为 " + String.join(",", normalizedPermissionCodes));

        Map<String, Object> data = new LinkedHashMap<>();
        data.put("roleCode", role.getRoleCode());
        data.put("roleName", role.getRoleName());
        data.put("roleScope", role.getRoleScope());
        data.put("permissionCodes", normalizedPermissionCodes);
        data.put("permissions", permissionRows(normalizedPermissionCodes, activePermissions));
        return data;
    }

    /**
     * 查询指定后台范围和角色的权限编码，真实权限表不可用或未配置时使用内置权限。
     */
    public List<String> permissionCodes(String roleScope, String roleCode) {
        String normalizedScope = normalize(roleScope, "tenant");
        String normalizedRole = normalize(roleCode, "member");
        List<String> persistedPermissions = persistedPermissionCodes(normalizedScope, normalizedRole);
        if (runtimeModeGuard != null && runtimeModeGuard.isRealMode()) {
            return persistedPermissions;
        }
        if (!persistedPermissions.isEmpty()) {
            return persistedPermissions;
        }
        return new ArrayList<>(fallbackPermissions.getOrDefault(permissionKey(normalizedScope, normalizedRole),
                new ArrayList<>()));
    }

    /**
     * 生成当前登录用户的权限摘要，前端可据此逐步控制菜单和按钮显示。
     */
    public Map<String, Object> currentPermissions(String roleScope, String roleCode) {
        List<String> permissions = permissionCodes(roleScope, roleCode);
        Map<String, Object> data = new LinkedHashMap<>();
        data.put("roleScope", normalize(roleScope, "tenant"));
        data.put("roleCode", normalize(roleCode, "member"));
        data.put("permissions", permissions);
        data.put("buttonPermissions", deriveButtonPermissions(permissions));
        data.put("dataScope", dataScope(roleScope, roleCode));
        return data;
    }

    /**
     * 查询租户角色的数据范围，真实角色表未初始化或字段为空时使用内置安全兜底。
     */
    public String dataScope(String roleScope, String roleCode) {
        String normalizedScope = normalize(roleScope, "tenant");
        String normalizedRole = roleCode == null ? "owner" : normalize(roleCode, "member");
        RoleMapper roleMapper = roleMapperProvider.getIfAvailable();
        requireRuntimeDependency(roleMapper, "角色数据范围数据源不可用");
        if (roleMapper != null) {
            try {
                Role role = roleMapper.selectOne(new QueryWrapper<Role>()
                        .eq("role_scope", normalizedScope)
                        .eq("role_code", normalizedRole)
                        .eq("status", "active"));
                String persistedDataScope = role == null ? null : normalize(role.getDataScope(), "");
                if (!persistedDataScope.isEmpty()) {
                    ensureDataScope(persistedDataScope);
                    return persistedDataScope;
                }
            } catch (RuntimeException ex) {
                if (runtimeModeGuard != null && runtimeModeGuard.isRealMode()) {
                    throw new com.aicode.saas.common.RuntimeDependencyUnavailableException("角色数据范围读取失败，请稍后重试");
                }
            }
        }
        if (runtimeModeGuard != null && runtimeModeGuard.isRealMode()) {
            return "self";
        }
        return fallbackDataScopes.getOrDefault(permissionKey(normalizedScope, normalizedRole), "self");
    }

    /**
     * 校验指定角色是否具备目标权限，关键租户操作必须在服务端完成最终权限判断。
     */
    public void requirePermission(String roleScope, String roleCode, String permissionCode) {
        ensureRoleActiveIfPersisted(roleScope, roleCode);
        List<String> permissions = permissionCodes(roleScope, roleCode);
        if (!permissions.contains(permissionCode)
                && !isCoveredByLegacyCrmPermission(permissionCode, permissions)
                && !isCoveredByLegacyMemberPermission(permissionCode, permissions)) {
            throw new AccessDeniedException("当前角色无权执行该操作");
        }
    }

    /**
     * 兼容已经初始化为粗粒度 CRM 权限的旧数据库，避免权限拆分后直接阻断既有角色。
     */
    private boolean isCoveredByLegacyCrmPermission(String permissionCode, List<String> permissions) {
        if (permissionCode == null || !permissions.contains("crm.manage")) {
            return false;
        }
        return permissionCode.startsWith("crm.") || isNewCrmButtonPermission(permissionCode);
    }

    /**
     * 识别从前端按钮权限拆出来的新 CRM 动作权限，旧库只有 crm.manage 时仍允许 owner/admin 保持既有能力。
     */
    private boolean isNewCrmButtonPermission(String permissionCode) {
        return "customer.delete".equals(permissionCode)
                || "contact.manage".equals(permissionCode)
                || "contact.import".equals(permissionCode)
                || "contact.export".equals(permissionCode)
                || "crm.customer.export".equals(permissionCode)
                || "crm.customer.transfer".equals(permissionCode)
                || "crm.attachment.delete".equals(permissionCode)
                || "crm.contract.amount.edit".equals(permissionCode)
                || "crm.contract.void".equals(permissionCode)
                || "crm.approval.approve".equals(permissionCode)
                || "crm.metrics.amount.view".equals(permissionCode)
                || "crm.import.manage".equals(permissionCode);
    }

    /**
     * 兼容已经初始化为粗粒度成员管理权限的旧数据库，让按钮级后端拦截上线时不破坏 owner/admin 既有能力。
     */
    private boolean isCoveredByLegacyMemberPermission(String permissionCode, List<String> permissions) {
        return permissionCode != null && permissionCode.startsWith("member.") && permissions.contains("member.manage");
    }

    /**
     * 从现有权限码推导前端按钮权限，避免为按钮级控制新增表结构并保持授权来源单一。
     */
    private Map<String, List<String>> deriveButtonPermissions(List<String> permissions) {
        Map<String, List<String>> buttonPermissions = new LinkedHashMap<>();
        if (permissions.contains("member.manage")) {
            buttonPermissions.put("member", Arrays.asList("member.invite", "member.status", "member.role"));
        }
        List<String> crmButtons = new ArrayList<>();
        if (permissions.contains("crm.lead.manage") || permissions.contains("crm.manage")) {
            crmButtons.add("crm.lead.create");
            crmButtons.add("crm.lead.convert");
        }
        if (permissions.contains("crm.customer.manage") || permissions.contains("crm.manage")) {
            crmButtons.add("crm.customer.create");
            crmButtons.add("crm.customer.update");
            crmButtons.add("crm.customer.delete");
            crmButtons.add("crm.contact.manage");
            crmButtons.add("crm.contact.import");
        }
        if (permissions.contains("crm.assignment.manage") || permissions.contains("crm.manage")) {
            crmButtons.add("crm.lead.assign");
        }
        if (permissions.contains("crm.opportunity.manage") || permissions.contains("crm.manage")) {
            crmButtons.add("crm.opportunity.create");
            crmButtons.add("crm.opportunity.stage");
        }
        if (permissions.contains("customer.export")) {
            crmButtons.add("crm.customer.export");
            crmButtons.add("crm.contact.export");
        }
        if (permissions.contains("crm.customer.transfer") || permissions.contains("crm.manage")) {
            crmButtons.add("crm.customer.transfer");
        }
        if (permissions.contains("crm.attachment.delete") || permissions.contains("crm.manage")) {
            crmButtons.add("crm.attachment.delete");
        }
        if (permissions.contains("crm.contract.amount.edit") || permissions.contains("crm.manage")) {
            crmButtons.add("crm.contract.amount.edit");
        }
        if (permissions.contains("crm.contract.void") || permissions.contains("crm.manage")) {
            crmButtons.add("crm.contract.void");
        }
        if (permissions.contains("crm.approval.approve") || permissions.contains("crm.manage")) {
            crmButtons.add("crm.approval.approve");
        }
        if (permissions.contains("crm.metrics.amount.view") || permissions.contains("crm.manage")) {
            crmButtons.add("crm.metrics.amount.view");
        }
        if (permissions.contains("crm.import.manage") || permissions.contains("crm.manage")) {
            crmButtons.add("crm.import.upload");
        }
        if (!crmButtons.isEmpty()) {
            buttonPermissions.put("crm", crmButtons);
        }
        return buttonPermissions;
    }

    /**
     * 从真实角色权限表读取权限编码，并只返回仍处于启用状态的权限定义。
     */
    private List<String> persistedPermissionCodes(String roleScope, String roleCode) {
        RolePermissionMapper rolePermissionMapper = rolePermissionMapperProvider.getIfAvailable();
        PermissionMapper permissionMapper = permissionMapperProvider.getIfAvailable();
        requireRuntimeDependency(rolePermissionMapper, "角色权限关系数据源不可用");
        requireRuntimeDependency(permissionMapper, "权限定义数据源不可用");
        if (rolePermissionMapper == null || permissionMapper == null) {
            return new ArrayList<>();
        }
        List<RolePermission> relations;
        try {
            relations = rolePermissionMapper.selectList(new QueryWrapper<RolePermission>()
                    .eq("role_scope", roleScope)
                    .eq("role_code", roleCode));
        } catch (RuntimeException ex) {
            if (runtimeModeGuard != null && runtimeModeGuard.isRealMode()) {
                throw new com.aicode.saas.common.RuntimeDependencyUnavailableException("角色权限读取失败，请稍后重试");
            }
            return new ArrayList<>();
        }
        if (relations == null || relations.isEmpty()) {
            return new ArrayList<>();
        }
        List<String> result = new ArrayList<>();
        for (RolePermission relation : relations) {
            Permission permission = permissionMapper.selectOne(new QueryWrapper<Permission>()
                    .eq("permission_code", relation.getPermissionCode())
                    .eq("status", "active"));
            if (permission != null) {
                result.add(permission.getPermissionCode());
            }
        }
        return result;
    }

    /**
     * 真实模式要求授权事实来源可用，避免权限表故障时授予内置角色权限。
     */
    private void requireRuntimeDependency(Object dependency, String message) {
        if (runtimeModeGuard != null) {
            runtimeModeGuard.requireDependency(dependency, message);
        }
    }

    /**
     * 注入统一运行模式守卫，真实模式关闭权限和数据范围内置回落。
     */
    @Autowired(required = false)
    public void setRuntimeModeGuard(RuntimeModeGuard runtimeModeGuard) {
        this.runtimeModeGuard = runtimeModeGuard;
    }

    /**
     * 查询启用角色，平台维护授权时必须避免给不存在或停用角色写入关系。
     */
    private Role activeRole(String roleScope, String roleCode) {
        RoleMapper roleMapper = requiredRoleMapper();
        Role role = roleMapper.selectOne(new QueryWrapper<Role>()
                .eq("role_scope", roleScope)
                .eq("role_code", roleCode)
                .eq("status", "active"));
        if (role == null) {
            throw new IllegalArgumentException("角色不存在或已停用");
        }
        return role;
    }

    /**
     * 获取角色 Mapper，平台角色维护必须真实写入 sys_role 表。
     */
    private RoleMapper requiredRoleMapper() {
        RoleMapper roleMapper = roleMapperProvider.getIfAvailable();
        if (roleMapper == null) {
            throw new IllegalStateException("角色 Mapper 不可用，无法维护角色");
        }
        return roleMapper;
    }

    /**
     * 获取角色权限关系 Mapper，授权维护必须真实写入 sys_role_permission。
     */
    private RolePermissionMapper requiredRolePermissionMapper() {
        RolePermissionMapper rolePermissionMapper = rolePermissionMapperProvider.getIfAvailable();
        if (rolePermissionMapper == null) {
            throw new IllegalStateException("角色权限 Mapper 不可用，无法维护角色权限");
        }
        return rolePermissionMapper;
    }

    /**
     * 获取权限 Mapper，权限字典维护必须真实写入 sys_permission 表。
     */
    private PermissionMapper requiredPermissionMapper() {
        PermissionMapper permissionMapper = permissionMapperProvider.getIfAvailable();
        if (permissionMapper == null) {
            throw new IllegalStateException("权限 Mapper 不可用，无法维护权限字典");
        }
        return permissionMapper;
    }

    /**
     * 规范化权限编码集合，去掉空值并按请求顺序去重，保证最终授权集合稳定可审计。
     */
    private List<String> normalizePermissionCodes(List<String> permissionCodes) {
        Set<String> deduplicated = new LinkedHashSet<>();
        if (permissionCodes != null) {
            for (String permissionCode : permissionCodes) {
                String normalized = normalize(permissionCode, "");
                if (!normalized.isEmpty()) {
                    deduplicated.add(normalized);
                }
            }
        }
        return new ArrayList<>(deduplicated);
    }

    /**
     * 读取启用权限定义，权限不存在或停用时不允许写入角色关系。
     */
    private Map<String, Permission> activePermissions(List<String> permissionCodes) {
        PermissionMapper permissionMapper = permissionMapperProvider.getIfAvailable();
        if (permissionMapper == null) {
            throw new IllegalStateException("权限 Mapper 不可用，无法维护角色权限");
        }
        if (permissionCodes.isEmpty()) {
            return new LinkedHashMap<>();
        }
        List<Permission> permissions = permissionMapper.selectList(new QueryWrapper<Permission>()
                .in("permission_code", permissionCodes)
                .eq("status", "active"));
        Map<String, Permission> result = new HashMap<>();
        if (permissions != null) {
            for (Permission permission : permissions) {
                result.put(permission.getPermissionCode(), permission);
            }
        }
        return result;
    }

    /**
     * 仅读取真实角色权限关系，不回落内置权限，避免平台授权摘要掩盖数据库中的实际配置。
     */
    private List<String> persistedPermissionCodesWithoutFallback(String roleScope, String roleCode) {
        RolePermissionMapper rolePermissionMapper = rolePermissionMapperProvider.getIfAvailable();
        PermissionMapper permissionMapper = permissionMapperProvider.getIfAvailable();
        if (rolePermissionMapper == null || permissionMapper == null) {
            return new ArrayList<>();
        }
        List<RolePermission> relations = rolePermissionMapper.selectList(new QueryWrapper<RolePermission>()
                .eq("role_scope", roleScope)
                .eq("role_code", roleCode));
        if (relations == null || relations.isEmpty()) {
            return new ArrayList<>();
        }
        List<String> relationCodes = new ArrayList<>();
        for (RolePermission relation : relations) {
            relationCodes.add(relation.getPermissionCode());
        }
        return relationCodes;
    }

    /**
     * 校验请求中的每个权限编码都来自启用权限表，避免前端伪造不存在的权限。
     */
    private void ensureAllPermissionsActive(List<String> permissionCodes, Map<String, Permission> activePermissions) {
        for (String permissionCode : permissionCodes) {
            if (!activePermissions.containsKey(permissionCode)) {
                throw new IllegalArgumentException("权限编码不存在或已停用：" + permissionCode);
            }
        }
    }

    /**
     * 按权限编码查询权限展示信息，用于角色摘要返回可读的权限名称和分组。
     */
    private List<Map<String, Object>> permissionRows(List<String> permissionCodes) {
        PermissionMapper permissionMapper = permissionMapperProvider.getIfAvailable();
        if (permissionMapper == null || permissionCodes.isEmpty()) {
            return new ArrayList<>();
        }
        List<Permission> permissions = permissionMapper.selectList(new QueryWrapper<Permission>()
                .in("permission_code", permissionCodes));
        Map<String, Permission> byCode = new HashMap<>();
        if (permissions != null) {
            for (Permission permission : permissions) {
                byCode.put(permission.getPermissionCode(), permission);
            }
        }
        return permissionRows(permissionCodes, byCode);
    }

    /**
     * 将权限模型转换为接口返回行，并保持权限编码顺序与授权集合一致。
     */
    private List<Map<String, Object>> permissionRows(List<String> permissionCodes, Map<String, Permission> permissions) {
        List<Map<String, Object>> rows = new ArrayList<>();
        for (String permissionCode : permissionCodes) {
            Permission permission = permissions.get(permissionCode);
            if (permission != null) {
                Map<String, Object> row = permissionRow(permission);
                if (!Boolean.TRUE.equals(row.get("assignable"))) {
                    row.put("historical", true);
                }
                rows.add(row);
            } else {
                rows.add(historicalPermissionRow(permissionCode));
            }
        }
        return rows;
    }

    /**
     * 将权限定义按分组和编码排序后转换为接口行，保证前端每次渲染顺序稳定。
     */
    private List<Map<String, Object>> sortedPermissionRows(Iterable<Permission> permissions) {
        List<Permission> sorted = new ArrayList<>();
        for (Permission permission : permissions) {
            if (permission != null) {
                sorted.add(permission);
            }
        }
        sorted.sort(Comparator
                .comparing((Permission permission) -> normalize(permission.getPermissionGroup(), "其他权限"))
                .thenComparing(permission -> normalize(permission.getPermissionCode(), "")));
        List<Map<String, Object>> rows = new ArrayList<>();
        for (Permission permission : sorted) {
            rows.add(permissionRow(permission));
        }
        return rows;
    }

    /**
     * 将权限模型转换为前端可展示字段，不返回数据库主键、状态或其他非必要字段。
     */
    private Map<String, Object> permissionRow(Permission permission) {
        Map<String, Object> row = new LinkedHashMap<>();
        row.put("permissionCode", permission.getPermissionCode());
        row.put("permissionName", permission.getPermissionName());
        row.put("permissionGroup", permission.getPermissionGroup());
        row.put("permissionDescription", permission.getPermissionGroup());
        row.put("status", normalize(permission.getStatus(), "active"));
        row.put("assignable", "active".equals(normalize(permission.getStatus(), "active")));
        return row;
    }

    /**
     * 将历史关系中已缺失的权限编码转换为可见行，帮助运营识别旧授权残留而不是误判为未授权。
     */
    private Map<String, Object> historicalPermissionRow(String permissionCode) {
        Map<String, Object> row = new LinkedHashMap<>();
        row.put("permissionCode", permissionCode);
        row.put("permissionName", "历史未知/停用项");
        row.put("permissionGroup", "历史权限");
        row.put("permissionDescription", "历史权限");
        row.put("status", "inactive");
        row.put("assignable", false);
        row.put("historical", true);
        return row;
    }

    /**
     * 将角色模型转换为平台接口返回行，明确暴露状态供前端禁用停用角色授权按钮。
     */
    private Map<String, Object> roleRow(Role role) {
        Map<String, Object> row = new LinkedHashMap<>();
        row.put("roleCode", role.getRoleCode());
        row.put("roleName", role.getRoleName());
        row.put("roleScope", role.getRoleScope());
        row.put("status", role.getStatus());
        row.put("builtIn", role.getBuiltIn());
        row.put("permissionCodes", new ArrayList<>());
        row.put("permissions", new ArrayList<>());
        return row;
    }

    /**
     * 数据库角色表不可用时返回内置角色摘要，保证演示环境仍能查看平台授权语义。
     */
    private List<Map<String, Object>> fallbackRolePermissionSummaries(String roleScope) {
        List<Map<String, Object>> summaries = new ArrayList<>();
        for (Map.Entry<String, List<String>> entry : fallbackPermissions.entrySet()) {
            String[] parts = entry.getKey().split(":", 2);
            if (parts.length == 2 && parts[0].equals(roleScope)) {
                Map<String, Object> row = new LinkedHashMap<>();
                row.put("roleScope", parts[0]);
                row.put("roleCode", parts[1]);
                row.put("roleName", parts[1]);
                row.put("status", "active");
                row.put("builtIn", 1);
                row.put("permissionCodes", new ArrayList<>(entry.getValue()));
                row.put("permissions", new ArrayList<>());
                summaries.add(row);
            }
        }
        return summaries;
    }

    /**
     * 校验角色范围，只允许维护平台和租户两类角色，避免写入无业务语义的范围。
     */
    private void ensureRoleScope(String roleScope) {
        if (!"platform".equals(roleScope) && !"tenant".equals(roleScope)) {
            throw new IllegalArgumentException("角色范围不合法");
        }
    }

    /**
     * 校验角色状态，只允许启用或停用，避免前端提交任意状态污染角色字典。
     */
    private void ensureRoleStatus(String status) {
        if (!"active".equals(status) && !"inactive".equals(status)) {
            throw new IllegalArgumentException("角色状态不合法");
        }
    }

    /**
     * 校验权限状态，只允许启用或停用，避免权限字典被任意状态污染。
     */
    private void ensurePermissionStatus(String status) {
        if (!"active".equals(status) && !"inactive".equals(status)) {
            throw new IllegalArgumentException("权限状态只能是 active 或 inactive");
        }
    }

    /**
     * 校验新增权限编码格式，权限编码是前后端契约，新增时必须使用小写点分段格式。
     */
    private void ensurePermissionCodeFormat(String permissionCode) {
        if (!permissionCode.matches("[a-z][a-z0-9]*(\\.[a-z][a-z0-9]*)+")) {
            throw new IllegalArgumentException("权限编码格式不合法");
        }
    }

    /**
     * 写入平台 RBAC 变更审计，平台级操作不绑定租户编号。
     */
    private void writePlatformAuditLog(Long actorUserId, String action, String detail) {
        AuditLogMapper auditLogMapper = auditLogMapperProvider.getIfAvailable();
        if (auditLogMapper != null) {
            auditLogMapper.insert(new AuditLog(null, null, actorUserId, action, detail));
        }
    }

    /**
     * 注册迁移期内置权限，保证真实权限表上线前接口仍能表达明确 RBAC 语义。
     */
    private void registerFallback(String roleScope, String roleCode, String... permissions) {
        fallbackPermissions.put(permissionKey(roleScope, roleCode), Arrays.asList(permissions));
    }

    /**
     * 注册内置权限字典，真实权限表不可用时仍能支撑平台授权页面展示。
     */
    private void registerFallbackPermission(String permissionCode, String permissionName, String permissionGroup) {
        fallbackPermissionDefinitions.put(permissionCode,
                new Permission(null, permissionCode, permissionName, permissionGroup));
    }

    /**
     * 注册内置角色数据范围，供真实角色表缺失或旧库未升级时使用。
     */
    private void registerFallbackDataScope(String roleScope, String roleCode, String dataScope) {
        fallbackDataScopes.put(permissionKey(roleScope, roleCode), dataScope);
    }

    /**
     * 校验数据范围枚举，避免脏配置扩大 CRM 读取边界。
     */
    private void ensureDataScope(String dataScope) {
        if (!"self".equals(dataScope) && !"department".equals(dataScope)
                && !"department_and_children".equals(dataScope) && !"all".equals(dataScope)) {
            throw new IllegalArgumentException("角色数据范围不合法");
        }
    }

    /**
     * 真实角色表存在且角色已停用时立即拒绝，避免历史权限关系继续授予平台能力。
     */
    private void ensureRoleActiveIfPersisted(String roleScope, String roleCode) {
        RoleMapper roleMapper = roleMapperProvider.getIfAvailable();
        if (roleMapper == null) {
            return;
        }
        try {
            Role role = roleMapper.selectOne(new QueryWrapper<Role>()
                    .eq("role_scope", normalize(roleScope, "tenant"))
                    .eq("role_code", normalize(roleCode, "member")));
            if (role != null && !"active".equals(role.getStatus())) {
                throw new AccessDeniedException("当前角色已停用");
            }
        } catch (AccessDeniedException ex) {
            throw ex;
        } catch (RuntimeException ex) {
            // 旧库或无数据库测试环境无法读取角色表时继续使用现有权限兜底。
        }
    }

    /**
     * 拼接后台范围和角色编码，避免不同后台角色编码互相冲突。
     */
    private String permissionKey(String roleScope, String roleCode) {
        return roleScope + ":" + roleCode;
    }

    /**
     * 规范化角色字段，空值使用默认值，避免权限摘要出现 null。
     */
    private String normalize(String value, String defaultValue) {
        if (value == null || value.trim().isEmpty()) {
            return defaultValue;
        }
        return value.trim();
    }
}
