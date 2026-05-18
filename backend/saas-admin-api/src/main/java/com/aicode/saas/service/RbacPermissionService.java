package com.aicode.saas.service;

import com.aicode.saas.module.rbac.mapper.PermissionMapper;
import com.aicode.saas.module.rbac.mapper.RolePermissionMapper;
import com.aicode.saas.module.rbac.model.Permission;
import com.aicode.saas.module.rbac.model.RolePermission;
import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * RBAC 权限服务，优先读取真实权限表，数据库未初始化时返回内置角色权限兜底。
 */
@Service
public class RbacPermissionService {
    private final ObjectProvider<RolePermissionMapper> rolePermissionMapperProvider;
    private final ObjectProvider<PermissionMapper> permissionMapperProvider;
    private final Map<String, List<String>> fallbackPermissions = new LinkedHashMap<>();

    /**
     * 注入角色权限和权限 Mapper，构造内置租户/平台角色权限作为迁移期兜底。
     */
    public RbacPermissionService(ObjectProvider<RolePermissionMapper> rolePermissionMapperProvider,
                                 ObjectProvider<PermissionMapper> permissionMapperProvider) {
        this.rolePermissionMapperProvider = rolePermissionMapperProvider;
        this.permissionMapperProvider = permissionMapperProvider;
        registerFallback("tenant", "owner", "tenant.profile.manage", "member.manage", "crm.manage",
                "crm.lead.manage", "crm.customer.manage", "crm.follow.manage", "crm.assignment.manage",
                "billing.manage", "customer.export", "dashboard.view");
        registerFallback("tenant", "admin", "tenant.profile.manage", "member.manage", "crm.manage",
                "crm.lead.manage", "crm.customer.manage", "crm.follow.manage", "crm.assignment.manage",
                "customer.export", "dashboard.view");
        registerFallback("tenant", "member", "crm.lead.manage", "crm.customer.manage",
                "crm.follow.manage", "dashboard.view");
        registerFallback("platform", "platform_admin", "platform.tenant.manage", "platform.user.manage",
                "platform.order.manage", "platform.plan.manage", "platform.audit.view");
        registerFallback("platform", "platform_operator", "platform.tenant.manage", "platform.order.manage",
                "platform.audit.view");
    }

    /**
     * 查询指定后台范围和角色的权限编码，真实权限表不可用或未配置时使用内置权限。
     */
    public List<String> permissionCodes(String roleScope, String roleCode) {
        String normalizedScope = normalize(roleScope, "tenant");
        String normalizedRole = normalize(roleCode, "member");
        List<String> persistedPermissions = persistedPermissionCodes(normalizedScope, normalizedRole);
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
        return data;
    }

    /**
     * 校验指定角色是否具备目标权限，关键租户操作必须在服务端完成最终权限判断。
     */
    public void requirePermission(String roleScope, String roleCode, String permissionCode) {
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
        return permissionCode != null && permissionCode.startsWith("crm.") && permissions.contains("crm.manage");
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
        if (permissions.contains("crm.assignment.manage") || permissions.contains("crm.manage")) {
            crmButtons.add("crm.lead.assign");
        }
        if (permissions.contains("customer.export")) {
            crmButtons.add("crm.customer.export");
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
        if (rolePermissionMapper == null || permissionMapper == null) {
            return new ArrayList<>();
        }
        List<RolePermission> relations = rolePermissionMapper.selectList(new QueryWrapper<RolePermission>()
                .eq("role_scope", roleScope)
                .eq("role_code", roleCode));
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
     * 注册迁移期内置权限，保证真实权限表上线前接口仍能表达明确 RBAC 语义。
     */
    private void registerFallback(String roleScope, String roleCode, String... permissions) {
        fallbackPermissions.put(permissionKey(roleScope, roleCode), Arrays.asList(permissions));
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
