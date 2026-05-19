package com.aicode.saas;

import com.aicode.saas.module.audit.mapper.AuditLogMapper;
import com.aicode.saas.module.audit.model.AuditLog;
import com.aicode.saas.module.rbac.mapper.PermissionMapper;
import com.aicode.saas.module.rbac.mapper.RoleMapper;
import com.aicode.saas.module.rbac.mapper.RolePermissionMapper;
import com.aicode.saas.module.rbac.model.Permission;
import com.aicode.saas.module.rbac.model.Role;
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
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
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
        RbacPermissionService service = new RbacPermissionService(emptyProvider(), emptyProvider(),
                emptyProvider(), emptyProvider());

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
        RbacPermissionService service = new RbacPermissionService(emptyProvider(), emptyProvider(),
                emptyProvider(), emptyProvider());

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
        RbacPermissionService service = new RbacPermissionService(rolePermissionProvider, permissionProvider,
                emptyProvider(), emptyProvider());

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
        RbacPermissionService service = new RbacPermissionService(rolePermissionProvider, permissionProvider,
                emptyProvider(), emptyProvider());

        List<String> permissions = service.permissionCodes("tenant", "admin");

        assertEquals(2, permissions.size());
        assertEquals("crm.manage", permissions.get(0));
        assertEquals("member.manage", permissions.get(1));
    }

    /**
     * 验证平台角色权限摘要优先读取真实角色、权限和授权关系表，供平台运营维护授权前核对现状。
     */
    @Test
    @SuppressWarnings("unchecked")
    void shouldListPlatformRolePermissionSummariesFromMappers() {
        RoleMapper roleMapper = mock(RoleMapper.class);
        RolePermissionMapper rolePermissionMapper = mock(RolePermissionMapper.class);
        PermissionMapper permissionMapper = mock(PermissionMapper.class);
        ObjectProvider<RoleMapper> roleProvider = mock(ObjectProvider.class);
        ObjectProvider<RolePermissionMapper> rolePermissionProvider = mock(ObjectProvider.class);
        ObjectProvider<PermissionMapper> permissionProvider = mock(ObjectProvider.class);
        when(roleProvider.getIfAvailable()).thenReturn(roleMapper);
        when(rolePermissionProvider.getIfAvailable()).thenReturn(rolePermissionMapper);
        when(permissionProvider.getIfAvailable()).thenReturn(permissionMapper);
        when(roleMapper.selectList(any(QueryWrapper.class))).thenReturn(Arrays.asList(
                new Role(10L, "platform_admin", "平台管理员", "platform")
        ));
        when(rolePermissionMapper.selectList(any(QueryWrapper.class))).thenReturn(Arrays.asList(
                new RolePermission(20L, "platform_admin", "platform", "platform.tenant.manage"),
                new RolePermission(21L, "platform_admin", "platform", "platform.audit.view")
        ));
        when(permissionMapper.selectList(any(QueryWrapper.class))).thenReturn(Arrays.asList(
                new Permission(30L, "platform.tenant.manage", "租户管理", "平台"),
                new Permission(31L, "platform.audit.view", "审计查看", "平台")
        ));
        RbacPermissionService service = new RbacPermissionService(rolePermissionProvider, permissionProvider,
                roleProvider, emptyProvider());

        List<Map<String, Object>> summaries = service.rolePermissionSummaries("platform");

        assertEquals(1, summaries.size());
        assertEquals("platform_admin", summaries.get(0).get("roleCode"));
        assertEquals("平台管理员", summaries.get(0).get("roleName"));
        assertEquals(Arrays.asList("platform.tenant.manage", "platform.audit.view"),
                summaries.get(0).get("permissionCodes"));
        assertEquals(2, ((List<Map<String, Object>>) summaries.get(0).get("permissions")).size());
    }

    /**
     * 验证权限字典接口优先读取启用权限定义，并按分组和权限编码稳定排序，供前端渲染完整可授权选项。
     */
    @Test
    void shouldListActivePermissionDictionaryFromMappersInStableOrder() {
        PermissionMapper permissionMapper = mock(PermissionMapper.class);
        ObjectProvider<PermissionMapper> permissionProvider = mock(ObjectProvider.class);
        when(permissionProvider.getIfAvailable()).thenReturn(permissionMapper);
        when(permissionMapper.selectList(any(QueryWrapper.class))).thenReturn(Arrays.asList(
                new Permission(2L, "crm.lead.manage", "线索管理", "crm"),
                new Permission(1L, "billing.manage", "订阅账单管理", "billing"),
                new Permission(3L, "crm.customer.manage", "客户管理", "crm")
        ));
        RbacPermissionService service = new RbacPermissionService(emptyProvider(), permissionProvider,
                emptyProvider(), emptyProvider());

        List<Map<String, Object>> permissions = service.permissionDictionary();

        assertEquals(3, permissions.size());
        assertEquals("billing.manage", permissions.get(0).get("permissionCode"));
        assertEquals("crm.customer.manage", permissions.get(1).get("permissionCode"));
        assertEquals("crm.lead.manage", permissions.get(2).get("permissionCode"));
        assertEquals("订阅账单管理", permissions.get(0).get("permissionName"));
        assertEquals("billing", permissions.get(0).get("permissionGroup"));
    }

    /**
     * 验证权限表查询异常时回落内置权限字典，避免演示环境数据库未初始化导致平台页面崩溃。
     */
    @Test
    void shouldFallbackPermissionDictionaryWhenMapperQueryFails() {
        PermissionMapper permissionMapper = mock(PermissionMapper.class);
        ObjectProvider<PermissionMapper> permissionProvider = mock(ObjectProvider.class);
        when(permissionProvider.getIfAvailable()).thenReturn(permissionMapper);
        when(permissionMapper.selectList(any(QueryWrapper.class))).thenThrow(new RuntimeException("sys_permission missing"));
        RbacPermissionService service = new RbacPermissionService(emptyProvider(), permissionProvider,
                emptyProvider(), emptyProvider());

        List<Map<String, Object>> permissions = service.permissionDictionary();

        assertTrue(permissions.stream()
                .anyMatch(permission -> "platform.audit.view".equals(permission.get("permissionCode"))));
        assertTrue(permissions.stream()
                .anyMatch(permission -> "crm.lead.manage".equals(permission.get("permissionCode"))));
    }

    /**
     * 验证平台更新角色授权时只接受已启用权限编码，采用删除后重建关系的方式保持授权集合准确，并写入审计。
     */
    @Test
    void shouldReplaceRolePermissionsAndWritePlatformAuditLog() {
        RoleMapper roleMapper = mock(RoleMapper.class);
        PermissionMapper permissionMapper = mock(PermissionMapper.class);
        RolePermissionMapper rolePermissionMapper = mock(RolePermissionMapper.class);
        AuditLogMapper auditLogMapper = mock(AuditLogMapper.class);
        ObjectProvider<RoleMapper> roleProvider = mock(ObjectProvider.class);
        ObjectProvider<PermissionMapper> permissionProvider = mock(ObjectProvider.class);
        ObjectProvider<RolePermissionMapper> rolePermissionProvider = mock(ObjectProvider.class);
        ObjectProvider<AuditLogMapper> auditProvider = mock(ObjectProvider.class);
        when(roleProvider.getIfAvailable()).thenReturn(roleMapper);
        when(permissionProvider.getIfAvailable()).thenReturn(permissionMapper);
        when(rolePermissionProvider.getIfAvailable()).thenReturn(rolePermissionMapper);
        when(auditProvider.getIfAvailable()).thenReturn(auditLogMapper);
        when(roleMapper.selectOne(any(QueryWrapper.class))).thenReturn(
                new Role(10L, "platform_operator", "平台运营", "platform")
        );
        when(permissionMapper.selectList(any(QueryWrapper.class))).thenReturn(Arrays.asList(
                new Permission(30L, "platform.tenant.manage", "租户管理", "平台"),
                new Permission(31L, "platform.audit.view", "审计查看", "平台")
        ));
        RbacPermissionService service = new RbacPermissionService(rolePermissionProvider, permissionProvider,
                roleProvider, auditProvider);

        Map<String, Object> result = service.updateRolePermissions(2L, "platform", "platform_operator",
                Arrays.asList("platform.audit.view", "platform.tenant.manage", "platform.audit.view"));

        assertEquals("platform_operator", result.get("roleCode"));
        assertEquals(Arrays.asList("platform.audit.view", "platform.tenant.manage"), result.get("permissionCodes"));
        verify(rolePermissionMapper).delete(any(QueryWrapper.class));
        verify(rolePermissionMapper, times(2)).insert(any(RolePermission.class));
        verify(auditLogMapper).insert(any(AuditLog.class));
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
