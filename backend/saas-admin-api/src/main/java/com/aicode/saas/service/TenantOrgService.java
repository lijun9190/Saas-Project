package com.aicode.saas.service;

import com.aicode.saas.module.tenant.mapper.TenantDepartmentMapper;
import com.aicode.saas.module.tenant.mapper.TenantMemberMapper;
import com.aicode.saas.module.tenant.model.TenantDepartment;
import com.aicode.saas.module.tenant.model.TenantMember;
import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import org.springframework.beans.factory.annotation.Autowired;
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
    private ObjectProvider<CrmDataScopeResolver> crmDataScopeResolverProvider;

    /**
     * 注入部门和成员 Mapper，所有组织结构写入都按当前租户限定。
     */
    public TenantOrgService(ObjectProvider<TenantDepartmentMapper> tenantDepartmentMapperProvider,
                            ObjectProvider<TenantMemberMapper> tenantMemberMapperProvider) {
        this.tenantDepartmentMapperProvider = tenantDepartmentMapperProvider;
        this.tenantMemberMapperProvider = tenantMemberMapperProvider;
    }

    /**
     * 注入 CRM 数据范围解析器，部门选择器需要按当前角色收敛可见部门。
     */
    @Autowired(required = false)
    public void setCrmDataScopeResolverProvider(ObjectProvider<CrmDataScopeResolver> crmDataScopeResolverProvider) {
        this.crmDataScopeResolverProvider = crmDataScopeResolverProvider;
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
     * 查询部门选择器选项，部门范围由登录态角色和服务端组织数据共同决定。
     */
    public List<Map<String, Object>> selectableDepartments(Long tenantId, Long currentUserId, String roleCode,
                                                           Map<String, Object> params) {
        List<TenantDepartment> departments = requireDepartmentMapper()
                .selectList(tenantScope(tenantId).tenantDepartmentQuery()
                        .eq("status", "active")
                        .orderByAsc("id"));
        String keyword = optionalString(params == null ? null : params.get("keyword"));
        int limit = limitValue(params == null ? null : params.get("limit"));
        List<Long> allowedDepartmentIds = selectableDepartmentIds(tenantId, currentUserId, roleCode);
        List<Map<String, Object>> options = new ArrayList<>();
        if (departments == null) {
            return options;
        }
        for (TenantDepartment department : departments) {
            if (!matchesSelectableDepartment(tenantId, allowedDepartmentIds, department)) {
                continue;
            }
            if (!matchesKeyword(department, keyword)) {
                continue;
            }
            options.add(departmentOption(department));
            if (options.size() >= limit) {
                break;
            }
        }
        return options;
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

    private String optionalString(Object value) {
        if (value == null) {
            return null;
        }
        String text = String.valueOf(value).trim();
        return text.isEmpty() ? null : text;
    }

    private Long optionalLong(Object value) {
        if (value == null || String.valueOf(value).trim().isEmpty()) {
            return null;
        }
        return Long.valueOf(String.valueOf(value).trim());
    }

    /**
     * 读取选择器返回数量，限制部门一次性返回规模。
     */
    private int limitValue(Object value) {
        if (value == null || String.valueOf(value).trim().isEmpty()) {
            return 20;
        }
        int limit = value instanceof Number ? ((Number) value).intValue()
                : Integer.parseInt(String.valueOf(value).trim());
        if (limit < 1) {
            return 20;
        }
        return Math.min(limit, 50);
    }

    /**
     * 计算当前角色可见部门集合，数据范围组件缺失时管理员可见全量，普通成员不扩大范围。
     */
    private List<Long> selectableDepartmentIds(Long tenantId, Long currentUserId, String roleCode) {
        CrmDataScopeResolver resolver = crmDataScopeResolverProvider == null
                ? null : crmDataScopeResolverProvider.getIfAvailable();
        if (resolver != null) {
            return resolver.readableDepartmentIds(tenantId, currentUserId, roleCode, null);
        }
        if (roleCode == null || "owner".equals(roleCode) || "admin".equals(roleCode) || "tenant_admin".equals(roleCode)) {
            return null;
        }
        return new ArrayList<>();
    }

    /**
     * 判断部门是否满足租户、启用状态和当前角色可见范围。
     */
    private boolean matchesSelectableDepartment(Long tenantId, List<Long> allowedDepartmentIds,
                                                TenantDepartment department) {
        if (department == null || !tenantId.equals(department.getTenantId())) {
            return false;
        }
        if (!"active".equals(department.getStatus())) {
            return false;
        }
        return allowedDepartmentIds == null || allowedDepartmentIds.contains(department.getId());
    }

    /**
     * 判断部门名称或编号是否命中关键词。
     */
    private boolean matchesKeyword(TenantDepartment department, String keyword) {
        if (keyword == null) {
            return true;
        }
        String normalized = keyword.toLowerCase();
        String name = department.getDepartmentName() == null ? "" : department.getDepartmentName().toLowerCase();
        String id = String.valueOf(department.getId());
        return name.contains(normalized) || id.contains(normalized);
    }

    /**
     * 将部门模型转换为选择器选项，提交值统一使用部门编号。
     */
    private Map<String, Object> departmentOption(TenantDepartment department) {
        return row(
                "id", department.getId(),
                "label", department.getDepartmentName(),
                "departmentName", department.getDepartmentName(),
                "parentId", department.getParentId(),
                "status", department.getStatus()
        );
    }

    private Map<String, Object> row(Object... values) {
        Map<String, Object> data = new LinkedHashMap<>();
        for (int i = 0; i < values.length; i += 2) {
            data.put(String.valueOf(values[i]), values[i + 1]);
        }
        return data;
    }
}
