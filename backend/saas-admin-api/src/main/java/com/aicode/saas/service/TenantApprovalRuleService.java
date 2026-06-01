package com.aicode.saas.service;

import com.aicode.saas.module.crm.mapper.ApprovalRuleMapper;
import com.aicode.saas.module.crm.mapper.QuoteLineItemMapper;
import com.aicode.saas.module.crm.mapper.QuoteMapper;
import com.aicode.saas.module.crm.model.ApprovalRule;
import com.aicode.saas.module.crm.model.Quote;
import com.aicode.saas.module.crm.model.QuoteLineItem;
import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * 租户审批规则服务，负责判断报价和合同是否触发站内审批阈值。
 */
@Service
public class TenantApprovalRuleService {
    private final ObjectProvider<ApprovalRuleMapper> approvalRuleMapperProvider;
    private final ObjectProvider<QuoteMapper> quoteMapperProvider;
    private final ObjectProvider<QuoteLineItemMapper> quoteLineItemMapperProvider;

    /**
     * 注入审批规则服务依赖，规则缺失时按默认阈值判断。
     */
    @Autowired
    public TenantApprovalRuleService(ObjectProvider<ApprovalRuleMapper> approvalRuleMapperProvider,
                                     ObjectProvider<QuoteMapper> quoteMapperProvider,
                                     ObjectProvider<QuoteLineItemMapper> quoteLineItemMapperProvider) {
        this.approvalRuleMapperProvider = approvalRuleMapperProvider;
        this.quoteMapperProvider = quoteMapperProvider;
        this.quoteLineItemMapperProvider = quoteLineItemMapperProvider;
    }

    /**
     * 判断报价是否需要审批，任一明细折扣低于阈值即进入审批。
     */
    public Map<String, Object> quoteApprovalDecision(Long tenantId, Long quoteId) {
        ApprovalRule rule = loadRule(tenantId);
        Quote quote = requireQuoteMapper().selectOne(new QueryWrapper<Quote>()
                .eq("tenant_id", tenantId)
                .eq("id", quoteId));
        if (quote == null) {
            throw new IllegalArgumentException("报价单不存在或不属于当前企业");
        }
        int minDiscountRate = minDiscountRate(tenantId, quoteId);
        boolean required = minDiscountRate < safeQuoteThreshold(rule);
        return row("approvalRequired", required,
                "triggerReason", required ? "quote_discount_threshold" : "auto_approved",
                "approverRoleCode", rule.getApproverRoleCode(),
                "quoteDiscountThresholdRate", rule.getQuoteDiscountThresholdRate(),
                "actualDiscountRate", minDiscountRate);
    }

    /**
     * 判断合同金额是否需要审批，金额达到阈值时进入审批。
     */
    public Map<String, Object> contractApprovalDecision(Long tenantId, Long amountCent) {
        ApprovalRule rule = loadRule(tenantId);
        long threshold = safeContractThreshold(rule);
        boolean required = threshold > 0 && amountCent != null && amountCent >= threshold;
        return row("approvalRequired", required,
                "triggerReason", required ? "contract_amount_threshold" : "auto_approved",
                "approverRoleCode", rule.getApproverRoleCode(),
                "contractAmountThresholdCent", threshold,
                "actualAmountCent", amountCent == null ? 0L : amountCent);
    }

    /**
     * 读取租户审批规则，缺失时返回默认规则而不阻断业务提交。
     */
    public ApprovalRule loadRule(Long tenantId) {
        ApprovalRuleMapper mapper = approvalRuleMapperProvider == null ? null : approvalRuleMapperProvider.getIfAvailable();
        if (mapper == null) {
            return defaultRule(tenantId);
        }
        ApprovalRule rule = mapper.selectOne(new QueryWrapper<ApprovalRule>().eq("tenant_id", tenantId));
        return rule == null ? defaultRule(tenantId) : rule;
    }

    private ApprovalRule defaultRule(Long tenantId) {
        return new ApprovalRule(null, tenantId, 80, 0L, "sales_manager", null);
    }

    private int minDiscountRate(Long tenantId, Long quoteId) {
        QuoteLineItemMapper mapper = quoteLineItemMapperProvider == null ? null : quoteLineItemMapperProvider.getIfAvailable();
        if (mapper == null) {
            return 100;
        }
        List<QuoteLineItem> items = mapper.selectList(new QueryWrapper<QuoteLineItem>()
                .eq("tenant_id", tenantId)
                .eq("quote_id", quoteId));
        List<QuoteLineItem> currentItems = items == null ? new ArrayList<QuoteLineItem>() : items;
        int min = 100;
        for (QuoteLineItem item : currentItems) {
            if (item != null && tenantId.equals(item.getTenantId()) && quoteId.equals(item.getQuoteId())
                    && item.getDiscountRate() < min) {
                min = item.getDiscountRate();
            }
        }
        return min;
    }

    private int safeQuoteThreshold(ApprovalRule rule) {
        return rule.getQuoteDiscountThresholdRate() == null ? 80 : rule.getQuoteDiscountThresholdRate();
    }

    private long safeContractThreshold(ApprovalRule rule) {
        return rule.getContractAmountThresholdCent() == null ? 0L : rule.getContractAmountThresholdCent();
    }

    private QuoteMapper requireQuoteMapper() {
        QuoteMapper mapper = quoteMapperProvider == null ? null : quoteMapperProvider.getIfAvailable();
        if (mapper == null) {
            throw new IllegalStateException("报价单组件不可用");
        }
        return mapper;
    }

    private Map<String, Object> row(Object... values) {
        Map<String, Object> data = new LinkedHashMap<>();
        for (int i = 0; i < values.length; i += 2) {
            data.put(String.valueOf(values[i]), values[i + 1]);
        }
        return data;
    }
}
