package com.aicode.saas;

import com.aicode.saas.module.tenant.mapper.TenantDepartmentMapper;
import com.aicode.saas.module.tenant.mapper.TenantMemberMapper;
import com.aicode.saas.module.tenant.model.TenantDepartment;
import com.aicode.saas.module.tenant.model.TenantMember;
import com.aicode.saas.service.TenantOrgUnitService;
import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import org.junit.jupiter.api.Test;

import java.util.Arrays;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * 租户组织单元服务测试，验证部门树和成员主部门归属的服务端边界。
 */
class TenantOrgUnitServiceTest {

    /**
     * 验证默认未分配部门不存在时会在当前租户内创建，避免历史成员归属为空。
     */
    @Test
    void shouldCreateDefaultUnassignedDepartmentWhenMissing() {
        TenantDepartmentMapper departmentMapper = mock(TenantDepartmentMapper.class);
        TenantMemberMapper memberMapper = mock(TenantMemberMapper.class);
        when(departmentMapper.selectOne(any(QueryWrapper.class))).thenReturn(null);
        when(departmentMapper.insert(any(TenantDepartment.class))).thenAnswer(invocation -> {
            TenantDepartment department = invocation.getArgument(0);
            department.assignIdForTest(100L);
            return 1;
        });
        TenantOrgUnitService service = new TenantOrgUnitService(departmentMapper, memberMapper);

        Map<String, Object> row = service.ensureDefaultDepartment(88L);

        assertEquals(100L, row.get("id"));
        assertEquals("未分配部门", row.get("departmentName"));
        verify(departmentMapper).insert(any(TenantDepartment.class));
    }

    /**
     * 验证部门树只返回当前租户启用部门，并携带负责人和排序字段供前端稳定展示。
     */
    @Test
    void shouldListTenantDepartmentTreeWithManagerAndSortOrder() {
        TenantDepartmentMapper departmentMapper = mock(TenantDepartmentMapper.class);
        TenantMemberMapper memberMapper = mock(TenantMemberMapper.class);
        when(departmentMapper.selectList(any(QueryWrapper.class))).thenReturn(Arrays.asList(
                department(100L, 88L, null, "销售部", 20L, 10),
                department(101L, 88L, 100L, "华东组", 21L, 20)
        ));
        TenantOrgUnitService service = new TenantOrgUnitService(departmentMapper, memberMapper);

        List<Map<String, Object>> tree = service.departmentTree(88L);

        assertEquals(1, tree.size());
        assertEquals(100L, tree.get(0).get("id"));
        assertEquals(20L, tree.get(0).get("managerUserId"));
        assertEquals(10, tree.get(0).get("sortOrder"));
        List<?> children = (List<?>) tree.get(0).get("children");
        assertEquals(1, children.size());
    }

    /**
     * 验证成员主部门归属必须先校验部门属于当前租户，避免跨租户部门编号污染成员关系。
     */
    @Test
    void shouldAssignMemberDepartmentOnlyInsideTenant() {
        TenantDepartmentMapper departmentMapper = mock(TenantDepartmentMapper.class);
        TenantMemberMapper memberMapper = mock(TenantMemberMapper.class);
        TenantMember member = new TenantMember(1L, 88L, 20L, "member");
        when(departmentMapper.selectOne(any(QueryWrapper.class)))
                .thenReturn(department(100L, 88L, null, "销售部", 20L, 10));
        when(memberMapper.selectOne(any(QueryWrapper.class))).thenReturn(member);
        TenantOrgUnitService service = new TenantOrgUnitService(departmentMapper, memberMapper);

        Map<String, Object> row = service.assignMemberDepartment(88L, 20L, 100L);

        assertEquals(100L, row.get("departmentId"));
        verify(memberMapper).updateById(member);
    }

    /**
     * 验证跨租户或停用部门不能被写入成员主部门归属。
     */
    @Test
    void shouldRejectDepartmentOutsideTenantWhenAssigningMember() {
        TenantDepartmentMapper departmentMapper = mock(TenantDepartmentMapper.class);
        TenantMemberMapper memberMapper = mock(TenantMemberMapper.class);
        when(departmentMapper.selectOne(any(QueryWrapper.class))).thenReturn(null);
        TenantOrgUnitService service = new TenantOrgUnitService(departmentMapper, memberMapper);

        IllegalArgumentException error = assertThrows(IllegalArgumentException.class,
                () -> service.assignMemberDepartment(88L, 20L, 999L));

        assertTrue(error.getMessage().contains("部门不存在"));
    }

    private TenantDepartment department(Long id, Long tenantId, Long parentId, String name,
                                        Long managerUserId, Integer sortOrder) {
        TenantDepartment department = new TenantDepartment(id, tenantId, parentId, name);
        department.assignManager(managerUserId);
        department.changeSortOrder(sortOrder);
        return department;
    }
}
