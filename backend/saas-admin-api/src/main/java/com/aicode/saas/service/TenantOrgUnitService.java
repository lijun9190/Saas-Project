package com.aicode.saas.service;

import com.aicode.saas.module.tenant.mapper.TenantDepartmentMapper;
import com.aicode.saas.module.tenant.mapper.TenantMemberMapper;
import com.aicode.saas.module.tenant.model.TenantDepartment;
import com.aicode.saas.module.tenant.model.TenantMember;
import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import org.springframework.stereotype.Service;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * 租户组织单元服务，维护部门团队树和成员主部门归属的服务端可信数据。
 */
@Service
public class TenantOrgUnitService {
    private final TenantDepartmentMapper departmentMapper;
    private final TenantMemberMapper memberMapper;

    /**
     * 注入部门和成员 Mapper，组织归属写入必须同时校验租户边界。
     */
    public TenantOrgUnitService(TenantDepartmentMapper departmentMapper, TenantMemberMapper memberMapper) {
        this.departmentMapper = departmentMapper;
        this.memberMapper = memberMapper;
    }

    /**
     * 确保当前租户存在默认未分配部门，历史成员可以迁入该部门避免数据范围为空。
     */
    public Map<String, Object> ensureDefaultDepartment(Long tenantId) {
        TenantDepartment existing = departmentMapper.selectOne(new QueryWrapper<TenantDepartment>()
                .eq("tenant_id", tenantId)
                .eq("department_name", "未分配部门")
                .eq("status", "active"));
        if (existing != null) {
            return departmentRow(existing, new ArrayList<Map<String, Object>>());
        }
        TenantDepartment department = new TenantDepartment(null, tenantId, null, "未分配部门");
        department.changeSortOrder(0);
        departmentMapper.insert(department);
        return departmentRow(department, new ArrayList<Map<String, Object>>());
    }

    /**
     * 查询当前租户部门树，按排序号和部门编号稳定排列，避免跨租户部门进入组织视图。
     */
    public List<Map<String, Object>> departmentTree(Long tenantId) {
        List<TenantDepartment> departments = departmentMapper.selectList(new QueryWrapper<TenantDepartment>()
                .eq("tenant_id", tenantId)
                .eq("status", "active"));
        List<TenantDepartment> safeDepartments = departments == null ? new ArrayList<TenantDepartment>() : departments;
        safeDepartments.sort(Comparator
                .comparing(TenantDepartment::getSortOrder)
                .thenComparing(department -> department.getId() == null ? 0L : department.getId()));
        Map<Long, Map<String, Object>> byId = new LinkedHashMap<>();
        List<Map<String, Object>> roots = new ArrayList<>();
        for (TenantDepartment department : safeDepartments) {
            byId.put(department.getId(), departmentRow(department, new ArrayList<Map<String, Object>>()));
        }
        for (TenantDepartment department : safeDepartments) {
            Map<String, Object> row = byId.get(department.getId());
            Map<String, Object> parent = byId.get(department.getParentId());
            if (parent == null) {
                roots.add(row);
            } else {
                @SuppressWarnings("unchecked")
                List<Map<String, Object>> children = (List<Map<String, Object>>) parent.get("children");
                children.add(row);
            }
        }
        return roots;
    }

    /**
     * 分配成员主部门，先确认部门和成员都属于当前租户且处于启用状态。
     */
    public Map<String, Object> assignMemberDepartment(Long tenantId, Long userId, Long departmentId) {
        TenantDepartment department = departmentMapper.selectOne(new QueryWrapper<TenantDepartment>()
                .eq("tenant_id", tenantId)
                .eq("id", departmentId)
                .eq("status", "active"));
        if (department == null) {
            throw new IllegalArgumentException("部门不存在或已停用");
        }
        TenantMember member = memberMapper.selectOne(new QueryWrapper<TenantMember>()
                .eq("tenant_id", tenantId)
                .eq("user_id", userId)
                .eq("status", "active"));
        if (member == null) {
            throw new IllegalArgumentException("成员不存在或已停用");
        }
        member.assignDepartment(departmentId);
        memberMapper.updateById(member);
        Map<String, Object> row = new LinkedHashMap<>();
        row.put("tenantId", tenantId);
        row.put("userId", userId);
        row.put("departmentId", departmentId);
        return row;
    }

    /**
     * 将部门模型转换为前端组织树行，不暴露数据库无关字段。
     */
    private Map<String, Object> departmentRow(TenantDepartment department, List<Map<String, Object>> children) {
        Map<String, Object> row = new LinkedHashMap<>();
        row.put("id", department.getId());
        row.put("tenantId", department.getTenantId());
        row.put("parentId", department.getParentId());
        row.put("departmentName", department.getDepartmentName());
        row.put("managerUserId", department.getManagerUserId());
        row.put("sortOrder", department.getSortOrder());
        row.put("status", department.getStatus());
        row.put("children", children);
        return row;
    }
}
