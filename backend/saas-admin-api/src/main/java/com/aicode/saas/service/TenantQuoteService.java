package com.aicode.saas.service;

import com.aicode.saas.module.audit.mapper.AuditLogMapper;
import com.aicode.saas.module.audit.model.AuditLog;
import com.aicode.saas.module.crm.mapper.OpportunityLineItemMapper;
import com.aicode.saas.module.crm.mapper.OpportunityMapper;
import com.aicode.saas.module.crm.mapper.QuoteLineItemMapper;
import com.aicode.saas.module.crm.mapper.QuoteMapper;
import com.aicode.saas.module.crm.model.Opportunity;
import com.aicode.saas.module.crm.model.OpportunityLineItem;
import com.aicode.saas.module.crm.model.Quote;
import com.aicode.saas.module.crm.model.QuoteLineItem;
import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import com.baomidou.mybatisplus.core.conditions.update.UpdateWrapper;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;

import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * 租户报价单服务，负责从商机生成报价、查询报价和状态流转。
 */
@Service
public class TenantQuoteService {
    private final ObjectProvider<OpportunityMapper> opportunityMapperProvider;
    private final ObjectProvider<OpportunityLineItemMapper> opportunityLineItemMapperProvider;
    private final ObjectProvider<QuoteMapper> quoteMapperProvider;
    private final ObjectProvider<QuoteLineItemMapper> quoteLineItemMapperProvider;
    private final ObjectProvider<AuditLogMapper> auditLogMapperProvider;
    private final ObjectProvider<TenantApprovalService> tenantApprovalServiceProvider;
    private final ObjectProvider<TenantApprovalRuleService> tenantApprovalRuleServiceProvider;
    private TenantCustomerObjectAccessService customerObjectAccessService;

    /**
     * 注入报价依赖，报价只复制当前租户商机和明细快照。
     */
    @Autowired
    public TenantQuoteService(ObjectProvider<OpportunityMapper> opportunityMapperProvider,
                              ObjectProvider<OpportunityLineItemMapper> opportunityLineItemMapperProvider,
                              ObjectProvider<QuoteMapper> quoteMapperProvider,
                              ObjectProvider<QuoteLineItemMapper> quoteLineItemMapperProvider,
                              ObjectProvider<AuditLogMapper> auditLogMapperProvider,
                              ObjectProvider<TenantApprovalService> tenantApprovalServiceProvider,
                              ObjectProvider<TenantApprovalRuleService> tenantApprovalRuleServiceProvider) {
        this.opportunityMapperProvider = opportunityMapperProvider;
        this.opportunityLineItemMapperProvider = opportunityLineItemMapperProvider;
        this.quoteMapperProvider = quoteMapperProvider;
        this.quoteLineItemMapperProvider = quoteLineItemMapperProvider;
        this.auditLogMapperProvider = auditLogMapperProvider;
        this.tenantApprovalServiceProvider = tenantApprovalServiceProvider;
        this.tenantApprovalRuleServiceProvider = tenantApprovalRuleServiceProvider;
    }

    /**
     * 兼容单元测试和旧调用方的构造入口，未注入审批服务时保留原有报价状态流转。
     */
    public TenantQuoteService(ObjectProvider<OpportunityMapper> opportunityMapperProvider,
                              ObjectProvider<OpportunityLineItemMapper> opportunityLineItemMapperProvider,
                              ObjectProvider<QuoteMapper> quoteMapperProvider,
                              ObjectProvider<QuoteLineItemMapper> quoteLineItemMapperProvider,
                              ObjectProvider<AuditLogMapper> auditLogMapperProvider) {
        this(opportunityMapperProvider, opportunityLineItemMapperProvider, quoteMapperProvider,
                quoteLineItemMapperProvider, auditLogMapperProvider, null, null);
    }

    /**
     * 兼容已接入审批服务但尚未接入审批规则的构造入口。
     */
    public TenantQuoteService(ObjectProvider<OpportunityMapper> opportunityMapperProvider,
                              ObjectProvider<OpportunityLineItemMapper> opportunityLineItemMapperProvider,
                              ObjectProvider<QuoteMapper> quoteMapperProvider,
                              ObjectProvider<QuoteLineItemMapper> quoteLineItemMapperProvider,
                              ObjectProvider<AuditLogMapper> auditLogMapperProvider,
                              ObjectProvider<TenantApprovalService> tenantApprovalServiceProvider) {
        this(opportunityMapperProvider, opportunityLineItemMapperProvider, quoteMapperProvider,
                quoteLineItemMapperProvider, auditLogMapperProvider, tenantApprovalServiceProvider, null);
    }

    /**
     * 注入统一客户对象访问服务，报价通过真实商机关联客户执行数据范围校验。
     */
    @Autowired(required = false)
    public void setCustomerObjectAccessService(TenantCustomerObjectAccessService customerObjectAccessService) {
        this.customerObjectAccessService = customerObjectAccessService;
    }

    /**
     * 从当前租户商机生成报价单，优先复制商机产品明细，没有明细时使用商机金额生成草稿。
     */
    public Map<String, Object> createQuoteFromOpportunity(Long tenantId, Long actorUserId, String roleCode,
                                                          Long opportunityId, Map<String, Object> body) {
        Opportunity opportunity = loadTenantOpportunity(tenantId, opportunityId);
        requireWritableCustomer(tenantId, actorUserId, roleCode, opportunity);
        List<OpportunityLineItem> sourceItems = loadOpportunityLineItems(tenantId, opportunityId);
        long totalAmount = 0L;
        for (OpportunityLineItem item : sourceItems) {
            if (item != null && tenantId.equals(item.getTenantId()) && opportunityId.equals(item.getOpportunityId())) {
                totalAmount += item.getAmountCent();
            }
        }
        if (totalAmount == 0L) {
            totalAmount = opportunity.getAmountCent() == null ? 0L : opportunity.getAmountCent().longValue();
        }
        Quote quote = new Quote(null, tenantId, opportunityId, generateQuoteNo(tenantId),
                optionalString(body.get("quoteName"), opportunity.getName() + "报价单"),
                "draft", totalAmount, actorUserId);
        requireQuoteMapper().insert(quote);
        for (OpportunityLineItem item : sourceItems) {
            if (item != null && tenantId.equals(item.getTenantId()) && opportunityId.equals(item.getOpportunityId())) {
                requireQuoteLineItemMapper().insert(new QuoteLineItem(null, tenantId, quote.getId(),
                        item.getProductId(), item.getProductName(), item.getQuantity(), item.getUnitPriceCent(),
                        item.getDiscountRate(), item.getAmountCent()));
            }
        }
        writeAudit(tenantId, actorUserId, "quote.created", "商机 " + opportunityId + " 生成报价 " + quote.getQuoteNo());
        return quoteRow(quote);
    }

    /**
     * 查询当前租户报价单，商机编号为空时返回当前租户全部报价。
     */
    public List<Map<String, Object>> tenantQuotes(Long tenantId, Long currentUserId,
                                                  String roleCode, Long opportunityId) {
        if (opportunityId != null) {
            Opportunity opportunity = loadTenantOpportunity(tenantId, opportunityId);
            requireReadableCustomer(tenantId, currentUserId, roleCode, opportunity);
        }
        QueryWrapper<Quote> query = new QueryWrapper<Quote>().eq("tenant_id", tenantId).orderByDesc("created_at");
        if (opportunityId != null) {
            query.eq("opportunity_id", opportunityId);
        }
        List<Quote> quotes = requireQuoteMapper().selectList(query);
        List<Map<String, Object>> rows = new ArrayList<>();
        if (quotes == null) {
            return rows;
        }
        for (Quote quote : quotes) {
            if (quote != null && tenantId.equals(quote.getTenantId())
                    && (opportunityId == null || opportunityId.equals(quote.getOpportunityId()))) {
                Opportunity opportunity = loadTenantOpportunity(tenantId, quote.getOpportunityId());
                if (canReadCustomer(tenantId, currentUserId, roleCode, opportunity)) {
                    rows.add(quoteRow(quote));
                }
            }
        }
        return rows;
    }

    /**
     * 更新报价状态，提交、确认、作废和复制版本由报价状态表达，不接真实支付。
     */
    public Map<String, Object> updateQuoteStatus(Long tenantId, Long actorUserId, String roleCode,
                                                 Long quoteId, String status) {
        String normalized = normalizeQuoteStatus(status);
        Quote quote = requireQuoteMapper().selectOne(new QueryWrapper<Quote>()
                .eq("tenant_id", tenantId)
                .eq("id", quoteId));
        if (quote == null || !tenantId.equals(quote.getTenantId())) {
            throw new IllegalArgumentException("报价单不存在或不属于当前企业");
        }
        Opportunity opportunity = loadTenantOpportunity(tenantId, quote.getOpportunityId());
        requireWritableCustomer(tenantId, actorUserId, roleCode, opportunity);
        int updated = requireQuoteMapper().update(null, new UpdateWrapper<Quote>()
                .set("quote_status", normalized)
                .eq("tenant_id", tenantId)
                .eq("id", quoteId));
        if (updated <= 0) {
            throw new IllegalArgumentException("报价单不存在或不属于当前企业");
        }
        writeAudit(tenantId, actorUserId, "quote.status_changed", "报价 " + quoteId + " 状态更新为 " + normalized);
        Map<String, Object> result = row("id", quoteId, "tenantId", tenantId, "quoteStatus", normalized);
        TenantApprovalService approvalService = optionalApprovalService();
        if ("submitted".equals(normalized) && approvalService != null) {
            Map<String, Object> decision = quoteApprovalDecision(tenantId, quoteId);
            result.put("approvalRequired", decision.get("approvalRequired"));
            result.put("approvalTriggerReason", decision.get("triggerReason"));
            if (Boolean.TRUE.equals(decision.get("approvalRequired"))) {
                Map<String, Object> approval = approvalService.startApproval(tenantId, actorUserId,
                        "quote", quoteId, "报价单审批");
                result.put("approvalInstanceId", approval.get("id"));
                result.put("approvalStatus", approval.get("instanceStatus"));
            } else {
                requireQuoteMapper().update(null, new UpdateWrapper<Quote>()
                        .set("quote_status", "confirmed")
                        .eq("tenant_id", tenantId)
                        .eq("id", quoteId));
                result.put("quoteStatus", "confirmed");
                result.put("approvalStatus", "auto_approved");
            }
        }
        return result;
    }

    private Opportunity loadTenantOpportunity(Long tenantId, Long opportunityId) {
        Opportunity opportunity = requireOpportunityMapper().selectOne(new QueryWrapper<Opportunity>()
                .eq("tenant_id", tenantId)
                .eq("id", opportunityId));
        if (opportunity == null) {
            throw new IllegalArgumentException("商机不存在或不属于当前企业");
        }
        return opportunity;
    }

    /**
     * 校验商机关联客户可读，列表筛选不能信任请求中的商机编号。
     */
    private void requireReadableCustomer(Long tenantId, Long currentUserId, String roleCode,
                                         Opportunity opportunity) {
        if (customerObjectAccessService != null) {
            customerObjectAccessService.requireReadableCustomer(
                    tenantId, currentUserId, roleCode, opportunity.getCustomerId());
        }
    }

    /**
     * 判断商机关联客户是否可读，批量列表遇到越权对象时只过滤该行。
     */
    private boolean canReadCustomer(Long tenantId, Long currentUserId, String roleCode,
                                    Opportunity opportunity) {
        try {
            requireReadableCustomer(tenantId, currentUserId, roleCode, opportunity);
            return true;
        } catch (IllegalArgumentException ex) {
            return false;
        }
    }

    /**
     * 校验商机关联客户可写，报价创建和状态变更必须命中写权限。
     */
    private void requireWritableCustomer(Long tenantId, Long currentUserId, String roleCode,
                                         Opportunity opportunity) {
        if (customerObjectAccessService != null) {
            customerObjectAccessService.requireWritableCustomer(
                    tenantId, currentUserId, roleCode, opportunity.getCustomerId());
        }
    }

    private List<OpportunityLineItem> loadOpportunityLineItems(Long tenantId, Long opportunityId) {
        OpportunityLineItemMapper mapper = opportunityLineItemMapperProvider == null
                ? null : opportunityLineItemMapperProvider.getIfAvailable();
        if (mapper == null) {
            return new ArrayList<>();
        }
        List<OpportunityLineItem> items = mapper.selectList(new QueryWrapper<OpportunityLineItem>()
                .eq("tenant_id", tenantId)
                .eq("opportunity_id", opportunityId));
        return items == null ? new ArrayList<OpportunityLineItem>() : items;
    }

    private Map<String, Object> quoteRow(Quote quote) {
        return row("id", quote.getId(), "tenantId", quote.getTenantId(), "opportunityId", quote.getOpportunityId(),
                "quoteNo", quote.getQuoteNo(), "quoteName", quote.getQuoteName(),
                "quoteStatus", quote.getQuoteStatus(), "totalAmountCent", quote.getTotalAmountCent(),
                "createdByUserId", quote.getCreatedByUserId(), "createdAt", quote.getCreatedAt(),
                "updatedAt", quote.getUpdatedAt());
    }

    private String generateQuoteNo(Long tenantId) {
        return "Q" + tenantId + "-" + LocalDateTime.now().format(DateTimeFormatter.ofPattern("yyyyMMddHHmmss"));
    }

    private String normalizeQuoteStatus(String status) {
        if (!"draft".equals(status) && !"submitted".equals(status) && !"confirmed".equals(status)
                && !"rejected".equals(status) && !"voided".equals(status)) {
            throw new IllegalArgumentException("报价状态无效");
        }
        return status;
    }

    private TenantApprovalService optionalApprovalService() {
        return tenantApprovalServiceProvider == null ? null : tenantApprovalServiceProvider.getIfAvailable();
    }

    private Map<String, Object> quoteApprovalDecision(Long tenantId, Long quoteId) {
        TenantApprovalRuleService service = tenantApprovalRuleServiceProvider == null
                ? null : tenantApprovalRuleServiceProvider.getIfAvailable();
        if (service == null) {
            return row("approvalRequired", true, "triggerReason", "approval_rule_missing");
        }
        return service.quoteApprovalDecision(tenantId, quoteId);
    }

    private String optionalString(Object value, String fallback) {
        return value == null || String.valueOf(value).trim().isEmpty() ? fallback : String.valueOf(value).trim();
    }

    private OpportunityMapper requireOpportunityMapper() {
        OpportunityMapper mapper = opportunityMapperProvider == null ? null : opportunityMapperProvider.getIfAvailable();
        if (mapper == null) {
            throw new IllegalStateException("商机查询组件不可用");
        }
        return mapper;
    }

    private QuoteMapper requireQuoteMapper() {
        QuoteMapper mapper = quoteMapperProvider == null ? null : quoteMapperProvider.getIfAvailable();
        if (mapper == null) {
            throw new IllegalStateException("报价单组件不可用");
        }
        return mapper;
    }

    private QuoteLineItemMapper requireQuoteLineItemMapper() {
        QuoteLineItemMapper mapper = quoteLineItemMapperProvider == null ? null : quoteLineItemMapperProvider.getIfAvailable();
        if (mapper == null) {
            throw new IllegalStateException("报价明细组件不可用");
        }
        return mapper;
    }

    private void writeAudit(Long tenantId, Long actorUserId, String action, String detail) {
        AuditLogMapper mapper = auditLogMapperProvider == null ? null : auditLogMapperProvider.getIfAvailable();
        if (mapper != null) {
            mapper.insert(new AuditLog(null, tenantId, actorUserId, action, detail));
        }
    }

    private Map<String, Object> row(Object... values) {
        Map<String, Object> data = new LinkedHashMap<>();
        for (int i = 0; i < values.length; i += 2) {
            data.put(String.valueOf(values[i]), values[i + 1]);
        }
        return data;
    }
}
