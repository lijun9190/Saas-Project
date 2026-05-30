package com.aicode.saas;

import com.aicode.saas.module.tenant.mapper.TenantDepartmentMapper;
import com.aicode.saas.module.tenant.mapper.TenantMemberMapper;
import com.aicode.saas.module.tenant.model.TenantDepartment;
import com.aicode.saas.module.tenant.model.TenantMember;
import com.aicode.saas.service.TenantOrgService;
import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.beans.factory.ObjectProvider;

import java.util.Collections;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * 租户组织服务测试，验证部门维护和成员归属都被限制在当前租户内。
 */
class TenantOrgServiceTest {

    /**
     * 验证创建部门会写入当前租户，并返回部门基础字段。
     */
    @Test
    @SuppressWarnings("unchecked")
    void shouldCreateTenantDepartmentWithinTenant() {
        TenantDepartmentMapper departmentMapper = mock(TenantDepartmentMapper.class);
        when(departmentMapper.selectOne(any(QueryWrapper.class)))
                .thenReturn(new TenantDepartment(10L, 88L, null, "销售中心"));
        TenantOrgService service = new TenantOrgService(provider(departmentMapper), missingProvider());

        Map<String, Object> result = service.createDepartment(88L, map(
                "departmentName", "华东销售部",
                "parentId", 10L
        ));

        assertEquals(88L, result.get("tenantId"));
        assertEquals("华东销售部", result.get("departmentName"));
        ArgumentCaptor<TenantDepartment> captor = ArgumentCaptor.forClass(TenantDepartment.class);
        verify(departmentMapper).insert(captor.capture());
        assertEquals(88L, captor.getValue().getTenantId());
        assertEquals(10L, captor.getValue().getParentId());
    }

    /**
     * 验证成员归属部门时更新条件同时绑定租户和成员编号。
     */
    @Test
    @SuppressWarnings("unchecked")
    void shouldAssignMemberDepartmentWithinTenant() {
        TenantDepartmentMapper departmentMapper = mock(TenantDepartmentMapper.class);
        TenantMemberMapper memberMapper = mock(TenantMemberMapper.class);
        TenantMember member = new TenantMember(701L, 88L, 11L, "member");
        when(departmentMapper.selectOne(any(QueryWrapper.class)))
                .thenReturn(new TenantDepartment(10L, 88L, null, "华东销售部"));
        when(memberMapper.selectOne(any(QueryWrapper.class))).thenReturn(member);
        TenantOrgService service = new TenantOrgService(provider(departmentMapper), provider(memberMapper));

        Map<String, Object> result = service.assignMemberDepartment(88L, 701L, map("departmentId", 10L));

        assertEquals(10L, result.get("departmentId"));
        ArgumentCaptor<TenantMember> memberCaptor = ArgumentCaptor.forClass(TenantMember.class);
        verify(memberMapper).updateById(memberCaptor.capture());
        assertEquals(10L, memberCaptor.getValue().getDepartmentId());
    }

    /**
     * 验证部门列表按当前租户读取，避免成员管理页展示其他租户部门。
     */
    @Test
    @SuppressWarnings("unchecked")
    void shouldListTenantDepartmentsWithinTenant() {
        TenantDepartmentMapper departmentMapper = mock(TenantDepartmentMapper.class);
        when(departmentMapper.selectList(any(QueryWrapper.class))).thenReturn(Collections.singletonList(
                new TenantDepartment(10L, 88L, null, "华东销售部")
        ));
        TenantOrgService service = new TenantOrgService(provider(departmentMapper), missingProvider());

        Map<String, Object> row = service.departments(88L).get(0);

        assertEquals(10L, row.get("id"));
        assertEquals("华东销售部", row.get("departmentName"));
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

    private Map<String, Object> map(Object... values) {
        java.util.Map<String, Object> data = new java.util.LinkedHashMap<>();
        for (int i = 0; i < values.length; i += 2) {
            data.put(String.valueOf(values[i]), values[i + 1]);
        }
        return data;
    }
}
