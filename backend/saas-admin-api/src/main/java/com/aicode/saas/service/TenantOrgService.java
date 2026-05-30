package com.aicode.saas.service;

import com.aicode.saas.module.tenant.mapper.TenantDepartmentMapper;
import com.aicode.saas.module.tenant.mapper.TenantMemberMapper;
import com.aicode.saas.module.tenant.model.TenantDepartment;
import com.aicode.saas.module.tenant.model.TenantMember;
import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.stereotype.Service;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * 租户组织服务，负责部门结构维护和成员部门归属调整。
 */
@Service
public class TenantOrgService {
    private final ObjectProvider<TenantDepartmentMapper> tenantDepartmentMapperProvider;
    private final ObjectProvider<TenantMemberMapper> tenantMemberMapperProvider;

    /**
     * 注入部门和成员 Mapper，所有组织结构写入都按当前租户限定。
     */
    public TenantOrgService(ObjectProvider<TenantDepartmentMapper> tenantDepartmentMapperProvider,
                            ObjectProvider<TenantMemberMapper> tenantMemberMapperProvider) {
        this.tenantDepartmentMapperProvider = tenantDepartmentMapperProvider;
        this.tenantMemberMapperProvider = tenantMemberMapperProvider;
    }

    /**
     * 创建租户部门，父部门可为空，非空时必须属于当前租户。
     */
    public Map<String, Object> createDepartment(Long tenantId, Map<String, Object> body) {
        Long parentId = optionalLong(body.get("parentId"));
        if (parentId != null) {
            ensureTenantDepartment(tenantId, parentId);
        }
        TenantDepartment department = new TenantDepartment(null, tenantId, parentId,
                stringValue(body.get("departmentName"), "部门名称不能为空"));
        requireDepartmentMapper().insert(department);
        return departmentRow(department);
    }

    /**
     * 查询当前租户部门列表，成员管理页用它提供部门选择和展示。
     */
    public List<Map<String, Object>> departments(Long tenantId) {
        List<TenantDepartment> departments = requireDepartmentMapper()
                .selectList(tenantScope(tenantId).tenantDepartmentQuery().orderByAsc("id"));
        List<Map<String, Object>> rows = new ArrayList<>();
        if (departments == null) {
            return rows;
        }
        for (TenantDepartment department : departments) {
            if (department != null && tenantId.equals(department.getTenantId())) {
                rows.add(departmentRow(department));
            }
        }
        return rows;
    }

    /**
     * 调整成员所属部门，成员和部门都必须属于当前租户。
     */
    public Map<String, Object> assignMemberDepartment(Long tenantId, Long memberId, Map<String, Object> body) {
        Long departmentId = optionalLong(body.get("departmentId"));
        if (departmentId != null) {
            ensureTenantDepartment(tenantId, departmentId);
        }
        TenantMember member = requireMemberMapper().selectOne(tenantScope(tenantId).tenantMemberQuery().eq("id", memberId));
        if (member == null) {
            throw new IllegalArgumentException("成员不存在或不属于当前企业");
        }
        member.assignDepartment(departmentId);
        requireMemberMapper().updateById(member);
        return row("memberId", memberId, "tenantId", tenantId, "departmentId", departmentId);
    }

    /**
     * 校验部门必须属于当前租户，避免成员归属跨租户部门。
     */
    private void ensureTenantDepartment(Long tenantId, Long departmentId) {
        TenantDepartment department = requireDepartmentMapper()
                .selectOne(tenantScope(tenantId).tenantDepartmentQuery().eq("id", departmentId));
        if (department == null) {
            throw new IllegalArgumentException("部门不存在或不属于当前企业");
        }
    }

    private Map<String, Object> departmentRow(TenantDepartment department) {
        return row("id", department.getId(), "tenantId", department.getTenantId(),
                "parentId", department.getParentId(), "departmentName", department.getDepartmentName(),
                "status", department.getStatus());
    }

    private TenantDepartmentMapper requireDepartmentMapper() {
        TenantDepartmentMapper mapper = tenantDepartmentMapperProvider == null ? null
                : tenantDepartmentMapperProvider.getIfAvailable();
        if (mapper == null) {
            throw new IllegalStateException("租户部门组件不可用");
        }
        return mapper;
    }

    private TenantMemberMapper requireMemberMapper() {
        TenantMemberMapper mapper = tenantMemberMapperProvider == null ? null : tenantMemberMapperProvider.getIfAvailable();
        if (mapper == null) {
            throw new IllegalStateException("租户成员组件不可用");
        }
        return mapper;
    }

    private TenantScopedQueryFactory tenantScope(Long tenantId) {
        return TenantScopedQueryFactory.forTenant(tenantId);
    }

    private String stringValue(Object value, String message) {
        if (value == null || String.valueOf(value).trim().isEmpty()) {
            throw new IllegalArgumentException(message);
        }
        return String.valueOf(value).trim();
    }

    private Long optionalLong(Object value) {
        if (value == null || String.valueOf(value).trim().isEmpty()) {
            return null;
        }
        return Long.valueOf(String.valueOf(value).trim());
    }

    private Map<String, Object> row(Object... values) {
        Map<String, Object> data = new LinkedHashMap<>();
        for (int i = 0; i < values.length; i += 2) {
            data.put(String.valueOf(values[i]), values[i + 1]);
        }
        return data;
    }
}
