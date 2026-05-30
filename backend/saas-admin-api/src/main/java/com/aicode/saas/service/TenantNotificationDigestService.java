package com.aicode.saas.service;

import com.aicode.saas.module.crm.mapper.CustomerMapper;
import com.aicode.saas.module.crm.mapper.FollowTaskMapper;
import com.aicode.saas.module.crm.mapper.OpportunityMapper;
import com.aicode.saas.module.crm.model.Customer;
import com.aicode.saas.module.crm.model.FollowTask;
import com.aicode.saas.module.crm.model.Opportunity;
import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * 租户通知摘要服务，聚合当前用户每日待办摘要供工作台和站内通知入口展示。
 */
@Service
public class TenantNotificationDigestService {
    private static final int DEFAULT_STALE_OPPORTUNITY_DAYS = 7;

    private final ObjectProvider<FollowTaskMapper> followTaskMapperProvider;
    private final ObjectProvider<CustomerMapper> customerMapperProvider;
    private final ObjectProvider<OpportunityMapper> opportunityMapperProvider;
    private ObjectProvider<TenantContractRenewalService> contractRenewalServiceProvider;

    /**
     * 注入摘要所需 Mapper，所有聚合查询都以当前租户和当前用户作为服务端边界。
     */
    @Autowired
    public TenantNotificationDigestService(ObjectProvider<FollowTaskMapper> followTaskMapperProvider,
                                           ObjectProvider<CustomerMapper> customerMapperProvider,
                                           ObjectProvider<OpportunityMapper> opportunityMapperProvider) {
        this.followTaskMapperProvider = followTaskMapperProvider;
        this.customerMapperProvider = customerMapperProvider;
        this.opportunityMapperProvider = opportunityMapperProvider;
    }

    /**
     * 查询当前用户每日待办摘要，首期只返回站内和工作台展示所需计数，不触发邮件或外部发送。
     */
    public Map<String, Object> currentUserDailyDigest(Long tenantId, Long currentUserId) {
        List<FollowTask> tasks = requireFollowTaskMapper().selectList(new QueryWrapper<FollowTask>()
                .eq("tenant_id", tenantId)
                .eq("owner_user_id", currentUserId)
                .eq("status", "pending"));
        List<Customer> customers = requireCustomerMapper().selectList(new QueryWrapper<Customer>()
                .eq("tenant_id", tenantId)
                .eq("owner_user_id", currentUserId));
        List<Opportunity> opportunities = requireOpportunityMapper().selectList(new QueryWrapper<Opportunity>()
                .eq("tenant_id", tenantId)
                .eq("owner_user_id", currentUserId)
                .eq("status", "open"));
        return row(
                "todayTaskCount", todayTaskCount(tasks, tenantId, currentUserId),
                "overdueTaskCount", overdueTaskCount(tasks, tenantId, currentUserId),
                "priorityCustomerCount", priorityCustomerCount(customers, tenantId, currentUserId),
                "staleOpportunityCount", staleOpportunityCount(opportunities, tenantId, currentUserId),
                "expiringContractCount", expiringContractCount(tenantId, currentUserId),
                "generatedAt", LocalDateTime.now()
        );
    }

    /**
     * 注入合同续约服务，用于每日摘要展示即将到期合同数量。
     */
    @Autowired(required = false)
    public void setContractRenewalServiceProvider(ObjectProvider<TenantContractRenewalService> contractRenewalServiceProvider) {
        this.contractRenewalServiceProvider = contractRenewalServiceProvider;
    }

    /**
     * 统计即将到期合同数量，组件缺失时返回 0 兼容旧测试。
     */
    private int expiringContractCount(Long tenantId, Long currentUserId) {
        TenantContractRenewalService service = contractRenewalServiceProvider == null
                ? null : contractRenewalServiceProvider.getIfAvailable();
        return service == null ? 0 : service.expiringContracts(tenantId, currentUserId, "member").size();
    }

    /**
     * 统计今日及以前到期的待办任务，今日工作摘要需要把逾期任务也纳入当日处理范围。
     */
    private int todayTaskCount(List<FollowTask> tasks, Long tenantId, Long currentUserId) {
        int count = 0;
        LocalDate tomorrow = LocalDate.now().plusDays(1);
        for (FollowTask task : tasks) {
            if (isCurrentPendingTask(task, tenantId, currentUserId)
                    && task.getDueAt() != null
                    && task.getDueAt().isBefore(tomorrow.atStartOfDay())) {
                count++;
            }
        }
        return count;
    }

    /**
     * 统计已经逾期的未完成任务，用于每日摘要突出必须优先处理的行动项。
     */
    private int overdueTaskCount(List<FollowTask> tasks, Long tenantId, Long currentUserId) {
        int count = 0;
        LocalDateTime todayStart = LocalDate.now().atStartOfDay();
        for (FollowTask task : tasks) {
            if (isCurrentPendingTask(task, tenantId, currentUserId)
                    && task.getDueAt() != null
                    && task.getDueAt().isBefore(todayStart)) {
                count++;
            }
        }
        return count;
    }

    /**
     * 统计重点客户，vip 和 high 都进入每日摘要，帮助销售优先处理高价值客户。
     */
    private int priorityCustomerCount(List<Customer> customers, Long tenantId, Long currentUserId) {
        int count = 0;
        for (Customer customer : customers) {
            if (customer != null && tenantId.equals(customer.getTenantId())
                    && currentUserId.equals(customer.getOwnerUserId())
                    && ("vip".equals(customer.getPriority()) || "high".equals(customer.getPriority()))) {
                count++;
            }
        }
        return count;
    }

    /**
     * 统计超过默认停留天数仍未推进的开放商机，后续可扩展为读取租户阶段配置阈值。
     */
    private int staleOpportunityCount(List<Opportunity> opportunities, Long tenantId, Long currentUserId) {
        int count = 0;
        LocalDateTime threshold = LocalDateTime.now().minusDays(DEFAULT_STALE_OPPORTUNITY_DAYS);
        for (Opportunity opportunity : opportunities) {
            if (opportunity != null && tenantId.equals(opportunity.getTenantId())
                    && currentUserId.equals(opportunity.getOwnerUserId())
                    && "open".equals(opportunity.getStatus())
                    && opportunityUpdatedAt(opportunity).isBefore(threshold)) {
                count++;
            }
        }
        return count;
    }

    /**
     * 判断任务是否仍属于当前用户未完成范围，二次过滤用于防御异常 Mapper 或测试桩返回越界数据。
     */
    private boolean isCurrentPendingTask(FollowTask task, Long tenantId, Long currentUserId) {
        return task != null
                && tenantId.equals(task.getTenantId())
                && currentUserId.equals(task.getOwnerUserId())
                && "pending".equals(task.getStatus());
    }

    /**
     * 读取商机最后更新时间，历史数据缺失时回落创建时间，仍缺失则按当前时间避免误报停滞。
     */
    private LocalDateTime opportunityUpdatedAt(Opportunity opportunity) {
        if (opportunity.getUpdatedAt() != null) {
            return opportunity.getUpdatedAt();
        }
        if (opportunity.getCreatedAt() != null) {
            return opportunity.getCreatedAt();
        }
        return LocalDateTime.now();
    }

    /**
     * 获取跟进任务 Mapper，每日待办摘要必须读取真实任务数据。
     */
    private FollowTaskMapper requireFollowTaskMapper() {
        FollowTaskMapper mapper = followTaskMapperProvider == null ? null : followTaskMapperProvider.getIfAvailable();
        if (mapper == null) {
            throw new IllegalStateException("跟进任务组件不可用");
        }
        return mapper;
    }

    /**
     * 获取客户 Mapper，重点客户摘要必须读取真实客户数据。
     */
    private CustomerMapper requireCustomerMapper() {
        CustomerMapper mapper = customerMapperProvider == null ? null : customerMapperProvider.getIfAvailable();
        if (mapper == null) {
            throw new IllegalStateException("客户组件不可用");
        }
        return mapper;
    }

    /**
     * 获取商机 Mapper，停滞商机摘要必须读取真实商机数据。
     */
    private OpportunityMapper requireOpportunityMapper() {
        OpportunityMapper mapper = opportunityMapperProvider == null ? null : opportunityMapperProvider.getIfAvailable();
        if (mapper == null) {
            throw new IllegalStateException("商机组件不可用");
        }
        return mapper;
    }

    /**
     * 按顺序构造摘要响应，保持前端展示字段稳定。
     */
    private Map<String, Object> row(Object... values) {
        Map<String, Object> data = new LinkedHashMap<>();
        for (int i = 0; i < values.length; i += 2) {
            data.put(String.valueOf(values[i]), values[i + 1]);
        }
        return data;
    }
}
