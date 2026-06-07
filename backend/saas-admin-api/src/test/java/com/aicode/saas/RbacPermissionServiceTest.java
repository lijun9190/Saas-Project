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
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentCaptor.forClass;
import org.mockito.ArgumentCaptor;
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
        assertTrue(permissions.contains("crm.customer.transfer"));
        assertTrue(permissions.contains("crm.contract.amount.edit"));
        assertTrue(permissions.contains("crm.import.manage"));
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
        assertTrue(ownerButtons.get("crm").contains("crm.lead.create"));
        assertTrue(ownerButtons.get("crm").contains("crm.lead.convert"));
        assertTrue(ownerButtons.get("crm").contains("crm.customer.create"));
        assertTrue(ownerButtons.get("crm").contains("crm.customer.update"));
        assertTrue(ownerButtons.get("crm").contains("crm.customer.delete"));
        assertTrue(ownerButtons.get("crm").contains("crm.contact.manage"));
        assertTrue(ownerButtons.get("crm").contains("crm.contact.import"));
        assertTrue(ownerButtons.get("crm").contains("crm.contact.export"));
        assertTrue(ownerButtons.get("crm").contains("crm.customer.export"));
        assertTrue(ownerButtons.get("crm").contains("crm.customer.transfer"));
        assertTrue(ownerButtons.get("crm").contains("crm.attachment.delete"));
        assertTrue(ownerButtons.get("crm").contains("crm.contract.amount.edit"));
        assertTrue(ownerButtons.get("crm").contains("crm.contract.void"));
        assertTrue(ownerButtons.get("crm").contains("crm.approval.approve"));
        assertTrue(ownerButtons.get("crm").contains("crm.metrics.amount.view"));
        assertTrue(ownerButtons.get("crm").contains("crm.import.upload"));
        assertEquals(Arrays.asList("member.invite", "member.status", "member.role"), adminButtons.get("member"));
        assertTrue(adminButtons.get("crm").contains("crm.lead.assign"));
        assertTrue(adminButtons.get("crm").contains("crm.lead.create"));
        assertTrue(adminButtons.get("crm").contains("crm.lead.convert"));
        assertTrue(adminButtons.get("crm").contains("crm.customer.create"));
        assertTrue(adminButtons.get("crm").contains("crm.customer.update"));
        assertTrue(adminButtons.get("crm").contains("crm.customer.delete"));
        assertTrue(adminButtons.get("crm").contains("crm.contact.manage"));
        assertTrue(adminButtons.get("crm").contains("crm.contact.import"));
        assertTrue(adminButtons.get("crm").contains("crm.contact.export"));
        assertTrue(adminButtons.get("crm").contains("crm.customer.export"));
        assertTrue(adminButtons.get("crm").contains("crm.customer.transfer"));
        assertTrue(adminButtons.get("crm").contains("crm.attachment.delete"));
        assertTrue(adminButtons.get("crm").contains("crm.contract.amount.edit"));
        assertTrue(adminButtons.get("crm").contains("crm.contract.void"));
        assertTrue(adminButtons.get("crm").contains("crm.approval.approve"));
        assertTrue(adminButtons.get("crm").contains("crm.metrics.amount.view"));
        assertTrue(adminButtons.get("crm").contains("crm.import.upload"));
        assertFalse(memberButtons.containsKey("member"));
        assertTrue(memberButtons.get("crm").contains("crm.lead.create"));
        assertTrue(memberButtons.get("crm").contains("crm.lead.convert"));
        assertTrue(memberButtons.get("crm").contains("crm.customer.create"));
        assertTrue(memberButtons.get("crm").contains("crm.customer.update"));
        assertTrue(memberButtons.get("crm").contains("crm.customer.delete"));
        assertTrue(memberButtons.get("crm").contains("crm.contact.manage"));
        assertTrue(memberButtons.get("crm").contains("crm.contact.import"));
        assertFalse(memberButtons.getOrDefault("crm", Collections.emptyList()).contains("crm.contact.export"));
        assertFalse(memberButtons.getOrDefault("crm", Collections.emptyList()).contains("crm.lead.assign"));
        assertFalse(memberButtons.getOrDefault("crm", Collections.emptyList()).contains("crm.customer.export"));
        assertFalse(memberButtons.getOrDefault("crm", Collections.emptyList()).contains("crm.import.upload"));
    }

    /**
     * 验证租户内置角色拥有稳定的数据范围兜底，避免角色表未初始化时读取权限扩大。
     */
    @Test
    void shouldReturnFallbackDataScopesForTenantRoles() {
        RbacPermissionService service = new RbacPermissionService(emptyProvider(), emptyProvider(),
                emptyProvider(), emptyProvider());

        assertEquals("all", service.dataScope("tenant", "owner"));
        assertEquals("all", service.dataScope("tenant", "admin"));
        assertEquals("self", service.dataScope("tenant", "member"));
        assertEquals("department_and_children", service.dataScope("tenant", "department_manager"));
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
        service.requirePermission("tenant", "legacy_member", "crm.contract.void");
        service.requirePermission("tenant", "legacy_member", "crm.metrics.amount.view");
        service.requirePermission("tenant", "legacy_member", "crm.import.manage");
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
        Permission inactivePermission = new Permission(4L, "crm.assignment.manage", "线索分配", "crm");
        inactivePermission.changeDefinition("线索分配", "crm", "inactive");
        when(permissionMapper.selectList(any(QueryWrapper.class))).thenReturn(Arrays.asList(
                new Permission(2L, "crm.lead.manage", "线索管理", "crm"),
                new Permission(1L, "billing.manage", "订阅账单管理", "billing"),
                new Permission(3L, "crm.customer.manage", "客户管理", "crm"),
                inactivePermission
        ));
        RbacPermissionService service = new RbacPermissionService(emptyProvider(), permissionProvider,
                emptyProvider(), emptyProvider());

        List<Map<String, Object>> permissions = service.permissionDictionary();

        assertEquals(4, permissions.size());
        assertEquals("billing.manage", permissions.get(0).get("permissionCode"));
        assertEquals("active", permissions.get(0).get("status"));
        assertEquals("crm.assignment.manage", permissions.get(1).get("permissionCode"));
        assertEquals("inactive", permissions.get(1).get("status"));
        assertEquals(Boolean.FALSE, permissions.get(1).get("assignable"));
        assertEquals("crm.customer.manage", permissions.get(2).get("permissionCode"));
        assertEquals("crm.lead.manage", permissions.get(3).get("permissionCode"));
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
     * 验证平台可维护权限名称、描述分组和启停用状态，状态只允许 active/inactive，并写入脱敏审计。
     */
    @Test
    void shouldUpdatePermissionDefinitionStatusAndWriteAuditLogWithoutSensitiveDetail() {
        PermissionMapper permissionMapper = mock(PermissionMapper.class);
        AuditLogMapper auditLogMapper = mock(AuditLogMapper.class);
        ObjectProvider<PermissionMapper> permissionProvider = mock(ObjectProvider.class);
        ObjectProvider<AuditLogMapper> auditProvider = mock(ObjectProvider.class);
        when(permissionProvider.getIfAvailable()).thenReturn(permissionMapper);
        when(auditProvider.getIfAvailable()).thenReturn(auditLogMapper);
        when(permissionMapper.selectOne(any(QueryWrapper.class))).thenReturn(
                new Permission(31L, "platform.audit.view", "审计查看", "platform")
        );
        RbacPermissionService service = new RbacPermissionService(emptyProvider(), permissionProvider,
                emptyProvider(), auditProvider);

        Map<String, Object> result = service.updatePermissionDefinition(8L, "platform.audit.view",
                mapOfPermission("审计日志查看", "平台审计", "inactive"));

        ArgumentCaptor<Permission> permissionCaptor = forClass(Permission.class);
        ArgumentCaptor<AuditLog> auditCaptor = forClass(AuditLog.class);
        verify(permissionMapper).updateById(permissionCaptor.capture());
        verify(auditLogMapper).insert(auditCaptor.capture());
        assertEquals("审计日志查看", permissionCaptor.getValue().getPermissionName());
        assertEquals("平台审计", permissionCaptor.getValue().getPermissionGroup());
        assertEquals("inactive", permissionCaptor.getValue().getStatus());
        assertEquals("inactive", result.get("status"));
        assertEquals(Boolean.FALSE, result.get("assignable"));
        assertEquals("rbac.permission_updated", auditCaptor.getValue().getAction());
        assertFalse(auditCaptor.getValue().getDetail().toLowerCase().contains("password"));
        assertFalse(auditCaptor.getValue().getDetail().toLowerCase().contains("token"));
        assertFalse(auditCaptor.getValue().getDetail().contains("密钥"));
    }

    /**
     * 验证平台可新增权限字典项，权限编码唯一、默认启用，并写入不含敏感信息的审计日志。
     */
    @Test
    void shouldCreatePermissionDefinitionAndWriteAuditLogWithoutSensitiveDetail() {
        PermissionMapper permissionMapper = mock(PermissionMapper.class);
        AuditLogMapper auditLogMapper = mock(AuditLogMapper.class);
        ObjectProvider<PermissionMapper> permissionProvider = mock(ObjectProvider.class);
        ObjectProvider<AuditLogMapper> auditProvider = mock(ObjectProvider.class);
        when(permissionProvider.getIfAvailable()).thenReturn(permissionMapper);
        when(auditProvider.getIfAvailable()).thenReturn(auditLogMapper);
        when(permissionMapper.selectOne(any(QueryWrapper.class))).thenReturn(null);
        RbacPermissionService service = new RbacPermissionService(emptyProvider(), permissionProvider,
                emptyProvider(), auditProvider);

        Map<String, Object> result = service.createPermissionDefinition(8L,
                mapOfNewPermission("platform.report.view", "平台报表查看", "platform", "active"));

        ArgumentCaptor<Permission> permissionCaptor = forClass(Permission.class);
        ArgumentCaptor<AuditLog> auditCaptor = forClass(AuditLog.class);
        verify(permissionMapper).insert(permissionCaptor.capture());
        verify(auditLogMapper).insert(auditCaptor.capture());
        assertEquals("platform.report.view", permissionCaptor.getValue().getPermissionCode());
        assertEquals("平台报表查看", permissionCaptor.getValue().getPermissionName());
        assertEquals("platform", permissionCaptor.getValue().getPermissionGroup());
        assertEquals("active", permissionCaptor.getValue().getStatus());
        assertEquals("platform.report.view", result.get("permissionCode"));
        assertEquals(Boolean.TRUE, result.get("assignable"));
        assertEquals("rbac.permission_created", auditCaptor.getValue().getAction());
        assertFalse(auditCaptor.getValue().getDetail().toLowerCase().contains("password"));
        assertFalse(auditCaptor.getValue().getDetail().toLowerCase().contains("token"));
        assertFalse(auditCaptor.getValue().getDetail().contains("密钥"));
    }

    /**
     * 验证新增权限时拒绝重复编码，避免破坏权限字典的稳定业务键。
     */
    @Test
    void shouldRejectDuplicatePermissionCodeWhenCreatingPermissionDefinition() {
        PermissionMapper permissionMapper = mock(PermissionMapper.class);
        ObjectProvider<PermissionMapper> permissionProvider = mock(ObjectProvider.class);
        when(permissionProvider.getIfAvailable()).thenReturn(permissionMapper);
        when(permissionMapper.selectOne(any(QueryWrapper.class))).thenReturn(
                new Permission(31L, "platform.audit.view", "审计查看", "platform")
        );
        RbacPermissionService service = new RbacPermissionService(emptyProvider(), permissionProvider,
                emptyProvider(), emptyProvider());

        IllegalArgumentException error = assertThrows(IllegalArgumentException.class,
                () -> service.createPermissionDefinition(8L,
                        mapOfNewPermission("platform.audit.view", "重复权限", "platform", "active")));

        assertEquals("权限编码已存在", error.getMessage());
    }

    /**
     * 验证新增权限时限制编码格式，避免空格、大写或无分段编码进入权限契约。
     */
    @Test
    void shouldRejectInvalidPermissionCodeFormatWhenCreatingPermissionDefinition() {
        PermissionMapper permissionMapper = mock(PermissionMapper.class);
        ObjectProvider<PermissionMapper> permissionProvider = mock(ObjectProvider.class);
        when(permissionProvider.getIfAvailable()).thenReturn(permissionMapper);
        RbacPermissionService service = new RbacPermissionService(emptyProvider(), permissionProvider,
                emptyProvider(), emptyProvider());

        IllegalArgumentException error = assertThrows(IllegalArgumentException.class,
                () -> service.createPermissionDefinition(8L,
                        mapOfNewPermission("Platform Report View", "平台报表查看", "platform", "active")));

        assertEquals("权限编码格式不合法", error.getMessage());
    }

    /**
     * 验证权限字典状态只能是 active/inactive，避免任意状态污染授权判断。
     */
    @Test
    void shouldRejectInvalidPermissionStatusWhenUpdatingPermissionDefinition() {
        PermissionMapper permissionMapper = mock(PermissionMapper.class);
        ObjectProvider<PermissionMapper> permissionProvider = mock(ObjectProvider.class);
        when(permissionProvider.getIfAvailable()).thenReturn(permissionMapper);
        when(permissionMapper.selectOne(any(QueryWrapper.class))).thenReturn(
                new Permission(31L, "platform.audit.view", "审计查看", "platform")
        );
        RbacPermissionService service = new RbacPermissionService(emptyProvider(), permissionProvider,
                emptyProvider(), emptyProvider());

        IllegalArgumentException error = assertThrows(IllegalArgumentException.class,
                () -> service.updatePermissionDefinition(8L, "platform.audit.view",
                        mapOfPermission("审计查看", "platform", "disabled")));

        assertEquals("权限状态只能是 active 或 inactive", error.getMessage());
    }

    /**
     * 验证停用权限不会作为可授权项出现，但历史角色关系仍会在摘要中展示为停用项，避免运营误判。
     */
    @Test
    @SuppressWarnings("unchecked")
    void shouldShowInactiveHistoricalPermissionInRoleSummaryButMarkNotAssignable() {
        RoleMapper roleMapper = mock(RoleMapper.class);
        RolePermissionMapper rolePermissionMapper = mock(RolePermissionMapper.class);
        PermissionMapper permissionMapper = mock(PermissionMapper.class);
        ObjectProvider<RoleMapper> roleProvider = mock(ObjectProvider.class);
        ObjectProvider<RolePermissionMapper> rolePermissionProvider = mock(ObjectProvider.class);
        ObjectProvider<PermissionMapper> permissionProvider = mock(ObjectProvider.class);
        Permission inactivePermission = new Permission(31L, "platform.audit.view", "审计查看", "platform");
        inactivePermission.changeDefinition("审计查看", "platform", "inactive");
        when(roleProvider.getIfAvailable()).thenReturn(roleMapper);
        when(rolePermissionProvider.getIfAvailable()).thenReturn(rolePermissionMapper);
        when(permissionProvider.getIfAvailable()).thenReturn(permissionMapper);
        when(roleMapper.selectList(any(QueryWrapper.class))).thenReturn(Arrays.asList(
                new Role(10L, "platform_operator", "平台运营", "platform")
        ));
        when(rolePermissionMapper.selectList(any(QueryWrapper.class))).thenReturn(Arrays.asList(
                new RolePermission(20L, "platform_operator", "platform", "platform.audit.view"),
                new RolePermission(21L, "platform_operator", "platform", "platform.tenant.manage")
        ));
        when(permissionMapper.selectList(any(QueryWrapper.class))).thenReturn(Arrays.asList(
                inactivePermission,
                new Permission(30L, "platform.tenant.manage", "租户管理", "platform")
        ));
        RbacPermissionService service = new RbacPermissionService(rolePermissionProvider, permissionProvider,
                roleProvider, emptyProvider());

        List<Map<String, Object>> dictionary = service.permissionDictionary();
        List<Map<String, Object>> summaries = service.rolePermissionSummaries("platform");
        List<Map<String, Object>> rolePermissions = (List<Map<String, Object>>) summaries.get(0).get("permissions");

        assertTrue(dictionary.stream().noneMatch(permission ->
                "platform.audit.view".equals(permission.get("permissionCode")) && Boolean.TRUE.equals(permission.get("assignable"))));
        assertEquals(Arrays.asList("platform.audit.view", "platform.tenant.manage"),
                summaries.get(0).get("permissionCodes"));
        assertEquals("platform.audit.view", rolePermissions.get(0).get("permissionCode"));
        assertEquals("inactive", rolePermissions.get(0).get("status"));
        assertEquals(Boolean.FALSE, rolePermissions.get(0).get("assignable"));
        assertEquals(Boolean.TRUE, rolePermissions.get(0).get("historical"));
    }

    /**
     * 验证停用权限不能被新增保存进角色授权关系，后端返回中文错误。
     */
    @Test
    void shouldRejectInactivePermissionWhenSavingRolePermissions() {
        RoleMapper roleMapper = mock(RoleMapper.class);
        PermissionMapper permissionMapper = mock(PermissionMapper.class);
        RolePermissionMapper rolePermissionMapper = mock(RolePermissionMapper.class);
        ObjectProvider<RoleMapper> roleProvider = mock(ObjectProvider.class);
        ObjectProvider<PermissionMapper> permissionProvider = mock(ObjectProvider.class);
        ObjectProvider<RolePermissionMapper> rolePermissionProvider = mock(ObjectProvider.class);
        when(roleProvider.getIfAvailable()).thenReturn(roleMapper);
        when(permissionProvider.getIfAvailable()).thenReturn(permissionMapper);
        when(rolePermissionProvider.getIfAvailable()).thenReturn(rolePermissionMapper);
        when(roleMapper.selectOne(any(QueryWrapper.class))).thenReturn(
                new Role(10L, "platform_operator", "平台运营", "platform")
        );
        when(permissionMapper.selectList(any(QueryWrapper.class))).thenReturn(Collections.emptyList());
        RbacPermissionService service = new RbacPermissionService(rolePermissionProvider, permissionProvider,
                roleProvider, emptyProvider());

        IllegalArgumentException error = assertThrows(IllegalArgumentException.class,
                () -> service.updateRolePermissions(2L, "platform", "platform_operator",
                        Arrays.asList("platform.audit.view")));

        assertEquals("权限编码不存在或已停用：platform.audit.view", error.getMessage());
    }

    /**
     * 验证平台新增角色会写入真实角色表，默认启用且非内置，并记录不含敏感信息的审计日志。
     */
    @Test
    void shouldCreatePlatformRoleAndWriteAuditLogWithoutSensitiveDetail() {
        RoleMapper roleMapper = mock(RoleMapper.class);
        AuditLogMapper auditLogMapper = mock(AuditLogMapper.class);
        ObjectProvider<RoleMapper> roleProvider = mock(ObjectProvider.class);
        ObjectProvider<AuditLogMapper> auditProvider = mock(ObjectProvider.class);
        when(roleProvider.getIfAvailable()).thenReturn(roleMapper);
        when(auditProvider.getIfAvailable()).thenReturn(auditLogMapper);
        when(roleMapper.selectOne(any(QueryWrapper.class))).thenReturn(null);
        RbacPermissionService service = new RbacPermissionService(emptyProvider(), emptyProvider(),
                roleProvider, auditProvider);

        Map<String, Object> result = service.createRole(9L, mapOfRole("platform", "platform_finance", "财务运营"));

        ArgumentCaptor<Role> roleCaptor = forClass(Role.class);
        ArgumentCaptor<AuditLog> auditCaptor = forClass(AuditLog.class);
        verify(roleMapper).insert(roleCaptor.capture());
        verify(auditLogMapper).insert(auditCaptor.capture());
        assertEquals("platform", roleCaptor.getValue().getRoleScope());
        assertEquals("platform_finance", roleCaptor.getValue().getRoleCode());
        assertEquals("财务运营", roleCaptor.getValue().getRoleName());
        assertEquals("active", roleCaptor.getValue().getStatus());
        assertEquals(Integer.valueOf(0), roleCaptor.getValue().getBuiltIn());
        assertEquals("platform_finance", result.get("roleCode"));
        assertEquals("active", result.get("status"));
        assertEquals("rbac.role_created", auditCaptor.getValue().getAction());
        assertFalse(auditCaptor.getValue().getDetail().contains("password"));
        assertFalse(auditCaptor.getValue().getDetail().contains("token"));
    }

    /**
     * 验证同一范围下角色编码重复时拒绝创建，避免破坏 sys_role 的唯一业务键。
     */
    @Test
    void shouldRejectDuplicateRoleScopeAndCodeWhenCreatingRole() {
        RoleMapper roleMapper = mock(RoleMapper.class);
        ObjectProvider<RoleMapper> roleProvider = mock(ObjectProvider.class);
        when(roleProvider.getIfAvailable()).thenReturn(roleMapper);
        when(roleMapper.selectOne(any(QueryWrapper.class))).thenReturn(
                new Role(10L, "platform_operator", "平台运营", "platform")
        );
        RbacPermissionService service = new RbacPermissionService(emptyProvider(), emptyProvider(),
                roleProvider, emptyProvider());

        IllegalArgumentException error = assertThrows(IllegalArgumentException.class,
                () -> service.createRole(9L, mapOfRole("platform", "platform_operator", "重复角色")));

        assertEquals("角色编码已存在", error.getMessage());
    }

    /**
     * 验证平台可启用或停用角色，状态变更写入真实角色表并记录平台审计日志。
     */
    @Test
    void shouldUpdateRoleStatusAndWritePlatformAuditLog() {
        RoleMapper roleMapper = mock(RoleMapper.class);
        AuditLogMapper auditLogMapper = mock(AuditLogMapper.class);
        ObjectProvider<RoleMapper> roleProvider = mock(ObjectProvider.class);
        ObjectProvider<AuditLogMapper> auditProvider = mock(ObjectProvider.class);
        when(roleProvider.getIfAvailable()).thenReturn(roleMapper);
        when(auditProvider.getIfAvailable()).thenReturn(auditLogMapper);
        when(roleMapper.selectOne(any(QueryWrapper.class))).thenReturn(
                new Role(10L, "platform_operator", "平台运营", "platform")
        );
        RbacPermissionService service = new RbacPermissionService(emptyProvider(), emptyProvider(),
                roleProvider, auditProvider);

        Map<String, Object> result = service.updateRoleStatus(9L, "platform", "platform_operator", "inactive");

        ArgumentCaptor<Role> roleCaptor = forClass(Role.class);
        ArgumentCaptor<AuditLog> auditCaptor = forClass(AuditLog.class);
        verify(roleMapper).updateById(roleCaptor.capture());
        verify(auditLogMapper).insert(auditCaptor.capture());
        assertEquals("inactive", roleCaptor.getValue().getStatus());
        assertEquals("inactive", result.get("status"));
        assertEquals("rbac.role_status_changed", auditCaptor.getValue().getAction());
    }

    /**
     * 验证角色摘要清晰返回停用状态，且停用角色不能继续保存授权关系。
     */
    @Test
    void shouldShowInactiveRoleStatusAndRejectPermissionSaveForInactiveRole() {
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
                inactiveRole(10L, "platform_operator", "平台运营", "platform")
        ));
        when(rolePermissionMapper.selectList(any(QueryWrapper.class))).thenReturn(Arrays.asList(
                new RolePermission(20L, "platform_operator", "platform", "platform.audit.view")
        ));
        when(permissionMapper.selectList(any(QueryWrapper.class))).thenReturn(Arrays.asList(
                new Permission(30L, "platform.audit.view", "审计查看", "平台")
        ));
        when(roleMapper.selectOne(any(QueryWrapper.class))).thenReturn(null);
        RbacPermissionService service = new RbacPermissionService(rolePermissionProvider, permissionProvider,
                roleProvider, emptyProvider());

        List<Map<String, Object>> summaries = service.rolePermissionSummaries("platform");
        IllegalArgumentException error = assertThrows(IllegalArgumentException.class,
                () -> service.updateRolePermissions(9L, "platform", "platform_operator",
                        Arrays.asList("platform.audit.view")));

        assertEquals("inactive", summaries.get(0).get("status"));
        assertEquals("角色不存在或已停用", error.getMessage());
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

    /**
     * 构造角色创建请求，避免测试关注 Map 组装细节。
     */
    private Map<String, Object> mapOfRole(String roleScope, String roleCode, String roleName) {
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("roleScope", roleScope);
        body.put("roleCode", roleCode);
        body.put("roleName", roleName);
        return body;
    }

    /**
     * 构造权限字典更新请求，描述字段复用现有权限分组列，不新增数据库结构。
     */
    private Map<String, Object> mapOfPermission(String permissionName, String permissionDescription, String status) {
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("permissionName", permissionName);
        body.put("permissionDescription", permissionDescription);
        body.put("status", status);
        return body;
    }

    /**
     * 构造新增权限字典请求，权限分组用于角色授权页面分组展示。
     */
    private Map<String, Object> mapOfNewPermission(String permissionCode, String permissionName,
                                                   String permissionGroup, String status) {
        Map<String, Object> body = mapOfPermission(permissionName, permissionGroup, status);
        body.put("permissionCode", permissionCode);
        return body;
    }

    /**
     * 构造停用角色，模拟真实 sys_role 表中的禁用状态。
     */
    private Role inactiveRole(Long id, String roleCode, String roleName, String roleScope) {
        Role role = new Role(id, roleCode, roleName, roleScope);
        role.changeStatus("inactive");
        return role;
    }
}
