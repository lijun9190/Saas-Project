package com.aicode.saas.service;

import com.aicode.saas.module.audit.mapper.AuditLogMapper;
import com.aicode.saas.module.audit.model.AuditLog;
import com.aicode.saas.module.crm.mapper.OpportunityLineItemMapper;
import com.aicode.saas.module.crm.mapper.OpportunityMapper;
import com.aicode.saas.module.crm.mapper.QuoteLineItemMapper;
import com.aicode.saas.module.crm.mapper.QuoteMapper;
import com.aicode.saas.module.crm.mapper.QuoteStatusHistoryMapper;
import com.aicode.saas.module.crm.model.Opportunity;
import com.aicode.saas.module.crm.model.OpportunityLineItem;
import com.aicode.saas.module.crm.model.Quote;
import com.aicode.saas.module.crm.model.QuoteLineItem;
import com.aicode.saas.module.crm.model.QuoteStatusHistory;
import com.aicode.saas.common.ConcurrentModificationException;
import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import com.baomidou.mybatisplus.core.conditions.update.UpdateWrapper;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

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
    private final ObjectProvider<QuoteStatusHistoryMapper> quoteStatusHistoryMapperProvider;
    private TenantActivitySyncService tenantActivitySyncService;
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
        this(opportunityMapperProvider, opportunityLineItemMapperProvider, quoteMapperProvider,
                quoteLineItemMapperProvider, auditLogMapperProvider, tenantApprovalServiceProvider,
                tenantApprovalRuleServiceProvider, null);
    }

    /**
     * 注入报价依赖，报价版本化需要额外写入状态历史。
     */
    public TenantQuoteService(ObjectProvider<OpportunityMapper> opportunityMapperProvider,
                              ObjectProvider<OpportunityLineItemMapper> opportunityLineItemMapperProvider,
                              ObjectProvider<QuoteMapper> quoteMapperProvider,
                              ObjectProvider<QuoteLineItemMapper> quoteLineItemMapperProvider,
                              ObjectProvider<AuditLogMapper> auditLogMapperProvider,
                              ObjectProvider<TenantApprovalService> tenantApprovalServiceProvider,
                              ObjectProvider<TenantApprovalRuleService> tenantApprovalRuleServiceProvider,
                              ObjectProvider<QuoteStatusHistoryMapper> quoteStatusHistoryMapperProvider) {
        this.opportunityMapperProvider = opportunityMapperProvider;
        this.opportunityLineItemMapperProvider = opportunityLineItemMapperProvider;
        this.quoteMapperProvider = quoteMapperProvider;
        this.quoteLineItemMapperProvider = quoteLineItemMapperProvider;
        this.auditLogMapperProvider = auditLogMapperProvider;
        this.tenantApprovalServiceProvider = tenantApprovalServiceProvider;
        this.tenantApprovalRuleServiceProvider = tenantApprovalRuleServiceProvider;
        this.quoteStatusHistoryMapperProvider = quoteStatusHistoryMapperProvider;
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
     * 注入统一活动同步服务，报价动作同步失败时不阻断报价主流程。
     */
    @Autowired(required = false)
    public void setTenantActivitySyncService(TenantActivitySyncService tenantActivitySyncService) {
        this.tenantActivitySyncService = tenantActivitySyncService;
    }

    /**
     * 从当前租户商机生成报价单，优先复制商机产品明细，没有明细时使用商机金额生成草稿。
     */
    @Transactional(rollbackFor = Exception.class)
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
                "draft", totalAmount, actorUserId, nextQuoteVersion(tenantId, opportunityId),
                null, optionalString(body.get("validUntil"), null), optionalString(body.get("discountReason"), null));
        insertQuoteVersion(quote);
        for (OpportunityLineItem item : sourceItems) {
            if (item != null && tenantId.equals(item.getTenantId()) && opportunityId.equals(item.getOpportunityId())) {
                requireQuoteLineItemMapper().insert(new QuoteLineItem(null, tenantId, quote.getId(),
                        item.getProductId(), item.getProductName(), item.getQuantity(), item.getUnitPriceCent(),
                        item.getDiscountRate(), item.getAmountCent()));
            }
        }
        recordQuoteStatusHistory(tenantId, quote.getId(), null, "draft", actorUserId, "创建报价草稿");
        writeAudit(tenantId, actorUserId, "quote.created", "商机 " + opportunityId + " 生成报价 " + quote.getQuoteNo());
        syncQuoteActivity(opportunity, quote, "created", actorUserId, "创建报价草稿");
        return quoteRow(quote);
    }

    /**
     * 复制已有报价生成新修订版本，明细从来源报价快照复制，不能重新读取当前产品价格覆盖历史。
     */
    @Transactional(rollbackFor = Exception.class)
    public Map<String, Object> reviseQuote(Long tenantId, Long actorUserId, String roleCode,
                                           Long sourceQuoteId, Map<String, Object> body) {
        Quote sourceQuote = loadTenantQuote(tenantId, sourceQuoteId);
        Opportunity opportunity = loadTenantOpportunity(tenantId, sourceQuote.getOpportunityId());
        requireWritableCustomer(tenantId, actorUserId, roleCode, opportunity);
        List<QuoteLineItem> sourceItems = loadQuoteLineItems(tenantId, sourceQuoteId);
        Quote revised = new Quote(null, tenantId, sourceQuote.getOpportunityId(), generateQuoteNo(tenantId),
                optionalString(body.get("quoteName"), sourceQuote.getQuoteName() + " 修订"),
                "draft", sourceQuote.getTotalAmountCent(), actorUserId,
                nextQuoteVersion(tenantId, sourceQuote.getOpportunityId()), sourceQuoteId,
                optionalString(body.get("validUntil"), sourceQuote.getValidUntil()),
                optionalString(body.get("discountReason"), sourceQuote.getDiscountReason()));
        insertQuoteVersion(revised);
        for (QuoteLineItem item : sourceItems) {
            if (item != null && tenantId.equals(item.getTenantId()) && sourceQuoteId.equals(item.getQuoteId())) {
                requireQuoteLineItemMapper().insert(new QuoteLineItem(null, tenantId, revised.getId(),
                        item.getId(), item.getProductId(), item.getProductName(), item.getQuantity(),
                        item.getUnitPriceCent(), item.getDiscountRate(), item.getAmountCent()));
            }
        }
        recordQuoteStatusHistory(tenantId, revised.getId(), null, "draft", actorUserId,
                "复制修订来源报价 " + sourceQuoteId);
        writeAudit(tenantId, actorUserId, "quote.revised",
                "报价 " + sourceQuoteId + " 复制修订为 " + revised.getQuoteNo());
        syncQuoteActivity(opportunity, revised, "revised", actorUserId,
                "复制修订来源报价 " + sourceQuoteId);
        return quoteRow(revised);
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
                    Map<String, Object> row = quoteRow(quote);
                    row.put("statusHistory", quoteStatusHistories(tenantId, quote.getId()));
                    rows.add(row);
                }
            }
        }
        return rows;
    }

    /**
     * 更新报价状态，提交、确认、作废和复制版本由报价状态表达，不接真实支付。
     */
    @Transactional(rollbackFor = Exception.class)
    public Map<String, Object> updateQuoteStatus(Long tenantId, Long actorUserId, String roleCode,
                                                 Long quoteId, Map<String, Object> body) {
        String status = body == null ? null : String.valueOf(body.get("status"));
        return updateQuoteStatus(tenantId, actorUserId, roleCode, quoteId, status);
    }

    /**
     * 更新报价状态，审批结果只由后端折扣规则计算，忽略请求体中的审批伪造字段。
     */
    @Transactional(rollbackFor = Exception.class)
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
                .setSql("concurrency_version = concurrency_version + 1")
                .eq("tenant_id", tenantId)
                .eq("id", quoteId)
                .eq("quote_status", quote.getQuoteStatus())
                .eq("concurrency_version", quote.getConcurrencyVersion()));
        if (updated <= 0) {
            throw new ConcurrentModificationException("quote", quoteId);
        }
        recordQuoteStatusHistory(tenantId, quoteId, quote.getQuoteStatus(), normalized, actorUserId,
                quoteStatusChangeReason(quote, normalized, null));
        writeAudit(tenantId, actorUserId, "quote.status_changed", "报价 " + quoteId + " 状态更新为 " + normalized);
        Map<String, Object> result = row("id", quoteId, "tenantId", tenantId, "quoteStatus", normalized);
        TenantApprovalService approvalService = optionalApprovalService();
        if ("submitted".equals(normalized) && approvalService != null) {
            Map<String, Object> decision = quoteApprovalDecision(tenantId, quoteId);
            result.put("approvalRequired", decision.get("approvalRequired"));
            result.put("approvalTriggerReason", decision.get("triggerReason"));
            result.put("quoteDiscountThresholdRate", decision.get("quoteDiscountThresholdRate"));
            result.put("actualDiscountRate", decision.get("actualDiscountRate"));
            if (Boolean.TRUE.equals(decision.get("approvalRequired"))) {
                recordQuoteStatusHistory(tenantId, quoteId, normalized, normalized, actorUserId,
                        quoteStatusChangeReason(quote, normalized, decision));
                Map<String, Object> approval = approvalService.startApproval(tenantId, actorUserId,
                        "quote", quoteId, "报价单审批");
                result.put("approvalInstanceId", approval.get("id"));
                result.put("approvalStatus", approval.get("instanceStatus"));
                syncQuoteActivity(opportunity, quote, "submitted", actorUserId,
                        quoteStatusChangeReason(quote, normalized, decision));
            } else {
                requireQuoteMapper().update(null, new UpdateWrapper<Quote>()
                        .set("quote_status", "confirmed")
                        .setSql("concurrency_version = concurrency_version + 1")
                        .eq("tenant_id", tenantId)
                        .eq("id", quoteId)
                        .eq("quote_status", normalized));
                result.put("quoteStatus", "confirmed");
                result.put("approvalStatus", "auto_approved");
                recordQuoteStatusHistory(tenantId, quoteId, normalized, "confirmed", actorUserId,
                        quoteStatusChangeReason(quote, "confirmed", decision));
                syncQuoteActivity(opportunity, quote, "confirmed", actorUserId,
                        quoteStatusChangeReason(quote, "confirmed", decision));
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
     * 按租户读取报价单，并对 Mapper 返回值再做租户校验。
     */
    private Quote loadTenantQuote(Long tenantId, Long quoteId) {
        Quote quote = requireQuoteMapper().selectOne(new QueryWrapper<Quote>()
                .eq("tenant_id", tenantId)
                .eq("id", quoteId));
        if (quote == null || !tenantId.equals(quote.getTenantId())) {
            throw new IllegalArgumentException("报价单不存在或不属于当前企业");
        }
        return quote;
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

    /**
     * 读取来源报价明细，复制修订只信任当前租户和来源报价编号。
     */
    private List<QuoteLineItem> loadQuoteLineItems(Long tenantId, Long quoteId) {
        QuoteLineItemMapper mapper = quoteLineItemMapperProvider == null
                ? null : quoteLineItemMapperProvider.getIfAvailable();
        if (mapper == null) {
            return new ArrayList<>();
        }
        List<QuoteLineItem> items = mapper.selectList(new QueryWrapper<QuoteLineItem>()
                .eq("tenant_id", tenantId)
                .eq("quote_id", quoteId));
        return items == null ? new ArrayList<QuoteLineItem>() : items;
    }

    private Map<String, Object> quoteRow(Quote quote) {
        return row("id", quote.getId(), "tenantId", quote.getTenantId(), "opportunityId", quote.getOpportunityId(),
                "quoteNo", quote.getQuoteNo(), "quoteName", quote.getQuoteName(),
                "quoteStatus", quote.getQuoteStatus(), "totalAmountCent", quote.getTotalAmountCent(),
                "versionNo", quote.getVersionNo(), "sourceQuoteId", quote.getSourceQuoteId(),
                "validUntil", quote.getValidUntil(), "discountReason", quote.getDiscountReason(),
                "concurrencyVersion", quote.getConcurrencyVersion(),
                "statusHistory", new ArrayList<>(),
                "createdByUserId", quote.getCreatedByUserId(), "createdAt", quote.getCreatedAt(),
                "updatedAt", quote.getUpdatedAt());
    }

    /**
     * 读取报价状态历史，列表展示只能带回当前租户当前报价的可追溯流转记录。
     */
    private List<Map<String, Object>> quoteStatusHistories(Long tenantId, Long quoteId) {
        QuoteStatusHistoryMapper mapper = quoteStatusHistoryMapperProvider == null
                ? null : quoteStatusHistoryMapperProvider.getIfAvailable();
        List<Map<String, Object>> rows = new ArrayList<>();
        if (mapper == null) {
            return rows;
        }
        List<QuoteStatusHistory> histories = mapper.selectList(new QueryWrapper<QuoteStatusHistory>()
                .eq("tenant_id", tenantId)
                .eq("quote_id", quoteId)
                .orderByAsc("created_at"));
        if (histories == null) {
            return rows;
        }
        for (QuoteStatusHistory history : histories) {
            if (history != null && tenantId.equals(history.getTenantId()) && quoteId.equals(history.getQuoteId())) {
                rows.add(row("id", history.getId(), "fromStatus", history.getFromStatus(),
                        "toStatus", history.getToStatus(), "changedByUserId", history.getChangedByUserId(),
                        "changeReason", history.getChangeReason(), "createdAt", history.getCreatedAt()));
            }
        }
        return rows;
    }

    private String generateQuoteNo(Long tenantId) {
        return "Q" + tenantId + "-" + LocalDateTime.now().format(DateTimeFormatter.ofPattern("yyyyMMddHHmmss"));
    }

    /**
     * 按商机已有报价计算下一版本号，Mapper 返回异常跨租户数据时不参与计算。
     */
    private int nextQuoteVersion(Long tenantId, Long opportunityId) {
        List<Quote> quotes = requireQuoteMapper().selectList(new QueryWrapper<Quote>()
                .eq("tenant_id", tenantId)
                .eq("opportunity_id", opportunityId));
        int maxVersion = 0;
        if (quotes != null) {
            for (Quote quote : quotes) {
                if (quote != null && tenantId.equals(quote.getTenantId())
                        && opportunityId.equals(quote.getOpportunityId())) {
                    maxVersion = Math.max(maxVersion, quote.getVersionNo() == null ? 1 : quote.getVersionNo());
                }
            }
        }
        return maxVersion + 1;
    }

    /**
     * 插入报价版本，唯一键竞争统一转换为可刷新重试的并发冲突。
     */
    private void insertQuoteVersion(Quote quote) {
        try {
            requireQuoteMapper().insert(quote);
        } catch (DuplicateKeyException ex) {
            throw new ConcurrentModificationException("quote_version", quote.getOpportunityId());
        }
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

    /**
     * 写入报价状态历史，测试或轻量环境未注入时不阻断主流程。
     */
    private void recordQuoteStatusHistory(Long tenantId, Long quoteId, String fromStatus, String toStatus,
                                          Long actorUserId, String reason) {
        QuoteStatusHistoryMapper mapper = quoteStatusHistoryMapperProvider == null
                ? null : quoteStatusHistoryMapperProvider.getIfAvailable();
        if (mapper != null) {
            mapper.insert(new QuoteStatusHistory(null, tenantId, quoteId, fromStatus, toStatus,
                    actorUserId, reason));
        }
    }

    private Map<String, Object> quoteApprovalDecision(Long tenantId, Long quoteId) {
        TenantApprovalRuleService service = tenantApprovalRuleServiceProvider == null
                ? null : tenantApprovalRuleServiceProvider.getIfAvailable();
        if (service == null) {
            return row("approvalRequired", true, "triggerReason", "approval_rule_missing");
        }
        return service.quoteApprovalDecision(tenantId, quoteId);
    }

    /**
     * 生成报价状态历史原因，折扣审批和自动通过必须带上后端规则结果与折扣说明便于追溯。
     */
    private String quoteStatusChangeReason(Quote quote, String toStatus, Map<String, Object> decision) {
        if (decision == null) {
            return "报价状态更新";
        }
        String triggerReason = String.valueOf(decision.get("triggerReason"));
        String discountReason = quote == null || quote.getDiscountReason() == null
                ? "未填写折扣原因" : quote.getDiscountReason();
        Object threshold = decision.get("quoteDiscountThresholdRate");
        Object actual = decision.get("actualDiscountRate");
        if ("confirmed".equals(toStatus) && "auto_approved".equals(triggerReason)) {
            return "报价折扣自动通过：" + triggerReason + "，阈值=" + threshold
                    + "，实际折扣=" + actual + "，折扣原因=" + discountReason;
        }
        return "报价提交触发折扣审批：" + triggerReason + "，阈值=" + threshold
                + "，实际折扣=" + actual + "，折扣原因=" + discountReason;
    }

    /**
     * 同步报价活动到客户和商机时间线，失败时写入审计但不回滚报价主流程。
     */
    private void syncQuoteActivity(Opportunity opportunity, Quote quote, String actionType,
                                   Long actorUserId, String detail) {
        if (tenantActivitySyncService == null) {
            return;
        }
        try {
            tenantActivitySyncService.syncQuoteActivity(opportunity, quote, actionType, actorUserId, detail);
        } catch (RuntimeException ex) {
            writeAudit(quote.getTenantId(), actorUserId, "quote.activity_sync_failed",
                    "报价 " + quote.getId() + " 同步活动失败");
        }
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
