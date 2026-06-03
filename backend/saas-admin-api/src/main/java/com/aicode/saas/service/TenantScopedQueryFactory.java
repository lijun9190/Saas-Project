package com.aicode.saas.service;

import com.aicode.saas.module.crm.model.Customer;
import com.aicode.saas.module.crm.model.CustomerAttachment;
import com.aicode.saas.module.crm.model.CustomerBusinessRecord;
import com.aicode.saas.module.crm.model.CustomerCommunication;
import com.aicode.saas.module.crm.model.Contact;
import com.aicode.saas.module.crm.model.AutomationExecutionLog;
import com.aicode.saas.module.crm.model.AutomationRule;
import com.aicode.saas.module.crm.model.FollowTask;
import com.aicode.saas.module.crm.model.CustomerNote;
import com.aicode.saas.module.crm.model.CustomerLifecycleHistory;
import com.aicode.saas.module.crm.model.CustomerOwnerHistory;
import com.aicode.saas.module.crm.model.CustomerScoreHistory;
import com.aicode.saas.module.crm.model.Lead;
import com.aicode.saas.module.crm.model.LeadAssignmentHistory;
import com.aicode.saas.module.crm.model.LeadFollowRecord;
import com.aicode.saas.module.crm.model.MemberSalesTarget;
import com.aicode.saas.module.crm.model.Opportunity;
import com.aicode.saas.module.crm.model.OpportunityStageHistory;
import com.aicode.saas.module.crm.model.TenantCrmSetting;
import com.aicode.saas.module.billing.model.Order;
import com.aicode.saas.module.billing.model.Subscription;
import com.aicode.saas.module.tenant.model.TenantMember;
import com.aicode.saas.module.tenant.model.TenantDepartment;
import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;

import java.util.Collection;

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
     * 创建客户查询并追加服务端负责人数据范围，空集合代表无可读负责人。
     */
    public QueryWrapper<Customer> customerQueryWithOwners(Collection<Long> ownerUserIds) {
        return applyOwnerScope(customerQuery(), ownerUserIds);
    }

    /**
     * 创建联系人查询条件，同时绑定当前租户和客户编号，避免客户联系人跨租户串读。
     */
    public QueryWrapper<Contact> contactQuery(Long customerId) {
        return new QueryWrapper<Contact>()
                .eq("tenant_id", tenantId)
                .eq("customer_id", customerId);
    }

    /**
     * 创建客户负责人历史查询条件，同时绑定当前租户和客户编号，避免负责人交接轨迹跨租户串读。
     */
    public QueryWrapper<CustomerOwnerHistory> customerOwnerHistoryQuery(Long customerId) {
        return new QueryWrapper<CustomerOwnerHistory>()
                .eq("tenant_id", tenantId)
                .eq("customer_id", customerId);
    }

    /**
     * 创建客户生命周期历史查询条件，同时绑定当前租户和客户编号，避免阶段轨迹跨租户串读。
     */
    public QueryWrapper<CustomerLifecycleHistory> customerLifecycleHistoryQuery(Long customerId) {
        return new QueryWrapper<CustomerLifecycleHistory>()
                .eq("tenant_id", tenantId)
                .eq("customer_id", customerId);
    }

    /**
     * 创建客户内部备注查询条件，同时绑定当前租户和客户编号，避免协作备注跨租户串读。
     */
    public QueryWrapper<CustomerNote> customerNoteQuery(Long customerId) {
        return new QueryWrapper<CustomerNote>()
                .eq("tenant_id", tenantId)
                .eq("customer_id", customerId)
                .eq("deleted", 0);
    }

    /**
     * 创建客户附件元数据查询条件，同时绑定当前租户和客户编号，避免附件元数据跨客户串读。
     */
    public QueryWrapper<CustomerAttachment> customerAttachmentQuery(Long customerId) {
        return new QueryWrapper<CustomerAttachment>()
                .eq("tenant_id", tenantId)
                .eq("customer_id", customerId);
    }

    /**
     * 创建客户沟通记录查询条件，同时绑定当前租户和客户编号，避免沟通历史跨客户串读。
     */
    public QueryWrapper<CustomerCommunication> customerCommunicationQuery(Long customerId) {
        return new QueryWrapper<CustomerCommunication>()
                .eq("tenant_id", tenantId)
                .eq("customer_id", customerId);
    }

    /**
     * 创建客户业务记录查询条件，同时绑定当前租户和客户编号，避免合同记录跨客户串读。
     */
    public QueryWrapper<CustomerBusinessRecord> customerBusinessRecordQuery(Long customerId) {
        return new QueryWrapper<CustomerBusinessRecord>()
                .eq("tenant_id", tenantId)
                .eq("customer_id", customerId);
    }

    /**
     * 创建客户评分历史查询条件，同时绑定当前租户和客户编号，避免评分变化轨迹跨租户串读。
     */
    public QueryWrapper<CustomerScoreHistory> customerScoreHistoryQuery(Long customerId) {
        return new QueryWrapper<CustomerScoreHistory>()
                .eq("tenant_id", tenantId)
                .eq("customer_id", customerId);
    }

    /**
     * 创建线索跟进记录查询条件，同时绑定当前租户和线索编号，避免同编号线索跨租户串读。
     */
    public QueryWrapper<LeadFollowRecord> leadFollowRecordQuery(Long leadId) {
        return new QueryWrapper<LeadFollowRecord>()
                .eq("tenant_id", tenantId)
                .eq("lead_id", leadId);
    }

    /**
     * 创建线索负责人历史查询条件，同时绑定当前租户和线索编号，避免跨租户查看分配轨迹。
     */
    public QueryWrapper<LeadAssignmentHistory> leadAssignmentHistoryQuery(Long leadId) {
        return new QueryWrapper<LeadAssignmentHistory>()
                .eq("tenant_id", tenantId)
                .eq("lead_id", leadId);
    }

    /**
     * 创建商机查询条件，默认绑定当前租户，销售漏斗和待办统计都必须从该边界继续追加条件。
     */
    public QueryWrapper<Opportunity> opportunityQuery() {
        return new QueryWrapper<Opportunity>().eq("tenant_id", tenantId);
    }

    /**
     * 创建商机查询并追加服务端负责人数据范围，部门主管可传入多个成员负责人。
     */
    public QueryWrapper<Opportunity> opportunityQueryWithOwners(Collection<Long> ownerUserIds) {
        return applyOwnerScope(opportunityQuery(), ownerUserIds);
    }

    /**
     * 创建商机阶段历史查询条件，同时绑定当前租户和客户编号，避免客户时间线跨租户读取商机过程。
     */
    public QueryWrapper<OpportunityStageHistory> opportunityStageHistoryQuery(Long customerId) {
        return new QueryWrapper<OpportunityStageHistory>()
                .eq("tenant_id", tenantId)
                .eq("customer_id", customerId);
    }

    /**
     * 创建跟进任务查询条件，默认绑定当前租户，今日待办和完成动作都必须从该边界继续追加条件。
     */
    public QueryWrapper<FollowTask> followTaskQuery() {
        return new QueryWrapper<FollowTask>().eq("tenant_id", tenantId);
    }

    /**
     * 创建跟进任务查询并追加服务端负责人数据范围，避免前端 owner 参数绕过。
     */
    public QueryWrapper<FollowTask> followTaskQueryWithOwners(Collection<Long> ownerUserIds) {
        return applyOwnerScope(followTaskQuery(), ownerUserIds);
    }

    /**
     * 创建自定义自动化规则查询条件，默认绑定当前租户，避免规则额度和规则列表跨企业串读。
     */
    public QueryWrapper<AutomationRule> automationRuleQuery() {
        return new QueryWrapper<AutomationRule>().eq("tenant_id", tenantId);
    }

    /**
     * 创建自动化执行日志查询条件，默认绑定当前租户，避免工作台读取其他企业自动化记录。
     */
    public QueryWrapper<AutomationExecutionLog> automationExecutionLogQuery() {
        return new QueryWrapper<AutomationExecutionLog>().eq("tenant_id", tenantId);
    }

    /**
     * 创建公开线索表单查询条件，默认绑定当前租户，避免表单 key 配置跨企业串读。
     */
    public QueryWrapper<com.aicode.saas.module.crm.model.TenantLeadForm> tenantLeadFormQuery() {
        return new QueryWrapper<com.aicode.saas.module.crm.model.TenantLeadForm>().eq("tenant_id", tenantId);
    }

    /**
     * 创建租户 CRM 设置查询条件，设置表按租户唯一记录读取，避免前端传入租户编号切换规则。
     */
    public QueryWrapper<TenantCrmSetting> tenantCrmSettingQuery() {
        return new QueryWrapper<TenantCrmSetting>().eq("tenant_id", tenantId);
    }

    /**
     * 创建成员查询条件，默认绑定当前租户，避免成员管理跨企业读取或修改。
     */
    public QueryWrapper<TenantMember> tenantMemberQuery() {
        return new QueryWrapper<TenantMember>().eq("tenant_id", tenantId);
    }

    /**
     * 创建租户部门查询条件，所有组织结构读写都必须绑定当前租户。
     */
    public QueryWrapper<TenantDepartment> tenantDepartmentQuery() {
        return new QueryWrapper<TenantDepartment>().eq("tenant_id", tenantId);
    }

    /**
     * 创建成员销售目标查询条件，默认绑定当前租户，避免成员目标读取或更新跨企业命中。
     */
    public QueryWrapper<MemberSalesTarget> memberSalesTargetQuery() {
        return new QueryWrapper<MemberSalesTarget>().eq("tenant_id", tenantId);
    }

    /**
     * 创建订单查询条件，默认绑定当前租户，支付和订阅入口必须在该边界内处理订单。
     */
    public QueryWrapper<Order> orderQuery() {
        return new QueryWrapper<Order>().eq("tenant_id", tenantId);
    }

    /**
     * 创建订阅查询条件，默认绑定当前租户，避免套餐权益和订阅激活串租户。
     */
    public QueryWrapper<Subscription> subscriptionQuery() {
        return new QueryWrapper<Subscription>().eq("tenant_id", tenantId);
    }

    /**
     * 在线索查询上追加服务端负责人数据范围，null 表示全租户，空集合表示无数据。
     */
    public QueryWrapper<Lead> leadQueryWithOwners(Collection<Long> ownerUserIds) {
        return applyOwnerScope(leadQuery(), ownerUserIds);
    }

    /**
     * 将负责人集合追加到任意含 owner_user_id 的 CRM 查询，统一处理空集合的无数据语义。
     */
    private <T> QueryWrapper<T> applyOwnerScope(QueryWrapper<T> query, Collection<Long> ownerUserIds) {
        if (ownerUserIds == null) {
            return query;
        }
        if (ownerUserIds.isEmpty()) {
            return query.apply("1 = 0");
        }
        if (ownerUserIds.size() == 1) {
            return query.eq("owner_user_id", ownerUserIds.iterator().next());
        }
        return query.in("owner_user_id", ownerUserIds);
    }
}
