package com.aicode.saas;

import com.aicode.saas.module.rbac.mapper.PermissionMapper;
import com.aicode.saas.module.rbac.mapper.RolePermissionMapper;
import com.aicode.saas.module.rbac.model.Permission;
import com.aicode.saas.module.rbac.model.RolePermission;
import com.aicode.saas.service.RbacPermissionService;
import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.ObjectProvider;

import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

/**
 * RBAC 权限服务测试，验证内置权限兜底和真实权限表查询语义。
 */
class RbacPermissionServiceTest {

    /**
     * 验证数据库未初始化时，owner 仍拥有成员、CRM、套餐和导出等内置权限。
     */
    @Test
    void shouldReturnFallbackPermissionsForTenantOwner() {
        RbacPermissionService service = new RbacPermissionService(emptyProvider(), emptyProvider());

        Map<String, Object> data = service.currentPermissions("tenant", "owner");

        assertEquals("tenant", data.get("roleScope"));
        assertEquals("owner", data.get("roleCode"));
        List<String> permissions = (List<String>) data.get("permissions");
        assertTrue(permissions.contains("member.manage"));
        assertTrue(permissions.contains("crm.lead.manage"));
        assertTrue(permissions.contains("crm.customer.manage"));
        assertTrue(permissions.contains("crm.follow.manage"));
        assertTrue(permissions.contains("crm.assignment.manage"));
        assertTrue(permissions.contains("billing.manage"));
        assertTrue(permissions.contains("customer.export"));
    }

    /**
     * 验证当前权限摘要会从已有权限码推导按钮权限分组，owner、admin 和 member 呈现不同按钮集合。
     */
    @Test
    @SuppressWarnings("unchecked")
    void shouldDeriveButtonPermissionsForTenantRoles() {
        RbacPermissionService service = new RbacPermissionService(emptyProvider(), emptyProvider());

        Map<String, List<String>> ownerButtons = (Map<String, List<String>>)
                service.currentPermissions("tenant", "owner").get("buttonPermissions");
        Map<String, List<String>> adminButtons = (Map<String, List<String>>)
                service.currentPermissions("tenant", "admin").get("buttonPermissions");
        Map<String, List<String>> memberButtons = (Map<String, List<String>>)
                service.currentPermissions("tenant", "member").get("buttonPermissions");

        assertNotNull(ownerButtons);
        assertNotNull(adminButtons);
        assertNotNull(memberButtons);
        assertEquals(Arrays.asList("member.invite", "member.status", "member.role"), ownerButtons.get("member"));
        assertTrue(ownerButtons.get("crm").contains("crm.lead.assign"));
        assertTrue(ownerButtons.get("crm").contains("crm.customer.export"));
        assertEquals(Arrays.asList("member.invite", "member.status", "member.role"), adminButtons.get("member"));
        assertTrue(adminButtons.get("crm").contains("crm.lead.assign"));
        assertTrue(adminButtons.get("crm").contains("crm.customer.export"));
        assertFalse(memberButtons.containsKey("member"));
        assertFalse(memberButtons.getOrDefault("crm", Collections.emptyList()).contains("crm.lead.assign"));
        assertFalse(memberButtons.getOrDefault("crm", Collections.emptyList()).contains("crm.customer.export"));
    }

    /**
     * 验证旧数据库只有 crm.manage 时，仍可覆盖新拆分出的 CRM 细粒度权限。
     */
    @Test
    void shouldAllowLegacyCrmPermissionToCoverFineGrainedCrmPermissions() {
        RolePermissionMapper rolePermissionMapper = mock(RolePermissionMapper.class);
        PermissionMapper permissionMapper = mock(PermissionMapper.class);
        ObjectProvider<RolePermissionMapper> rolePermissionProvider = mock(ObjectProvider.class);
        ObjectProvider<PermissionMapper> permissionProvider = mock(ObjectProvider.class);
        when(rolePermissionProvider.getIfAvailable()).thenReturn(rolePermissionMapper);
        when(permissionProvider.getIfAvailable()).thenReturn(permissionMapper);
        when(rolePermissionMapper.selectList(any(QueryWrapper.class))).thenReturn(Arrays.asList(
                new RolePermission(1L, "legacy_member", "tenant", "crm.manage")
        ));
        when(permissionMapper.selectOne(any(QueryWrapper.class)))
                .thenReturn(new Permission(1L, "crm.manage", "CRM 管理", "CRM"));
        RbacPermissionService service = new RbacPermissionService(rolePermissionProvider, permissionProvider);

        service.requirePermission("tenant", "legacy_member", "crm.lead.manage");
        service.requirePermission("tenant", "legacy_member", "crm.customer.manage");
        service.requirePermission("tenant", "legacy_member", "crm.follow.manage");
    }

    /**
     * 验证真实角色权限表可覆盖内置权限，且只返回仍启用的权限定义。
     */
    @Test
    @SuppressWarnings("unchecked")
    void shouldLoadPermissionsFromMappersWhenAvailable() {
        RolePermissionMapper rolePermissionMapper = mock(RolePermissionMapper.class);
        PermissionMapper permissionMapper = mock(PermissionMapper.class);
        ObjectProvider<RolePermissionMapper> rolePermissionProvider = mock(ObjectProvider.class);
        ObjectProvider<PermissionMapper> permissionProvider = mock(ObjectProvider.class);
        when(rolePermissionProvider.getIfAvailable()).thenReturn(rolePermissionMapper);
        when(permissionProvider.getIfAvailable()).thenReturn(permissionMapper);
        when(rolePermissionMapper.selectList(any(QueryWrapper.class))).thenReturn(Arrays.asList(
                new RolePermission(1L, "admin", "tenant", "crm.manage"),
                new RolePermission(2L, "admin", "tenant", "member.manage")
        ));
        when(permissionMapper.selectOne(any(QueryWrapper.class)))
                .thenReturn(new Permission(1L, "crm.manage", "CRM 管理", "CRM"))
                .thenReturn(new Permission(2L, "member.manage", "成员管理", "成员"));
        RbacPermissionService service = new RbacPermissionService(rolePermissionProvider, permissionProvider);

        List<String> permissions = service.permissionCodes("tenant", "admin");

        assertEquals(2, permissions.size());
        assertEquals("crm.manage", permissions.get(0));
        assertEquals("member.manage", permissions.get(1));
    }

    /**
     * 构造空 ObjectProvider，模拟数据库 Mapper 不存在的演示环境。
     */
    @SuppressWarnings("unchecked")
    private <T> ObjectProvider<T> emptyProvider() {
        ObjectProvider<T> provider = mock(ObjectProvider.class);
        when(provider.getIfAvailable()).thenReturn(null);
        return provider;
    }
}
