package com.aicode.saas.service;

import com.aicode.saas.module.billing.mapper.EntitlementUsageMapper;
import com.aicode.saas.module.billing.mapper.PlanEntitlementMapper;
import com.aicode.saas.module.billing.mapper.SubscriptionMapper;
import com.aicode.saas.module.billing.model.EntitlementUsage;
import com.aicode.saas.module.billing.model.PlanEntitlementDefinition;
import com.aicode.saas.module.billing.model.Subscription;
import com.aicode.saas.module.crm.mapper.AttachmentMapper;
import com.aicode.saas.module.crm.mapper.AutomationRuleMapper;
import com.aicode.saas.module.crm.mapper.ContractMapper;
import com.aicode.saas.module.crm.mapper.CustomerMapper;
import com.aicode.saas.module.crm.mapper.LeadMapper;
import com.aicode.saas.module.crm.mapper.OpportunityMapper;
import com.aicode.saas.module.crm.mapper.TenantImportBatchMapper;
import com.aicode.saas.module.crm.model.Attachment;
import com.aicode.saas.module.crm.model.AutomationRule;
import com.aicode.saas.module.crm.model.TenantImportBatch;
import com.aicode.saas.module.tenant.mapper.TenantMemberMapper;
import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;

import java.time.LocalDateTime;
import java.time.YearMonth;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * 正式商用用量计量服务，统一解释套餐数量限额和按月用量口径。
 */
@Service
public class CommercialUsageMeterService {
    private static final long MB = 1024L * 1024L;
    private static final String EXPORT_USAGE_FEATURE = "export";

    private static final List<UsageMetric> METRICS = Collections.unmodifiableList(Arrays.asList(
            new UsageMetric("member.limit", "成员数", "quantity", "人", "tenant_member"),
            new UsageMetric("customer.limit", "客户数", "quantity", "个", "crm_customer"),
            new UsageMetric("lead.limit", "线索数", "quantity", "条", "crm_lead"),
            new UsageMetric("opportunity.limit", "商机数", "quantity", "个", "crm_opportunity"),
            new UsageMetric("contract.limit", "合同数", "quantity", "份", "crm_contract"),
            new UsageMetric("attachment.storage.mb", "附件容量", "quantity", "MB", "crm_attachment.file_size"),
            new UsageMetric("automation.rule.limit", "自动化规则数", "quantity", "条", "crm_automation_rule"),
            new UsageMetric("export.monthly", "月导出次数", "usage", "次/月", "billing_entitlement_usage.export"),
            new UsageMetric("import.batch.monthly", "月导入批次数", "usage", "批/月", "crm_import_batch")
    ));

    private final ObjectProvider<SubscriptionMapper> subscriptionMapperProvider;
    private final ObjectProvider<PlanEntitlementMapper> entitlementMapperProvider;
    private final ObjectProvider<TenantMemberMapper> memberMapperProvider;
    private final ObjectProvider<CustomerMapper> customerMapperProvider;
    private final ObjectProvider<LeadMapper> leadMapperProvider;
    private final ObjectProvider<OpportunityMapper> opportunityMapperProvider;
    private final ObjectProvider<ContractMapper> contractMapperProvider;
    private final ObjectProvider<AttachmentMapper> attachmentMapperProvider;
    private final ObjectProvider<AutomationRuleMapper> automationRuleMapperProvider;
    private final ObjectProvider<EntitlementUsageMapper> entitlementUsageMapperProvider;
    private final ObjectProvider<TenantImportBatchMapper> importBatchMapperProvider;

    /**
     * 注入所有业务元数据 Mapper，用量统计只读取计数和附件大小元数据。
     */
    @Autowired
    public CommercialUsageMeterService(ObjectProvider<SubscriptionMapper> subscriptionMapperProvider,
                                       ObjectProvider<PlanEntitlementMapper> entitlementMapperProvider,
                                       ObjectProvider<TenantMemberMapper> memberMapperProvider,
                                       ObjectProvider<CustomerMapper> customerMapperProvider,
                                       ObjectProvider<LeadMapper> leadMapperProvider,
                                       ObjectProvider<OpportunityMapper> opportunityMapperProvider,
                                       ObjectProvider<ContractMapper> contractMapperProvider,
                                       ObjectProvider<AttachmentMapper> attachmentMapperProvider,
                                       ObjectProvider<AutomationRuleMapper> automationRuleMapperProvider,
                                       ObjectProvider<EntitlementUsageMapper> entitlementUsageMapperProvider,
                                       ObjectProvider<TenantImportBatchMapper> importBatchMapperProvider) {
        this.subscriptionMapperProvider = subscriptionMapperProvider;
        this.entitlementMapperProvider = entitlementMapperProvider;
        this.memberMapperProvider = memberMapperProvider;
        this.customerMapperProvider = customerMapperProvider;
        this.leadMapperProvider = leadMapperProvider;
        this.opportunityMapperProvider = opportunityMapperProvider;
        this.contractMapperProvider = contractMapperProvider;
        this.attachmentMapperProvider = attachmentMapperProvider;
        this.automationRuleMapperProvider = automationRuleMapperProvider;
        this.entitlementUsageMapperProvider = entitlementUsageMapperProvider;
        this.importBatchMapperProvider = importBatchMapperProvider;
    }

    /**
     * 生成租户当前套餐用量摘要，平台和租户展示都复用同一字段口径。
     */
    public Map<String, Object> tenantUsageSummary(Long tenantId) {
        Subscription subscription = activeSubscription(tenantId);
        String planCode = subscription.getPlanCode();
        Map<String, PlanEntitlementDefinition> entitlements = entitlementDefinitions(planCode);
        List<Map<String, Object>> rows = new ArrayList<>();
        List<String> entitlementCodes = new ArrayList<>();
        for (UsageMetric metric : METRICS) {
            PlanEntitlementDefinition entitlement = entitlements.get(metric.code);
            long limitValue = entitlement == null || entitlement.getLimitValue() == null
                    ? 0L : entitlement.getLimitValue().longValue();
            long usedValue = usedValue(tenantId, metric.code);
            entitlementCodes.add(metric.code);
            rows.add(row(
                    "entitlementCode", metric.code,
                    "entitlementName", entitlement == null ? metric.name : entitlement.getEntitlementName(),
                    "entitlementType", metric.type,
                    "limitValue", limitValue,
                    "usedValue", usedValue,
                    "remainingValue", Math.max(limitValue - usedValue, 0L),
                    "unit", entitlement == null || entitlement.getUnit() == null ? metric.unit : entitlement.getUnit(),
                    "allowOverage", entitlement != null && entitlement.isAllowOverage(),
                    "usageSource", metric.source
            ));
        }
        return row(
                "tenantId", tenantId,
                "planCode", planCode,
                "entitlementCodes", entitlementCodes,
                "rows", rows
        );
    }

    /**
     * 平台侧查询指定租户用量摘要，复用租户摘要以避免运营后台和拦截器口径分裂。
     */
    public Map<String, Object> platformTenantUsageSummary(Long tenantId) {
        return tenantUsageSummary(tenantId);
    }

    /**
     * 查询当前租户可用订阅，用量摘要必须绑定当前正式商用或历史 active 套餐。
     */
    private Subscription activeSubscription(Long tenantId) {
        Subscription subscription = require(subscriptionMapperProvider, "订阅查询组件不可用")
                .selectOne(new QueryWrapper<Subscription>()
                        .eq("tenant_id", tenantId)
                        .notIn("status", "canceled", "archived")
                        .last("limit 1"));
        if (subscription == null || !isUsageReadableSubscription(subscription)) {
            throw new IllegalStateException("当前租户未开通有效订阅");
        }
        return subscription;
    }

    /**
     * 判断订阅是否可用于展示用量，暂停和到期仍允许读取摘要但不能新增资源。
     */
    private boolean isUsageReadableSubscription(Subscription subscription) {
        return Arrays.asList("active", "trialing", "pending_formal", "formal", "suspended", "expired")
                .contains(subscription.getStatus());
    }

    /**
     * 读取套餐定义的数量和用量权益，未定义的指标仍返回 0 限额便于运营发现配置缺口。
     */
    private Map<String, PlanEntitlementDefinition> entitlementDefinitions(String planCode) {
        List<PlanEntitlementDefinition> rows = require(entitlementMapperProvider, "套餐权益组件不可用")
                .selectList(new QueryWrapper<PlanEntitlementDefinition>()
                        .eq("plan_code", planCode)
                        .in("entitlement_type", Arrays.asList("quantity", "usage")));
        Map<String, PlanEntitlementDefinition> result = new HashMap<>();
        if (rows != null) {
            for (PlanEntitlementDefinition entitlement : rows) {
                if (entitlement != null && planCode.equals(entitlement.getPlanCode())) {
                    result.put(entitlement.getEntitlementCode(), entitlement);
                }
            }
        }
        return result;
    }

    /**
     * 按统一编码分发到对应元数据统计方法，所有分支都必须携带租户条件。
     */
    private long usedValue(Long tenantId, String entitlementCode) {
        if ("member.limit".equals(entitlementCode)) {
            return count(memberMapperProvider, tenantId, "成员组件不可用");
        }
        if ("customer.limit".equals(entitlementCode)) {
            return count(customerMapperProvider, tenantId, "客户组件不可用");
        }
        if ("lead.limit".equals(entitlementCode)) {
            return count(leadMapperProvider, tenantId, "线索组件不可用");
        }
        if ("opportunity.limit".equals(entitlementCode)) {
            return count(opportunityMapperProvider, tenantId, "商机组件不可用");
        }
        if ("contract.limit".equals(entitlementCode)) {
            return count(contractMapperProvider, tenantId, "合同组件不可用");
        }
        if ("attachment.storage.mb".equals(entitlementCode)) {
            return attachmentUsedMb(tenantId);
        }
        if ("automation.rule.limit".equals(entitlementCode)) {
            return require(automationRuleMapperProvider, "自动化规则组件不可用")
                    .selectCount(new QueryWrapper<AutomationRule>()
                            .eq("tenant_id", tenantId)
                            .eq("status", "active"));
        }
        if ("export.monthly".equals(entitlementCode)) {
            return exportUsage(tenantId);
        }
        if ("import.batch.monthly".equals(entitlementCode)) {
            return importBatchUsage(tenantId);
        }
        return 0L;
    }

    /**
     * 统计普通业务对象数量，默认按 tenant_id 隔离。
     */
    private long count(ObjectProvider<? extends com.baomidou.mybatisplus.core.mapper.BaseMapper<?>> provider,
                       Long tenantId, String missingMessage) {
        Long count = require(provider, missingMessage).selectCount(tenantQuery(tenantId));
        return count == null ? 0L : count;
    }

    /**
     * 按附件元数据累计容量并向上取整到 MB，不读取任何物理文件内容。
     */
    private long attachmentUsedMb(Long tenantId) {
        List<Attachment> attachments = require(attachmentMapperProvider, "附件组件不可用")
                .selectList(new QueryWrapper<Attachment>()
                        .eq("tenant_id", tenantId)
                        .eq("deleted", false));
        long bytes = 0L;
        if (attachments != null) {
            for (Attachment attachment : attachments) {
                if (attachment != null && tenantId.equals(attachment.getTenantId())
                        && !Boolean.TRUE.equals(attachment.getDeleted())) {
                    bytes += attachment.getFileSize() == null ? 0L : attachment.getFileSize();
                }
            }
        }
        return bytes <= 0L ? 0L : (bytes + MB - 1L) / MB;
    }

    /**
     * 查询本月导出已消费次数，沿用现有 billing_entitlement_usage 的 export 功能键。
     */
    private long exportUsage(Long tenantId) {
        EntitlementUsage usage = require(entitlementUsageMapperProvider, "权益使用记录组件不可用")
                .selectOne(new QueryWrapper<EntitlementUsage>()
                        .eq("tenant_id", tenantId)
                        .eq("feature_code", EXPORT_USAGE_FEATURE)
                        .eq("period_month", YearMonth.now().toString()));
        return usage == null ? 0L : usage.getUsedCount();
    }

    /**
     * 统计本月导入批次数，批次表只读取元数据和创建时间，不读取导入内容。
     */
    private long importBatchUsage(Long tenantId) {
        YearMonth currentMonth = YearMonth.now();
        LocalDateTime start = currentMonth.atDay(1).atStartOfDay();
        LocalDateTime end = currentMonth.plusMonths(1).atDay(1).atStartOfDay();
        Long count = require(importBatchMapperProvider, "导入批次组件不可用")
                .selectCount(new QueryWrapper<TenantImportBatch>()
                        .eq("tenant_id", tenantId)
                        .ge("created_at", start)
                        .lt("created_at", end));
        return count == null ? 0L : count;
    }

    /**
     * 创建基础租户查询条件，避免各统计分支遗漏 tenant_id。
     */
    private <T> QueryWrapper<T> tenantQuery(Long tenantId) {
        return new QueryWrapper<T>().eq("tenant_id", tenantId);
    }

    /**
     * 获取必需 Mapper，用量计量缺少真实数据源时不能静默返回成功。
     */
    private <T> T require(ObjectProvider<T> provider, String message) {
        T mapper = provider == null ? null : provider.getIfAvailable();
        if (mapper == null) {
            throw new IllegalStateException(message);
        }
        return mapper;
    }

    /**
     * 构造保持字段顺序的响应 Map，便于前端和测试稳定读取用量字段。
     */
    private Map<String, Object> row(Object... values) {
        Map<String, Object> data = new LinkedHashMap<>();
        for (int i = 0; i + 1 < values.length; i += 2) {
            data.put(String.valueOf(values[i]), values[i + 1]);
        }
        return data;
    }

    /**
     * 用量指标目录项，绑定权益编码、默认展示和元数据来源说明。
     */
    private static class UsageMetric {
        private final String code;
        private final String name;
        private final String type;
        private final String unit;
        private final String source;

        /**
         * 创建用量指标定义，目录只描述口径不保存任何租户业务数据。
         */
        private UsageMetric(String code, String name, String type, String unit, String source) {
            this.code = code;
            this.name = name;
            this.type = type;
            this.unit = unit;
            this.source = source;
        }
    }
}
