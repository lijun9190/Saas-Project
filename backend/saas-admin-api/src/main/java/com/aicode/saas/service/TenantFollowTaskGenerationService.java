package com.aicode.saas.service;

import com.aicode.saas.module.audit.mapper.AuditLogMapper;
import com.aicode.saas.module.audit.model.AuditLog;
import com.aicode.saas.module.crm.mapper.AutomationExecutionLogMapper;
import com.aicode.saas.module.crm.mapper.AutomationRuleMapper;
import com.aicode.saas.module.crm.mapper.CustomerMapper;
import com.aicode.saas.module.crm.mapper.FollowTaskMapper;
import com.aicode.saas.module.crm.mapper.OpportunityMapper;
import com.aicode.saas.module.crm.mapper.TenantCrmSettingMapper;
import com.aicode.saas.module.crm.model.AutomationExecutionLog;
import com.aicode.saas.module.crm.model.AutomationRule;
import com.aicode.saas.module.crm.model.Customer;
import com.aicode.saas.module.crm.model.FollowTask;
import com.aicode.saas.module.crm.model.Opportunity;
import com.aicode.saas.module.crm.model.TenantCrmSetting;
import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * 租户跟进任务生成服务，负责按客户活跃度和客户优先级批量生成客户来源跟进任务。
 */
@Service
public class TenantFollowTaskGenerationService {
    private static final Logger log = LoggerFactory.getLogger(TenantFollowTaskGenerationService.class);
    private static final ObjectMapper JSON_MAPPER = new ObjectMapper();
    private static final int DEFAULT_STALE_CUSTOMER_DAYS = 30;
    private static final int DEFAULT_DUE_SOON_TASK_HOURS = 24;
    private static final int DEFAULT_OPPORTUNITY_CLOSE_REMINDER_DAYS = 7;
    private static final int DEFAULT_CUSTOMER_PRIORITY_SCORE_WEIGHT = 65;
    private static final int DEFAULT_CUSTOMER_UNFOLLOWED_SCORE_WEIGHT = 20;
    private static final int DEFAULT_CUSTOMER_OPPORTUNITY_SCORE_WEIGHT = 35;

    private final ObjectProvider<CustomerMapper> customerMapperProvider;
    private final ObjectProvider<FollowTaskMapper> followTaskMapperProvider;
    private final ObjectProvider<OpportunityMapper> opportunityMapperProvider;
    private final ObjectProvider<AuditLogMapper> auditLogMapperProvider;
    private FollowTaskMapper followTaskMapper;
    private OpportunityMapper opportunityMapper;
    private TenantCrmSettingMapper tenantCrmSettingMapper;
    private AutomationExecutionLogMapper automationExecutionLogMapper;
    private AutomationRuleMapper automationRuleMapper;

    /**
     * 注入任务生成所需 Mapper，客户读取、任务写入和审计记录都必须绑定服务端租户边界。
     */
    @Autowired
    public TenantFollowTaskGenerationService(ObjectProvider<CustomerMapper> customerMapperProvider,
                                             ObjectProvider<FollowTaskMapper> followTaskMapperProvider,
                                             ObjectProvider<OpportunityMapper> opportunityMapperProvider,
                                             ObjectProvider<AuditLogMapper> auditLogMapperProvider) {
        this.customerMapperProvider = customerMapperProvider;
        this.followTaskMapperProvider = followTaskMapperProvider;
        this.opportunityMapperProvider = opportunityMapperProvider;
        this.auditLogMapperProvider = auditLogMapperProvider;
    }

    /**
     * 提供旧控制台门面手动构造入口，兼容门面中按字段注入的可选 Mapper。
     */
    public TenantFollowTaskGenerationService(ObjectProvider<CustomerMapper> customerMapperProvider,
                                             FollowTaskMapper followTaskMapper,
                                             OpportunityMapper opportunityMapper,
                                             ObjectProvider<AuditLogMapper> auditLogMapperProvider) {
        this(customerMapperProvider, (ObjectProvider<FollowTaskMapper>) null,
                (ObjectProvider<OpportunityMapper>) null, auditLogMapperProvider);
        this.followTaskMapper = followTaskMapper;
        this.opportunityMapper = opportunityMapper;
    }

    /**
     * 注入租户 CRM 设置 Mapper，用于读取长期未跟进阈值和客户评分权重。
     */
    @Autowired(required = false)
    public void setTenantCrmSettingMapper(TenantCrmSettingMapper tenantCrmSettingMapper) {
        this.tenantCrmSettingMapper = tenantCrmSettingMapper;
    }

    /**
     * 注入自动化执行日志 Mapper，用于记录每次批量生成的创建数和跳过数。
     */
    @Autowired(required = false)
    public void setAutomationExecutionLogMapper(AutomationExecutionLogMapper automationExecutionLogMapper) {
        this.automationExecutionLogMapper = automationExecutionLogMapper;
    }

    /**
     * 注入自动化规则 Mapper，用于读取租户配置的长期未跟进提醒规则。
     */
    @Autowired(required = false)
    public void setAutomationRuleMapper(AutomationRuleMapper automationRuleMapper) {
        this.automationRuleMapper = automationRuleMapper;
    }

    /**
     * 为长期未跟进客户批量生成客户来源跟进任务，按当前角色可见范围处理并跳过已有待办的客户。
     */
    public Map<String, Object> createStaleCustomerFollowTasks(Long tenantId, Long actorUserId, String roleCode) {
        CustomerMapper customerMapper = requireCustomerMapper();
        FollowTaskMapper followTaskMapper = requireFollowTaskMapper();
        Long ownerScope = effectiveCrmOwnerScope(actorUserId, roleCode, null);
        List<Customer> customers = filterCurrentOwnerCustomers(
                customerMapper.selectList(tenantCustomerQuery(tenantId, ownerScope)), tenantId, ownerScope);
        TenantCrmSetting crmSetting = loadTenantCrmSetting(tenantId);
        int staleCustomerThresholdDays = crmSetting.getStaleCustomerDays() == null
                ? DEFAULT_STALE_CUSTOMER_DAYS
                : crmSetting.getStaleCustomerDays();
        int createdCount = 0;
        int skippedCount = 0;
        List<Long> createdCustomerIds = new ArrayList<>();
        for (Customer customer : customers) {
            Map<String, Object> activity = customerActivitySummary(customer, staleCustomerThresholdDays);
            if (!"stale".equals(activity.get("activityStatus"))) {
                continue;
            }
            if (customer.getOwnerUserId() == null || hasPendingCustomerFollowTask(tenantId, customer.getId())) {
                // 已有未完成客户任务时不再重复生成，避免销售工作台出现多条同客户待办。
                skippedCount++;
                continue;
            }
            FollowTask task = new FollowTask(null, tenantId, customer.getOwnerUserId(), "customer", customer.getId(),
                    "跟进长期未跟进客户：" + customer.getName(),
                    "系统根据长期未跟进客户提醒自动生成，请尽快重新推进客户关系。",
                    LocalDateTime.now().plusDays(1));
            followTaskMapper.insert(task);
            createdCount++;
            createdCustomerIds.add(customer.getId());
        }
        if (createdCount > 0) {
            writeTenantAuditLog(tenantId, actorUserId, "follow_task.stale_customer_created",
                    "为长期未跟进客户生成跟进任务 " + createdCount + " 条");
        }
        recordAutomationExecutionLog(tenantId, "stale_customer_follow_task", "长期未跟进客户跟进任务",
                "manual", "success", createdCount, skippedCount,
                "长期未跟进阈值=" + staleCustomerThresholdDays + "天");
        return row("createdCount", createdCount, "skippedCount", skippedCount,
                "staleCustomerThresholdDays", staleCustomerThresholdDays,
                "createdCustomerIds", createdCustomerIds);
    }

    /**
     * 试运行长期未跟进客户自动化规则，只返回影响范围，不创建任务和日志。
     */
    public Map<String, Object> previewStaleCustomerAutomationRule(Long tenantId, Long actorUserId,
                                                                  String roleCode, Long ruleId) {
        AutomationRule rule = loadStaleCustomerAutomationRule(tenantId, ruleId);
        StaleCustomerRuleConfig config = staleCustomerRuleConfig(rule);
        StaleCustomerRuleResult result = evaluateStaleCustomerRule(tenantId, actorUserId, roleCode, config, false);
        return row("affectedCustomerCount", result.createdCount, "taskCount", result.createdCount,
                "skippedCount", result.skippedCount,
                "staleCustomerThresholdDays", config.staleDays);
    }

    /**
     * 正式执行长期未跟进客户自动化规则，按规则配置创建任务并记录执行日志。
     */
    public Map<String, Object> executeStaleCustomerAutomationRule(Long tenantId, Long actorUserId,
                                                                  String roleCode, Long ruleId) {
        AutomationRule rule = loadStaleCustomerAutomationRule(tenantId, ruleId);
        StaleCustomerRuleConfig config = staleCustomerRuleConfig(rule);
        StaleCustomerRuleResult result = evaluateStaleCustomerRule(tenantId, actorUserId, roleCode, config, true);
        if (result.createdCount > 0) {
            writeTenantAuditLog(tenantId, actorUserId, "follow_task.stale_customer_automation_created",
                    "按自动化规则为长期未跟进客户生成跟进任务 " + result.createdCount + " 条");
        }
        recordAutomationExecutionLog(tenantId, ruleCode(rule), rule.getName(), rule.getTriggerType(),
                "success", result.createdCount, result.skippedCount,
                "长期未跟进阈值=" + config.staleDays + "天");
        return row("createdCount", result.createdCount, "skippedCount", result.skippedCount,
                "staleCustomerThresholdDays", config.staleDays,
                "createdCustomerIds", result.createdCustomerIds);
    }

    /**
     * 为重点客户生成客户来源跟进任务，跳过已有待办客户，避免同一重点客户被重复提醒。
     */
    public Map<String, Object> createPriorityCustomerFollowTasks(Long tenantId, Long actorUserId, String roleCode) {
        Long ownerScope = effectiveCrmOwnerScope(actorUserId, roleCode, null);
        List<Customer> customers = filterCurrentOwnerCustomers(
                requireCustomerMapper().selectList(tenantCustomerQuery(tenantId, ownerScope)), tenantId, ownerScope);
        int createdCount = 0;
        int skippedCount = 0;
        List<Long> createdCustomerIds = new ArrayList<>();
        for (Customer customer : customers) {
            String priority = customerPriority(customer);
            if (!"vip".equals(priority) && !"high".equals(priority)) {
                continue;
            }
            if (customer.getOwnerUserId() == null || hasPendingCustomerFollowTask(tenantId, customer.getId())) {
                // 重点客户已存在待办时只计入跳过，避免销售工作台出现重复客户任务。
                skippedCount++;
                continue;
            }
            Map<String, Object> activity = customerActivitySummary(customer);
            int score = customerScore(customer, safeLong(activity.get("unfollowedDays")),
                    customerOpenOpportunityAmountCent(customer));
            FollowTask task = new FollowTask(null, tenantId, customer.getOwnerUserId(), "customer", customer.getId(),
                    "跟进重点客户：" + customer.getName(),
                    "系统根据客户优先级和客户评分自动生成，客户评分=" + score + "（" + customerScoreLevel(score)
                            + "），请优先确认客户推进状态。",
                    LocalDateTime.now().plusDays(1).withHour(18).withMinute(0).withSecond(0).withNano(0));
            requireFollowTaskMapper().insert(task);
            createdCount++;
            createdCustomerIds.add(customer.getId());
        }
        if (createdCount > 0) {
            writeTenantAuditLog(tenantId, actorUserId, "follow_task.priority_customer_created",
                    "为重点客户生成跟进任务 " + createdCount + " 条");
        }
        recordAutomationExecutionLog(tenantId, "priority_customer_follow_task", "重点客户跟进任务",
                "manual", "success", createdCount, skippedCount, "重点客户任务生成");
        return row("createdCount", createdCount, "skippedCount", skippedCount,
                "createdCustomerIds", createdCustomerIds);
    }

    /**
     * 获取客户 Mapper，批量任务生成必须真实读取当前租户客户池。
     */
    private CustomerMapper requireCustomerMapper() {
        CustomerMapper customerMapper = customerMapperProvider == null ? null : customerMapperProvider.getIfAvailable();
        if (customerMapper == null) {
            throw new IllegalStateException("客户查询组件不可用");
        }
        return customerMapper;
    }

    /**
     * 获取跟进任务 Mapper，批量生成必须真实写入 crm_follow_task 并查询待办去重。
     */
    private FollowTaskMapper requireFollowTaskMapper() {
        FollowTaskMapper mapper = followTaskMapper;
        if (mapper == null && followTaskMapperProvider != null) {
            mapper = followTaskMapperProvider.getIfAvailable();
        }
        if (mapper == null) {
            throw new IllegalStateException("跟进任务组件不可用");
        }
        return mapper;
    }

    /**
     * 获取可选商机 Mapper，组件缺失时客户评分仅使用优先级和跟进状态。
     */
    private OpportunityMapper optionalOpportunityMapper() {
        if (opportunityMapper != null) {
            return opportunityMapper;
        }
        return opportunityMapperProvider == null ? null : opportunityMapperProvider.getIfAvailable();
    }

    /**
     * 计算 CRM 读取负责人范围：owner/admin 可读取全量，其他租户角色只能读取本人客户。
     */
    private Long effectiveCrmOwnerScope(Long currentUserId, String roleCode, Long requestedOwnerUserId) {
        if (canReadAllCrm(roleCode)) {
            return requestedOwnerUserId;
        }
        return currentUserId;
    }

    /**
     * 判断当前租户角色是否拥有 CRM 全量读取范围，现阶段仅开放给 owner 和 admin。
     */
    private boolean canReadAllCrm(String roleCode) {
        return roleCode == null || "owner".equals(roleCode) || "admin".equals(roleCode);
    }

    /**
     * 构造客户查询条件，负责人范围继续叠加在 tenant_id 上，避免普通成员读取他人客户。
     */
    private QueryWrapper<Customer> tenantCustomerQuery(Long tenantId, Long ownerUserId) {
        QueryWrapper<Customer> query = tenantScope(tenantId).customerQuery();
        if (ownerUserId != null) {
            query.eq("owner_user_id", ownerUserId);
        }
        return query;
    }

    /**
     * 过滤当前租户和当前可见负责人范围内的客户，防御异常 Mapper 返回跨租户或跨负责人数据。
     */
    private List<Customer> filterCurrentOwnerCustomers(List<Customer> customers, Long tenantId, Long ownerScope) {
        List<Customer> rows = new ArrayList<>();
        if (customers == null) {
            return rows;
        }
        for (Customer customer : customers) {
            if (isCurrentOwnerCustomer(customer, tenantId, ownerScope)) {
                rows.add(customer);
            }
        }
        return rows;
    }

    /**
     * 判断客户是否属于当前租户和当前可见负责人范围。
     */
    private boolean isCurrentOwnerCustomer(Customer customer, Long tenantId, Long ownerScope) {
        return customer != null
                && tenantId.equals(customer.getTenantId())
                && (ownerScope == null || ownerScope.equals(customer.getOwnerUserId()));
    }

    /**
     * 汇总客户最近跟进状态，长期未跟进阈值由租户设置决定，避免所有企业固定 30 天口径。
     */
    private Map<String, Object> customerActivitySummary(Customer customer) {
        return customerActivitySummary(customer, staleCustomerThresholdDays(customer.getTenantId()));
    }

    /**
     * 汇总客户最近跟进状态，长期未跟进阈值由租户设置决定，避免所有企业固定 30 天口径。
     */
    private Map<String, Object> customerActivitySummary(Customer customer, int staleCustomerThresholdDays) {
        LocalDateTime lastFollowAt = latestCompletedCustomerFollowAt(customer);
        LocalDateTime baseline = lastFollowAt == null ? customer.getCreatedAt() : lastFollowAt;
        Long unfollowedDays = baseline == null ? null : ChronoUnit.DAYS.between(baseline.toLocalDate(), LocalDate.now());
        String status = customerActivityStatus(lastFollowAt, unfollowedDays, staleCustomerThresholdDays);
        return row(
                "lastFollowAt", lastFollowAt,
                "unfollowedDays", unfollowedDays,
                "activityStatus", status,
                "activityStatusName", customerActivityStatusName(status)
        );
    }

    /**
     * 查询当前客户最近一次已完成跟进，所有条件都绑定租户和客户编号，避免跨租户或跨客户数据混入生成规则。
     */
    private LocalDateTime latestCompletedCustomerFollowAt(Customer customer) {
        FollowTaskMapper mapper = requireFollowTaskMapper();
        if (customer.getId() == null) {
            return null;
        }
        List<FollowTask> tasks = mapper.selectList(tenantScope(customer.getTenantId())
                .followTaskQuery()
                .eq("source_type", "customer")
                .eq("source_id", customer.getId())
                .eq("status", "completed")
                .orderByDesc("completed_at"));
        if (tasks == null) {
            return null;
        }
        for (FollowTask task : tasks) {
            if (isCompletedCurrentCustomerFollowTask(task, customer.getTenantId(), customer.getId())) {
                return task.getCompletedAt();
            }
        }
        return null;
    }

    /**
     * 对 Mapper 返回结果做防御校验，避免异常数据把其他租户、其他客户或未完成任务混入客户活跃度。
     */
    private boolean isCompletedCurrentCustomerFollowTask(FollowTask task, Long tenantId, Long customerId) {
        return task != null
                && tenantId.equals(task.getTenantId())
                && "customer".equals(task.getSourceType())
                && customerId.equals(task.getSourceId())
                && "completed".equals(task.getStatus())
                && task.getCompletedAt() != null;
    }

    /**
     * 判断客户是否已经存在未完成跟进任务，自动生成提醒时必须去重避免重复待办打扰销售。
     */
    private boolean hasPendingCustomerFollowTask(Long tenantId, Long customerId) {
        if (customerId == null) {
            return false;
        }
        Long count = requireFollowTaskMapper().selectCount(tenantScope(tenantId).followTaskQuery()
                .eq("source_type", "customer")
                .eq("source_id", customerId)
                .eq("status", "pending"));
        return count != null && count > 0;
    }

    /**
     * 按指定阈值判断长期未跟进，缺省仍保持 30 天以兼容历史客户列表。
     */
    private String customerActivityStatus(LocalDateTime lastFollowAt, Long unfollowedDays, int staleCustomerThresholdDays) {
        if (lastFollowAt == null) {
            return "none";
        }
        if (unfollowedDays != null && unfollowedDays >= staleCustomerThresholdDays) {
            return "stale";
        }
        return "recent";
    }

    /**
     * 将客户活跃度状态转换为前端可直接展示的中文文案。
     */
    private String customerActivityStatusName(String status) {
        if ("recent".equals(status)) {
            return "近期跟进";
        }
        if ("stale".equals(status)) {
            return "长期未跟进";
        }
        return "暂无跟进";
    }

    /**
     * 汇总客户当前推进中商机金额，客户评分使用当前租户和客户编号双重条件，避免跨客户金额混入评分。
     */
    private long customerOpenOpportunityAmountCent(Customer customer) {
        OpportunityMapper mapper = optionalOpportunityMapper();
        if (mapper == null || customer.getId() == null) {
            return 0L;
        }
        List<Opportunity> opportunities = mapper.selectList(tenantScope(customer.getTenantId())
                .opportunityQuery()
                .eq("customer_id", customer.getId())
                .eq("status", "open"));
        if (opportunities == null) {
            return 0L;
        }
        long amountCent = 0L;
        for (Opportunity opportunity : opportunities) {
            if (isCurrentCustomerOpportunity(opportunity, customer.getTenantId(), customer.getId())
                    && "open".equals(opportunity.getStatus())) {
                amountCent += safeAmountCent(opportunity);
            }
        }
        return amountCent;
    }

    /**
     * 对商机查询结果做当前租户和当前客户防御校验，避免异常 Mapper 返回影响客户评分。
     */
    private boolean isCurrentCustomerOpportunity(Opportunity opportunity, Long tenantId, Long customerId) {
        return opportunity != null
                && tenantId.equals(opportunity.getTenantId())
                && customerId.equals(opportunity.getCustomerId());
    }

    /**
     * 计算客户评分，优先级决定基础分，未跟进天数和推进中商机金额用于上调处理优先级。
     */
    private int customerScore(Customer customer, long unfollowedDays, long openOpportunityAmountCent) {
        TenantCrmSetting setting = loadTenantCrmSetting(customer.getTenantId());
        int priorityWeight = safeCustomerPriorityScoreWeight(setting);
        int unfollowedWeight = safeCustomerUnfollowedScoreWeight(setting);
        int opportunityWeight = safeCustomerOpportunityScoreWeight(setting);
        int score;
        String priority = customerPriority(customer);
        if ("vip".equals(priority)) {
            score = priorityWeight;
        } else if ("high".equals(priority)) {
            score = Math.round(priorityWeight * 0.7f);
        } else {
            score = Math.round(priorityWeight * 0.3f);
        }
        score += (int) Math.min(Math.max(unfollowedDays, 0L), unfollowedWeight);
        score += (int) Math.min(openOpportunityAmountCent / 10000L, opportunityWeight);
        return Math.min(score, 100);
    }

    /**
     * 将客户评分转换为销售可理解的处理等级，前端可直接展示而不重复实现评分规则。
     */
    private String customerScoreLevel(int score) {
        if (score >= 85) {
            return "高价值";
        }
        if (score >= 60) {
            return "重点关注";
        }
        if (score >= 30) {
            return "跟进培育";
        }
        return "普通维护";
    }

    /**
     * 返回客户当前优先级，历史数据为空时按普通客户处理。
     */
    private String customerPriority(Customer customer) {
        String priority = optionalString(customer.getPriority());
        return priority == null ? "normal" : priority;
    }

    /**
     * 读取长期未跟进客户阈值，设置缺失或 Mapper 不可用时保持 30 天默认口径。
     */
    private int staleCustomerThresholdDays(Long tenantId) {
        TenantCrmSetting setting = loadTenantCrmSetting(tenantId);
        return setting.getStaleCustomerDays() == null ? DEFAULT_STALE_CUSTOMER_DAYS : setting.getStaleCustomerDays();
    }

    /**
     * 读取租户 CRM 设置，数据库不可用时返回内存默认对象，避免批量生成任务因配置表缺失中断。
     */
    private TenantCrmSetting loadTenantCrmSetting(Long tenantId) {
        if (tenantCrmSettingMapper == null) {
            return defaultTenantCrmSetting(tenantId);
        }
        try {
            TenantCrmSetting setting = tenantCrmSettingMapper.selectOne(tenantScope(tenantId).tenantCrmSettingQuery());
            return setting == null ? defaultTenantCrmSetting(tenantId) : setting;
        } catch (RuntimeException ex) {
            log.warn("租户CRM设置读取失败，已回落默认配置: tenantId={}, errorType={}",
                    tenantId, ex.getClass().getSimpleName());
            return defaultTenantCrmSetting(tenantId);
        }
    }

    /**
     * 构造租户 CRM 设置默认值，任务生成使用与工作台一致的默认评分权重和长期未跟进阈值。
     */
    private TenantCrmSetting defaultTenantCrmSetting(Long tenantId) {
        return new TenantCrmSetting(null, tenantId, DEFAULT_STALE_CUSTOMER_DAYS, 0L,
                DEFAULT_DUE_SOON_TASK_HOURS, DEFAULT_OPPORTUNITY_CLOSE_REMINDER_DAYS,
                DEFAULT_CUSTOMER_PRIORITY_SCORE_WEIGHT, DEFAULT_CUSTOMER_UNFOLLOWED_SCORE_WEIGHT,
                DEFAULT_CUSTOMER_OPPORTUNITY_SCORE_WEIGHT, null);
    }

    /**
     * 读取客户优先级评分权重，兼容历史配置行缺少新字段的情况。
     */
    private int safeCustomerPriorityScoreWeight(TenantCrmSetting setting) {
        return setting.getCustomerPriorityScoreWeight() == null
                ? DEFAULT_CUSTOMER_PRIORITY_SCORE_WEIGHT
                : setting.getCustomerPriorityScoreWeight();
    }

    /**
     * 读取客户未跟进评分权重，兼容历史配置行缺少新字段的情况。
     */
    private int safeCustomerUnfollowedScoreWeight(TenantCrmSetting setting) {
        return setting.getCustomerUnfollowedScoreWeight() == null
                ? DEFAULT_CUSTOMER_UNFOLLOWED_SCORE_WEIGHT
                : setting.getCustomerUnfollowedScoreWeight();
    }

    /**
     * 读取客户商机金额评分权重，兼容历史配置行缺少新字段的情况。
     */
    private int safeCustomerOpportunityScoreWeight(TenantCrmSetting setting) {
        return setting.getCustomerOpportunityScoreWeight() == null
                ? DEFAULT_CUSTOMER_OPPORTUNITY_SCORE_WEIGHT
                : setting.getCustomerOpportunityScoreWeight();
    }

    /**
     * 写入租户侧关键动作审计日志，Mapper 缺失时保持静默兼容无数据库测试场景。
     */
    private void writeTenantAuditLog(Long tenantId, Long actorUserId, String action, String detail) {
        AuditLogMapper auditLogMapper = auditLogMapperProvider == null ? null : auditLogMapperProvider.getIfAvailable();
        if (auditLogMapper == null) {
            return;
        }
        auditLogMapper.insert(new AuditLog(null, tenantId, actorUserId, action, detail));
    }

    /**
     * 写入自动化执行日志，执行日志失败不阻断已生成的业务任务，避免监控表异常影响销售待办。
     */
    private void recordAutomationExecutionLog(Long tenantId, String ruleCode, String ruleName, String triggerType,
                                              String status, int createdCount, int skippedCount, String detail) {
        if (automationExecutionLogMapper == null) {
            return;
        }
        try {
            automationExecutionLogMapper.insert(new AutomationExecutionLog(null, tenantId, ruleCode, ruleName,
                    triggerType, status, createdCount, skippedCount, detail, LocalDateTime.now()));
        } catch (RuntimeException ex) {
            log.warn("自动化执行日志写入失败，已跳过: tenantId={}, ruleCode={}, errorType={}",
                    tenantId, ruleCode, ex.getClass().getSimpleName());
        }
    }

    /**
     * 创建当前租户的查询工厂，CRM 读写入口必须通过该工厂追加租户边界。
     */
    private TenantScopedQueryFactory tenantScope(Long tenantId) {
        return TenantScopedQueryFactory.forTenant(tenantId);
    }

    /**
     * 金额字段兜底为 0，避免历史脏数据导致客户评分异常。
     */
    private long safeAmountCent(Opportunity opportunity) {
        return opportunity.getAmountCent() == null ? 0L : opportunity.getAmountCent().longValue();
    }

    /**
     * 将统计字段转换为长整型，异常数据按 0 处理，避免单条脏数据导致任务生成中断。
     */
    private long safeLong(Object value) {
        if (value instanceof Number) {
            return ((Number) value).longValue();
        }
        if (value == null) {
            return 0L;
        }
        try {
            return Long.parseLong(String.valueOf(value).trim());
        } catch (NumberFormatException ex) {
            return 0L;
        }
    }

    /**
     * 读取可选文本，空白字符串按未配置处理。
     */
    private String optionalString(Object value) {
        if (value == null) {
            return null;
        }
        String text = String.valueOf(value).trim();
        return text.isEmpty() ? null : text;
    }

    /**
     * 组装接口返回行，保持旧门面的 Map 响应结构不变。
     */
    private Map<String, Object> row(Object... values) {
        Map<String, Object> data = new LinkedHashMap<>();
        for (int i = 0; i < values.length; i += 2) {
            data.put(String.valueOf(values[i]), values[i + 1]);
        }
        return data;
    }

    /**
     * 加载当前租户指定的长期未跟进客户自动化规则，并校验规则类型和启停状态。
     */
    private AutomationRule loadStaleCustomerAutomationRule(Long tenantId, Long ruleId) {
        if (automationRuleMapper == null) {
            throw new IllegalStateException("自动化规则组件不可用");
        }
        AutomationRule rule = automationRuleMapper.selectOne(tenantScope(tenantId).automationRuleQuery()
                .eq("id", ruleId)
                .eq("trigger_type", "customer_inactive")
                .eq("action_type", "create_follow_task")
                .eq("status", "active"));
        if (rule == null || !tenantId.equals(rule.getTenantId()) || Boolean.FALSE.equals(rule.getEnabled())) {
            throw new IllegalArgumentException("自动化规则不存在或不可用");
        }
        return rule;
    }

    /**
     * 解析长期未跟进规则配置，条件控制未跟进天数，动作控制任务文案和到期天数。
     */
    private StaleCustomerRuleConfig staleCustomerRuleConfig(AutomationRule rule) {
        Map<String, Object> condition = jsonConfig(rule.getConditionConfig());
        Map<String, Object> action = jsonConfig(rule.getActionConfig());
        int staleDays = positiveInt(condition.get("staleDays"), DEFAULT_STALE_CUSTOMER_DAYS, "长期未跟进天数必须大于 0");
        int dueDays = positiveInt(action.get("dueDays"), 1, "长期未跟进任务到期天数必须大于 0");
        String title = optionalString(action.get("title"));
        String content = optionalString(action.get("content"));
        return new StaleCustomerRuleConfig(staleDays, dueDays,
                title == null ? "跟进长期未跟进客户" : title,
                content == null ? "系统根据长期未跟进客户提醒自动生成，请尽快重新推进客户关系。" : content);
    }

    /**
     * 评估长期未跟进规则，试运行只统计数量，正式执行才创建任务。
     */
    private StaleCustomerRuleResult evaluateStaleCustomerRule(Long tenantId, Long actorUserId, String roleCode,
                                                              StaleCustomerRuleConfig config, boolean writeTask) {
        Long ownerScope = effectiveCrmOwnerScope(actorUserId, roleCode, null);
        List<Customer> customers = filterCurrentOwnerCustomers(
                requireCustomerMapper().selectList(tenantCustomerQuery(tenantId, ownerScope)), tenantId, ownerScope);
        StaleCustomerRuleResult result = new StaleCustomerRuleResult();
        for (Customer customer : customers) {
            Map<String, Object> activity = customerActivitySummary(customer, config.staleDays);
            if (!"stale".equals(activity.get("activityStatus"))) {
                continue;
            }
            if (customer.getOwnerUserId() == null || hasPendingCustomerFollowTask(tenantId, customer.getId())) {
                result.skippedCount++;
                continue;
            }
            result.createdCount++;
            result.createdCustomerIds.add(customer.getId());
            if (writeTask) {
                FollowTask task = new FollowTask(null, tenantId, customer.getOwnerUserId(), "customer", customer.getId(),
                        config.title + "：" + customer.getName(), config.content,
                        LocalDateTime.now().plusDays(config.dueDays));
                requireFollowTaskMapper().insert(task);
            }
        }
        return result;
    }

    /**
     * 解析规则 JSON 配置，空配置按空对象处理，非法配置返回清晰业务错误。
     */
    private Map<String, Object> jsonConfig(String text) {
        String value = optionalString(text);
        if (value == null) {
            return java.util.Collections.emptyMap();
        }
        try {
            return JSON_MAPPER.readValue(value, new TypeReference<Map<String, Object>>() {});
        } catch (Exception ex) {
            throw new IllegalArgumentException("自动化规则配置不是有效 JSON");
        }
    }

    /**
     * 读取正整数配置，未配置时使用默认值，非法值直接拒绝执行规则。
     */
    private int positiveInt(Object value, int defaultValue, String message) {
        if (value == null || String.valueOf(value).trim().isEmpty()) {
            return defaultValue;
        }
        try {
            int parsed = Integer.parseInt(String.valueOf(value).trim());
            if (parsed <= 0) {
                throw new IllegalArgumentException(message);
            }
            return parsed;
        } catch (NumberFormatException ex) {
            throw new IllegalArgumentException(message);
        }
    }

    /**
     * 生成稳定规则编码，优先使用重复保护键，否则使用规则编号兜底。
     */
    private String ruleCode(AutomationRule rule) {
        String repeatProtectKey = optionalString(rule.getRepeatProtectKey());
        return repeatProtectKey == null ? "automation_rule_" + rule.getId() : repeatProtectKey;
    }

    /**
     * 长期未跟进规则动作配置，封装任务文案和到期时间策略。
     */
    private static class StaleCustomerRuleConfig {
        private final int staleDays;
        private final int dueDays;
        private final String title;
        private final String content;

        private StaleCustomerRuleConfig(int staleDays, int dueDays, String title, String content) {
            this.staleDays = staleDays;
            this.dueDays = dueDays;
            this.title = title;
            this.content = content;
        }
    }

    /**
     * 长期未跟进规则评估结果，试运行和正式执行共用同一统计口径。
     */
    private static class StaleCustomerRuleResult {
        private int createdCount;
        private int skippedCount;
        private final List<Long> createdCustomerIds = new ArrayList<>();
    }
}
