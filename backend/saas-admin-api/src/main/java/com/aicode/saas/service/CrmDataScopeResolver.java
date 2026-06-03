package com.aicode.saas.service;

import com.aicode.saas.module.tenant.mapper.TenantDepartmentMapper;
import com.aicode.saas.module.tenant.mapper.TenantMemberMapper;
import com.aicode.saas.module.tenant.model.TenantDepartment;
import com.aicode.saas.module.tenant.model.TenantMember;
import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/**
 * CRM 数据范围解析器，基于角色数据范围和组织结构计算服务端可信负责人集合。
 */
@Component
public class CrmDataScopeResolver {
    private final ObjectProvider<RbacPermissionService> rbacPermissionServiceProvider;
    private final ObjectProvider<TenantMemberMapper> tenantMemberMapperProvider;
    private final ObjectProvider<TenantDepartmentMapper> tenantDepartmentMapperProvider;

    /**
     * 注入角色权限、成员和部门依赖，缺少组织依赖时按本人范围兜底避免扩大读取。
     */
    public CrmDataScopeResolver(ObjectProvider<RbacPermissionService> rbacPermissionServiceProvider,
                                ObjectProvider<TenantMemberMapper> tenantMemberMapperProvider,
                                ObjectProvider<TenantDepartmentMapper> tenantDepartmentMapperProvider) {
        this.rbacPermissionServiceProvider = rbacPermissionServiceProvider;
        this.tenantMemberMapperProvider = tenantMemberMapperProvider;
        this.tenantDepartmentMapperProvider = tenantDepartmentMapperProvider;
    }

    /**
     * 解析当前用户可读负责人集合，返回 null 表示全租户可读，非空集合必须追加 owner_user_id 范围。
     */
    public List<Long> readableOwnerUserIds(Long tenantId, Long currentUserId, String roleCode,
                                           Long requestedOwnerUserId) {
        String dataScope = dataScope(roleCode);
        if ("all".equals(dataScope)) {
            return requestedOwnerUserId == null ? null : singleton(requestedOwnerUserId);
        }
        if ("department".equals(dataScope)) {
            return requestedOrAllowedOwner(currentUserId, requestedOwnerUserId,
                    departmentOwnerUserIds(tenantId, currentUserId, false));
        }
        if ("department_and_children".equals(dataScope)) {
            return requestedOrAllowedOwner(currentUserId, requestedOwnerUserId,
                    departmentOwnerUserIds(tenantId, currentUserId, true));
        }
        return singleton(currentUserId);
    }

    /**
     * 校验实体负责人是否在当前可读范围内，详情接口二次防御异常 Mapper 返回。
     */
    public boolean canReadOwner(Long ownerUserId, Long tenantId, Long currentUserId, String roleCode) {
        List<Long> ownerIds = readableOwnerUserIds(tenantId, currentUserId, roleCode, null);
        return ownerIds == null || ownerIds.contains(ownerUserId);
    }

    /**
     * 解析当前用户可读部门集合，返回 null 表示全租户部门可读，非空集合必须收敛报表部门筛选。
     */
    public List<Long> readableDepartmentIds(Long tenantId, Long currentUserId, String roleCode,
                                            Long requestedDepartmentId) {
        String dataScope = dataScope(roleCode);
        if ("all".equals(dataScope)) {
            return requestedDepartmentId == null ? null : singleton(requestedDepartmentId);
        }
        if (!"department".equals(dataScope) && !"department_and_children".equals(dataScope)) {
            return new ArrayList<>();
        }
        TenantMember member = currentTenantMember(tenantId, currentUserId);
        if (member == null || member.getDepartmentId() == null) {
            return new ArrayList<>();
        }
        List<Long> allowed = new ArrayList<>();
        allowed.add(member.getDepartmentId());
        if ("department_and_children".equals(dataScope)) {
            allowed.addAll(childDepartmentIds(tenantId, member.getDepartmentId()));
        }
        if (requestedDepartmentId == null) {
            return allowed;
        }
        return allowed.contains(requestedDepartmentId) ? singleton(requestedDepartmentId) : new ArrayList<Long>();
    }

    /**
     * 读取角色配置的数据范围，权限服务缺失时维持 owner/admin 全量、其他本人范围的安全兜底。
     */
    private String dataScope(String roleCode) {
        RbacPermissionService service = rbacPermissionServiceProvider == null
                ? null : rbacPermissionServiceProvider.getIfAvailable();
        if (service != null) {
            return service.dataScope("tenant", roleCode);
        }
        if (roleCode == null || "owner".equals(roleCode) || "admin".equals(roleCode) || "tenant_admin".equals(roleCode)) {
            return "all";
        }
        if ("department_manager".equals(roleCode)) {
            return "department_and_children";
        }
        return "self";
    }

    /**
     * 将请求负责人收敛在允许集合内，普通成员无法通过参数扩大到部门外用户。
     */
    private List<Long> requestedOrAllowedOwner(Long currentUserId, Long requestedOwnerUserId, List<Long> allowedOwnerIds) {
        List<Long> safeOwnerIds = allowedOwnerIds == null || allowedOwnerIds.isEmpty()
                ? singleton(currentUserId) : allowedOwnerIds;
        if (requestedOwnerUserId == null) {
            return safeOwnerIds;
        }
        if (safeOwnerIds.contains(requestedOwnerUserId)) {
            return singleton(requestedOwnerUserId);
        }
        return new ArrayList<>();
    }

    /**
     * 计算当前成员所属部门或其下级部门成员，组织结构缺失时不能扩大出本人范围。
     */
    private List<Long> departmentOwnerUserIds(Long tenantId, Long currentUserId, boolean includeChildren) {
        TenantMemberMapper memberMapper = tenantMemberMapperProvider == null
                ? null : tenantMemberMapperProvider.getIfAvailable();
        if (memberMapper == null) {
            return singleton(currentUserId);
        }
        TenantMember currentMember = memberMapper.selectOne(new QueryWrapper<TenantMember>()
                .eq("tenant_id", tenantId)
                .eq("user_id", currentUserId)
                .eq("status", "active"));
        if (currentMember == null || currentMember.getDepartmentId() == null) {
            return singleton(currentUserId);
        }
        Set<Long> departmentIds = new HashSet<>();
        departmentIds.add(currentMember.getDepartmentId());
        if (includeChildren) {
            departmentIds.addAll(childDepartmentIds(tenantId, currentMember.getDepartmentId()));
        }
        List<TenantMember> members = memberMapper.selectList(new QueryWrapper<TenantMember>()
                .eq("tenant_id", tenantId)
                .eq("status", "active")
                .in("department_id", departmentIds));
        List<Long> ownerIds = new ArrayList<>();
        if (members != null) {
            for (TenantMember member : members) {
                if (member != null && member.getUserId() != null && departmentIds.contains(member.getDepartmentId())) {
                    ownerIds.add(member.getUserId());
                }
            }
        }
        if (!ownerIds.contains(currentUserId)) {
            ownerIds.add(currentUserId);
        }
        return ownerIds;
    }

    /**
     * 读取当前租户成员关系，部门视图必须以服务端成员归属为准。
     */
    private TenantMember currentTenantMember(Long tenantId, Long currentUserId) {
        TenantMemberMapper memberMapper = tenantMemberMapperProvider == null
                ? null : tenantMemberMapperProvider.getIfAvailable();
        if (memberMapper == null) {
            return null;
        }
        return memberMapper.selectOne(new QueryWrapper<TenantMember>()
                .eq("tenant_id", tenantId)
                .eq("user_id", currentUserId)
                .eq("status", "active"));
    }

    /**
     * 遍历部门树找出当前部门的全部下级，避免只读取直属下级造成主管漏看团队数据。
     */
    private Set<Long> childDepartmentIds(Long tenantId, Long rootDepartmentId) {
        Set<Long> result = new HashSet<>();
        TenantDepartmentMapper departmentMapper = tenantDepartmentMapperProvider == null
                ? null : tenantDepartmentMapperProvider.getIfAvailable();
        if (departmentMapper == null) {
            return result;
        }
        List<TenantDepartment> departments = departmentMapper.selectList(new QueryWrapper<TenantDepartment>()
                .eq("tenant_id", tenantId)
                .eq("status", "active"));
        boolean changed = true;
        while (changed) {
            changed = false;
            for (TenantDepartment department : departments == null ? new ArrayList<TenantDepartment>() : departments) {
                if (department == null || department.getId() == null) {
                    continue;
                }
                Long parentId = department.getParentId();
                if ((rootDepartmentId.equals(parentId) || result.contains(parentId))
                        && result.add(department.getId())) {
                    changed = true;
                }
            }
        }
        return result;
    }

    /**
     * 构造单成员负责人集合，空用户编号返回空集合表示不可读任何负责人数据。
     */
    private List<Long> singleton(Long value) {
        List<Long> values = new ArrayList<>();
        if (value != null) {
            values.add(value);
        }
        return values;
    }
}
