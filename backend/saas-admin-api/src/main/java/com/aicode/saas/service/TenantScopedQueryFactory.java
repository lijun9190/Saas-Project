package com.aicode.saas.service;

import com.aicode.saas.module.crm.model.Customer;
import com.aicode.saas.module.crm.model.Lead;
import com.aicode.saas.module.crm.model.LeadFollowRecord;
import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;

/**
 * 租户查询工厂，统一为租户业务查询追加 tenant_id 边界条件。
 */
public class TenantScopedQueryFactory {
    private final Long tenantId;

    /**
     * 创建当前租户的查询工厂，租户编号必须来自服务端可信登录上下文。
     */
    private TenantScopedQueryFactory(Long tenantId) {
        if (tenantId == null) {
            throw new IllegalArgumentException("租户编号不能为空");
        }
        this.tenantId = tenantId;
    }

    /**
     * 按租户编号创建查询工厂，后续业务查询都从该入口继续追加条件。
     */
    public static TenantScopedQueryFactory forTenant(Long tenantId) {
        return new TenantScopedQueryFactory(tenantId);
    }

    /**
     * 创建线索查询条件，默认绑定当前租户，调用方只能在该边界内追加筛选。
     */
    public QueryWrapper<Lead> leadQuery() {
        return new QueryWrapper<Lead>().eq("tenant_id", tenantId);
    }

    /**
     * 创建客户查询条件，默认绑定当前租户，避免客户列表、详情和导出遗漏租户条件。
     */
    public QueryWrapper<Customer> customerQuery() {
        return new QueryWrapper<Customer>().eq("tenant_id", tenantId);
    }

    /**
     * 创建线索跟进记录查询条件，同时绑定当前租户和线索编号，避免同编号线索跨租户串读。
     */
    public QueryWrapper<LeadFollowRecord> leadFollowRecordQuery(Long leadId) {
        return new QueryWrapper<LeadFollowRecord>()
                .eq("tenant_id", tenantId)
                .eq("lead_id", leadId);
    }
}
