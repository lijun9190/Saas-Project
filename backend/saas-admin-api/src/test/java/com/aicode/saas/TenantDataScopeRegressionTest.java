package com.aicode.saas;

import com.aicode.saas.module.tenant.mapper.TenantDepartmentMapper;
import com.aicode.saas.module.tenant.mapper.TenantMemberMapper;
import com.aicode.saas.module.tenant.model.TenantDepartment;
import com.aicode.saas.module.tenant.model.TenantMember;
import com.aicode.saas.service.CrmDataScopeResolver;
import com.aicode.saas.service.RbacPermissionService;
import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.ObjectProvider;

import java.util.Arrays;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

/**
 * 租户数据范围回归测试，集中验证服务端角色数据范围不能被请求参数绕过。
 */
class TenantDataScopeRegressionTest {

    /**
     * 验证 member、department_manager、admin、owner 四类角色解析出的服务端负责人范围。
     */
    @Test
    @SuppressWarnings("unchecked")
    void shouldResolveReadableOwnersForTenantRolesWithoutTrustingRequestExpansion() {
        TenantMemberMapper memberMapper = mock(TenantMemberMapper.class);
        TenantDepartmentMapper departmentMapper = mock(TenantDepartmentMapper.class);
        when(memberMapper.selectOne(any(QueryWrapper.class))).thenReturn(member(1L, 88L, 20L,
                "department_manager", 100L));
        when(departmentMapper.selectList(any(QueryWrapper.class))).thenReturn(Arrays.asList(
                new TenantDepartment(100L, 88L, null, "销售部"),
                new TenantDepartment(101L, 88L, 100L, "华东组")
        ));
        when(memberMapper.selectList(any(QueryWrapper.class))).thenReturn(Arrays.asList(
                member(1L, 88L, 20L, "department_manager", 100L),
                member(2L, 88L, 21L, "member", 101L)
        ));
        CrmDataScopeResolver resolver = new CrmDataScopeResolver(
                provider(new RbacPermissionService(missingProvider(), missingProvider(), missingProvider(), missingProvider())),
                provider(memberMapper), provider(departmentMapper));

        assertEquals(Arrays.asList(20L), resolver.readableOwnerUserIds(88L, 20L, "member", 999L));
        assertEquals(Arrays.asList(20L, 21L), resolver.readableOwnerUserIds(88L, 20L,
                "department_manager", null));
        assertEquals(Arrays.asList(21L), resolver.readableOwnerUserIds(88L, 20L,
                "department_manager", 21L));
        assertEquals(Arrays.asList(), resolver.readableOwnerUserIds(88L, 20L,
                "department_manager", 999L));
        assertNull(resolver.readableOwnerUserIds(88L, 20L, "admin", null));
        assertNull(resolver.readableOwnerUserIds(88L, 20L, "owner", null));
    }

    /**
     * 验证部门主管报表筛选只能落在本人、本部门和下级部门，不能通过 departmentId 参数扩大范围。
     */
    @Test
    @SuppressWarnings("unchecked")
    void shouldResolveReadableDepartmentsForDepartmentManagerReports() {
        TenantMemberMapper memberMapper = mock(TenantMemberMapper.class);
        TenantDepartmentMapper departmentMapper = mock(TenantDepartmentMapper.class);
        when(memberMapper.selectOne(any(QueryWrapper.class))).thenReturn(member(1L, 88L, 20L,
                "department_manager", 100L));
        when(departmentMapper.selectList(any(QueryWrapper.class))).thenReturn(Arrays.asList(
                new TenantDepartment(100L, 88L, null, "销售部"),
                new TenantDepartment(101L, 88L, 100L, "华东组"),
                new TenantDepartment(200L, 88L, null, "交付部")
        ));
        CrmDataScopeResolver resolver = new CrmDataScopeResolver(
                provider(new RbacPermissionService(missingProvider(), missingProvider(), missingProvider(), missingProvider())),
                provider(memberMapper), provider(departmentMapper));

        assertEquals(Arrays.asList(100L, 101L), resolver.readableDepartmentIds(88L, 20L,
                "department_manager", null));
        assertEquals(Arrays.asList(101L), resolver.readableDepartmentIds(88L, 20L,
                "department_manager", 101L));
        assertEquals(Arrays.asList(), resolver.readableDepartmentIds(88L, 20L,
                "department_manager", 200L));
        assertNull(resolver.readableDepartmentIds(88L, 20L, "admin", null));
    }

    private TenantMember member(Long id, Long tenantId, Long userId, String roleCode, Long departmentId) {
        TenantMember member = new TenantMember(id, tenantId, userId, roleCode);
        member.assignDepartment(departmentId);
        return member;
    }

    @SuppressWarnings("unchecked")
    private <T> ObjectProvider<T> provider(T value) {
        ObjectProvider<T> provider = mock(ObjectProvider.class);
        when(provider.getIfAvailable()).thenReturn(value);
        return provider;
    }

    @SuppressWarnings("unchecked")
    private <T> ObjectProvider<T> missingProvider() {
        ObjectProvider<T> provider = mock(ObjectProvider.class);
        when(provider.getIfAvailable()).thenReturn(null);
        return provider;
    }
}
