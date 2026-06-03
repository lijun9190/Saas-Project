package com.aicode.saas.service;

import com.aicode.saas.module.crm.model.Customer;
import com.aicode.saas.module.crm.model.FollowTask;
import com.aicode.saas.module.crm.model.Lead;
import com.aicode.saas.module.crm.model.Opportunity;
import com.aicode.saas.module.tenant.mapper.TenantDepartmentMapper;
import com.aicode.saas.module.tenant.mapper.TenantMemberMapper;
import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.stereotype.Service;

import java.util.ArrayList;
import java.util.List;

/**
 * 老板看板数据范围支撑服务，集中处理负责人范围、租户查询条件和越界数据二次过滤。
 */
@Service
public class TenantBossDashboardScopeService {
    private final ObjectProvider<RbacPermissionService> rbacPermissionServiceProvider;
    private final ObjectProvider<TenantMemberMapper> tenantMemberMapperProvider;
    private final ObjectProvider<TenantDepartmentMapper> tenantDepartmentMapperProvider;

    /**
     * 注入数据范围解析依赖，允许单元测试传入空依赖以验证纯查询和过滤逻辑。
     */
    public TenantBossDashboardScopeService(ObjectProvider<RbacPermissionService> rbacPermissionServiceProvider,
                                           ObjectProvider<TenantMemberMapper> tenantMemberMapperProvider,
                                           ObjectProvider<TenantDepartmentMapper> tenantDepartmentMapperProvider) {
        this.rbacPermissionServiceProvider = rbacPermissionServiceProvider;
        this.tenantMemberMapperProvider = tenantMemberMapperProvider;
        this.tenantDepartmentMapperProvider = tenantDepartmentMapperProvider;
    }

    /**
     * 计算当前角色可读取的最小负责人范围，owner/admin 可读全租户，普通成员只能读本人。
     */
    public List<Long> readableOwnerScope(Long tenantId, Long currentUserId, String roleCode) {
        return new CrmDataScopeResolver(rbacPermissionServiceProvider, tenantMemberMapperProvider,
                tenantDepartmentMapperProvider)
                .readableOwnerUserIds(tenantId, currentUserId, roleCode, null);
    }

    /**
     * 构造商机查询条件，始终绑定租户和状态，再叠加普通成员负责人范围。
     */
    public QueryWrapper<Opportunity> opportunityQuery(Long tenantId, String status, List<Long> ownerScope) {
        QueryWrapper<Opportunity> query = new QueryWrapper<Opportunity>().eq("tenant_id", tenantId);
        if (status != null) {
            query.eq("status", status);
        }
        applyOwnerScope(query, ownerScope);
        return query;
    }

    /**
     * 构造线索查询条件，转化统计必须始终绑定租户和最小负责人范围。
     */
    public QueryWrapper<Lead> leadQuery(Long tenantId, List<Long> ownerScope) {
        QueryWrapper<Lead> query = new QueryWrapper<Lead>().eq("tenant_id", tenantId);
        applyOwnerScope(query, ownerScope);
        return query;
    }

    /**
     * 构造老板看板跟进任务查询条件，保留已完成和待处理任务以支持过程动作和风险统计。
     */
    public QueryWrapper<FollowTask> followTaskQuery(Long tenantId, List<Long> ownerScope) {
        QueryWrapper<FollowTask> query = new QueryWrapper<FollowTask>().eq("tenant_id", tenantId);
        applyOwnerScope(query, ownerScope);
        return query;
    }

    /**
     * 构造客户查询条件，转化统计必须始终绑定租户和最小负责人范围。
     */
    public QueryWrapper<Customer> customerQuery(Long tenantId, List<Long> ownerScope) {
        QueryWrapper<Customer> query = new QueryWrapper<Customer>().eq("tenant_id", tenantId);
        applyOwnerScope(query, ownerScope);
        return query;
    }

    /**
     * 二次过滤当前租户和负责人范围内的线索，防御异常 Mapper 返回越界数据。
     */
    public List<Lead> filterLeads(List<Lead> leads, Long tenantId, List<Long> ownerScope) {
        List<Lead> rows = new ArrayList<>();
        for (Lead lead : leads) {
            if (isCurrentOwnerLead(lead, tenantId, ownerScope)) {
                rows.add(lead);
            }
        }
        return rows;
    }

    /**
     * 二次过滤当前租户和负责人范围内的客户，防御异常 Mapper 返回越界数据。
     */
    public List<Customer> filterCustomers(List<Customer> customers, Long tenantId, List<Long> ownerScope) {
        List<Customer> rows = new ArrayList<>();
        for (Customer customer : customers) {
            if (isCurrentOwnerCustomer(customer, tenantId, ownerScope)) {
                rows.add(customer);
            }
        }
        return rows;
    }

    /**
     * 二次过滤当前租户和负责人范围内的商机，防御异常 Mapper 返回越界数据。
     */
    public List<Opportunity> filterOpportunities(List<Opportunity> opportunities, Long tenantId,
                                                 List<Long> ownerScope) {
        List<Opportunity> rows = new ArrayList<>();
        for (Opportunity opportunity : opportunities) {
            if (isCurrentOwnerOpportunity(opportunity, tenantId, ownerScope)) {
                rows.add(opportunity);
            }
        }
        return rows;
    }

    /**
     * 判断线索是否属于当前租户和当前可见负责人范围。
     */
    public boolean isCurrentOwnerLead(Lead lead, Long tenantId, List<Long> ownerScope) {
        return lead != null
                && tenantId.equals(lead.getTenantId())
                && ownerMatches(ownerScope, lead.getOwnerUserId());
    }

    /**
     * 判断客户是否属于当前租户和当前可见负责人范围。
     */
    public boolean isCurrentOwnerCustomer(Customer customer, Long tenantId, List<Long> ownerScope) {
        return customer != null
                && tenantId.equals(customer.getTenantId())
                && ownerMatches(ownerScope, customer.getOwnerUserId());
    }

    /**
     * 判断跟进任务是否属于当前租户和当前可见负责人范围。
     */
    public boolean isCurrentOwnerFollowTask(FollowTask task, Long tenantId, List<Long> ownerScope) {
        return task != null
                && tenantId.equals(task.getTenantId())
                && ownerMatches(ownerScope, task.getOwnerUserId());
    }

    /**
     * 判断商机是否属于当前租户和当前可见负责人范围。
     */
    public boolean isCurrentOwnerOpportunity(Opportunity opportunity, Long tenantId, List<Long> ownerScope) {
        return opportunity != null
                && tenantId.equals(opportunity.getTenantId())
                && ownerMatches(ownerScope, opportunity.getOwnerUserId());
    }

    /**
     * 判断负责人是否落在当前数据范围内，null 表示全租户，空集合表示无可读数据。
     */
    public boolean ownerMatches(List<Long> ownerScope, Long ownerUserId) {
        return ownerScope == null || ownerScope.contains(ownerUserId);
    }

    /**
     * 对查询追加服务端负责人集合条件，确保部门主管和普通成员不能通过参数扩大范围。
     */
    public <T> void applyOwnerScope(QueryWrapper<T> query, List<Long> ownerScope) {
        if (ownerScope == null) {
            return;
        }
        if (ownerScope.isEmpty()) {
            query.apply("1 = 0");
        } else if (ownerScope.size() == 1) {
            query.eq("owner_user_id", ownerScope.get(0));
        } else {
            query.in("owner_user_id", ownerScope);
        }
    }
}
