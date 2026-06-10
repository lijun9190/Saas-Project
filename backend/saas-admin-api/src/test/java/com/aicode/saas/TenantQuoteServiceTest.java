package com.aicode.saas;

import com.aicode.saas.module.audit.mapper.AuditLogMapper;
import com.aicode.saas.module.audit.model.AuditLog;
import com.aicode.saas.module.crm.mapper.OpportunityLineItemMapper;
import com.aicode.saas.module.crm.mapper.OpportunityMapper;
import com.aicode.saas.module.crm.mapper.QuoteStatusHistoryMapper;
import com.aicode.saas.module.crm.mapper.QuoteLineItemMapper;
import com.aicode.saas.module.crm.mapper.QuoteMapper;
import com.aicode.saas.module.crm.model.Opportunity;
import com.aicode.saas.module.crm.model.OpportunityLineItem;
import com.aicode.saas.module.crm.model.Quote;
import com.aicode.saas.module.crm.model.QuoteLineItem;
import com.aicode.saas.module.crm.model.QuoteStatusHistory;
import com.aicode.saas.service.TenantQuoteService;
import com.aicode.saas.service.TenantCustomerObjectAccessService;
import com.aicode.saas.service.TenantApprovalRuleService;
import com.aicode.saas.service.TenantApprovalService;
import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import com.baomidou.mybatisplus.core.conditions.update.UpdateWrapper;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.beans.factory.ObjectProvider;

import java.time.LocalDate;
import java.util.Arrays;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.never;

/**
 * 租户报价单服务测试，验证从商机生成报价、版本修订和状态流转审计。
 */
class TenantQuoteServiceTest {

    /**
     * 报价关联客户不可写时不得执行状态更新。
     */
    @Test
    void shouldRejectQuoteStatusOutsideCustomerWriteScope() {
        OpportunityMapper opportunityMapper = mock(OpportunityMapper.class);
        QuoteMapper quoteMapper = mock(QuoteMapper.class);
        TenantCustomerObjectAccessService accessService = mock(TenantCustomerObjectAccessService.class);
        when(quoteMapper.selectOne(any(QueryWrapper.class))).thenReturn(
                new Quote(701L, 88L, 901L, "Q-001", "年度报价", "draft", 1000L, 10L));
        when(opportunityMapper.selectOne(any(QueryWrapper.class))).thenReturn(
                new Opportunity(901L, 88L, 501L, "年度采购", 20L, 1000, "proposal", null, null));
        doThrow(new IllegalArgumentException("客户不存在或无权操作"))
                .when(accessService).requireWritableCustomer(88L, 30L, "member", 501L);
        TenantQuoteService service = service(opportunityMapper, null, quoteMapper, null,
                null, null);
        service.setCustomerObjectAccessService(accessService);

        assertThrows(IllegalArgumentException.class,
                () -> service.updateQuoteStatus(88L, 30L, "member", 701L, "submitted"));

        verify(quoteMapper, never()).update(isNull(), any(UpdateWrapper.class));
    }

    /**
     * 验证从商机生成报价单时复制商机产品明细并计算报价金额。
     */
    @Test
    @SuppressWarnings("unchecked")
    void shouldCreateQuoteFromOpportunityLineItems() {
        OpportunityMapper opportunityMapper = mock(OpportunityMapper.class);
        OpportunityLineItemMapper opportunityLineItemMapper = mock(OpportunityLineItemMapper.class);
        QuoteMapper quoteMapper = mock(QuoteMapper.class);
        QuoteLineItemMapper quoteLineItemMapper = mock(QuoteLineItemMapper.class);
        AuditLogMapper auditLogMapper = mock(AuditLogMapper.class);
        when(opportunityMapper.selectOne(any(QueryWrapper.class))).thenReturn(
                new Opportunity(901L, 88L, 501L, "年度采购", 10L, 0, "proposal", LocalDate.of(2026, 7, 1), null));
        when(opportunityLineItemMapper.selectList(any(QueryWrapper.class))).thenReturn(Arrays.asList(
                new OpportunityLineItem(1L, 88L, 901L, 101L, "CRM实施", 2, 100000L, 100, 200000L)
        ));
        QuoteStatusHistoryMapper statusHistoryMapper = mock(QuoteStatusHistoryMapper.class);
        TenantQuoteService service = service(opportunityMapper, opportunityLineItemMapper, quoteMapper,
                quoteLineItemMapper, auditLogMapper, statusHistoryMapper);

        Map<String, Object> result = service.createQuoteFromOpportunity(88L, 10L, "tenant_admin", 901L,
                map("quoteName", "年度报价", "validUntil", "2026-08-01", "discountReason", "年度预付优惠"));

        assertEquals("draft", result.get("quoteStatus"));
        assertEquals(200000L, result.get("totalAmountCent"));
        assertEquals(1, result.get("versionNo"));
        assertEquals("2026-08-01", result.get("validUntil"));
        assertEquals("年度预付优惠", result.get("discountReason"));
        verify(quoteMapper).insert(any(Quote.class));
        verify(quoteLineItemMapper).insert(any());
        verify(statusHistoryMapper).insert(any(QuoteStatusHistory.class));
        verify(auditLogMapper).insert(any(AuditLog.class));
    }

    /**
     * 验证复制修订报价会基于原报价复制明细快照，并按同一商机递增版本号。
     */
    @Test
    @SuppressWarnings("unchecked")
    void shouldReviseQuoteByCopyingSnapshotLineItemsAndIncrementVersion() {
        OpportunityMapper opportunityMapper = mock(OpportunityMapper.class);
        QuoteMapper quoteMapper = mock(QuoteMapper.class);
        QuoteLineItemMapper quoteLineItemMapper = mock(QuoteLineItemMapper.class);
        QuoteStatusHistoryMapper statusHistoryMapper = mock(QuoteStatusHistoryMapper.class);
        when(quoteMapper.selectOne(any(QueryWrapper.class))).thenReturn(
                new Quote(701L, 88L, 901L, "Q-001", "年度报价", "confirmed", 100000L, 10L,
                        1, null, "2026-08-01", "首次报价"));
        when(opportunityMapper.selectOne(any(QueryWrapper.class))).thenReturn(
                new Opportunity(901L, 88L, 501L, "年度采购", 10L, 1000, "proposal", null, null));
        when(quoteMapper.selectList(any(QueryWrapper.class))).thenReturn(Arrays.asList(
                new Quote(701L, 88L, 901L, "Q-001", "年度报价", "confirmed", 100000L, 10L,
                        1, null, "2026-08-01", "首次报价"),
                new Quote(702L, 88L, 901L, "Q-002", "年度报价 V2", "voided", 90000L, 10L,
                        2, 701L, "2026-08-15", "历史修订")
        ));
        when(quoteLineItemMapper.selectList(any(QueryWrapper.class))).thenReturn(Arrays.asList(
                new QuoteLineItem(801L, 88L, 701L, 101L, "CRM实施", 1, 100000L, 100, 100000L)
        ));
        TenantQuoteService service = service(opportunityMapper, null, quoteMapper, quoteLineItemMapper,
                mock(AuditLogMapper.class), statusHistoryMapper);

        Map<String, Object> result = service.reviseQuote(88L, 10L, "tenant_admin", 701L,
                map("quoteName", "年度报价 V3", "validUntil", "2026-09-01", "discountReason", "追加模块折扣"));

        assertEquals(3, result.get("versionNo"));
        assertEquals(701L, result.get("sourceQuoteId"));
        assertEquals("年度报价 V3", result.get("quoteName"));
        assertEquals("2026-09-01", result.get("validUntil"));
        assertEquals("追加模块折扣", result.get("discountReason"));
        verify(quoteMapper).insert(any(Quote.class));
        ArgumentCaptor<QuoteLineItem> lineCaptor = ArgumentCaptor.forClass(QuoteLineItem.class);
        verify(quoteLineItemMapper).insert(lineCaptor.capture());
        assertEquals("CRM实施", lineCaptor.getValue().getProductName());
        assertEquals(100000L, lineCaptor.getValue().getAmountCent());
        verify(statusHistoryMapper).insert(any(QuoteStatusHistory.class));
    }

    /**
     * 验证报价状态只能按白名单流转。
     */
    @Test
    @SuppressWarnings("unchecked")
    void shouldUpdateQuoteStatusWithinTenant() {
        OpportunityMapper opportunityMapper = mock(OpportunityMapper.class);
        QuoteMapper quoteMapper = mock(QuoteMapper.class);
        when(quoteMapper.selectOne(any(QueryWrapper.class))).thenReturn(
                new Quote(701L, 88L, 901L, "Q-001", "年度报价", "draft", 1000L, 10L));
        when(opportunityMapper.selectOne(any(QueryWrapper.class))).thenReturn(
                new Opportunity(901L, 88L, 501L, "年度采购", 10L, 1000, "proposal", null, null));
        when(quoteMapper.update(isNull(), any(UpdateWrapper.class))).thenReturn(1);
        QuoteStatusHistoryMapper statusHistoryMapper = mock(QuoteStatusHistoryMapper.class);
        TenantQuoteService service = service(opportunityMapper, null, quoteMapper, null,
                null, statusHistoryMapper);

        Map<String, Object> result = service.updateQuoteStatus(88L, 10L, "tenant_admin", 701L, "submitted");

        assertEquals("submitted", result.get("quoteStatus"));
        verify(quoteMapper).update(isNull(), any(UpdateWrapper.class));
        verify(statusHistoryMapper).insert(any(QuoteStatusHistory.class));
    }

    /**
     * 验证提交报价时创建审批实例，并保持报价处于 submitted 待审批状态。
     */
    @Test
    @SuppressWarnings("unchecked")
    void shouldSubmitQuoteIntoApprovalFlow() {
        OpportunityMapper opportunityMapper = mock(OpportunityMapper.class);
        QuoteMapper quoteMapper = mock(QuoteMapper.class);
        TenantApprovalService approvalService = mock(TenantApprovalService.class);
        when(quoteMapper.selectOne(any(QueryWrapper.class))).thenReturn(
                new Quote(701L, 88L, 901L, "Q-001", "年度报价", "draft", 1000L, 10L));
        when(opportunityMapper.selectOne(any(QueryWrapper.class))).thenReturn(
                new Opportunity(901L, 88L, 501L, "年度采购", 10L, 1000, "proposal", null, null));
        when(quoteMapper.update(isNull(), any(UpdateWrapper.class))).thenReturn(1);
        when(approvalService.startApproval(88L, 10L, "quote", 701L, "报价单审批"))
                .thenReturn(map("id", 501L, "instanceStatus", "pending"));
        TenantQuoteService service = new TenantQuoteService(provider(opportunityMapper), missingProvider(),
                provider(quoteMapper), missingProvider(), missingProvider(), provider(approvalService));

        Map<String, Object> result = service.updateQuoteStatus(88L, 10L, "tenant_admin", 701L, "submitted");

        assertEquals("submitted", result.get("quoteStatus"));
        assertEquals(501L, result.get("approvalInstanceId"));
        verify(approvalService).startApproval(88L, 10L, "quote", 701L, "报价单审批");
    }

    /**
     * 高折扣报价必须按后端规则进入审批，不能被请求体中的审批结果字段绕过。
     */
    @Test
    @SuppressWarnings("unchecked")
    void shouldForceApprovalForHighDiscountAndRecordTriggerReason() {
        OpportunityMapper opportunityMapper = mock(OpportunityMapper.class);
        QuoteMapper quoteMapper = mock(QuoteMapper.class);
        TenantApprovalService approvalService = mock(TenantApprovalService.class);
        TenantApprovalRuleService approvalRuleService = mock(TenantApprovalRuleService.class);
        QuoteStatusHistoryMapper statusHistoryMapper = mock(QuoteStatusHistoryMapper.class);
        when(quoteMapper.selectOne(any(QueryWrapper.class))).thenReturn(
                new Quote(701L, 88L, 901L, "Q-001", "年度报价", "draft", 1000L, 10L,
                        1, null, "2026-08-01", "渠道让利"));
        when(opportunityMapper.selectOne(any(QueryWrapper.class))).thenReturn(
                new Opportunity(901L, 88L, 501L, "年度采购", 10L, 1000, "proposal", null, null));
        when(quoteMapper.update(isNull(), any(UpdateWrapper.class))).thenReturn(1);
        when(approvalRuleService.quoteApprovalDecision(88L, 701L)).thenReturn(map(
                "approvalRequired", true,
                "triggerReason", "quote_discount_threshold",
                "quoteDiscountThresholdRate", 80,
                "actualDiscountRate", 70));
        when(approvalService.startApproval(88L, 10L, "quote", 701L, "报价单审批"))
                .thenReturn(map("id", 501L, "instanceStatus", "pending"));
        TenantQuoteService service = service(opportunityMapper, null, quoteMapper, null,
                null, approvalService, approvalRuleService, statusHistoryMapper);

        Map<String, Object> result = service.updateQuoteStatus(88L, 10L, "tenant_admin", 701L,
                map("status", "submitted", "approvalRequired", false, "approvalStatus", "auto_approved"));

        assertEquals("submitted", result.get("quoteStatus"));
        assertEquals(true, result.get("approvalRequired"));
        assertEquals("quote_discount_threshold", result.get("approvalTriggerReason"));
        assertEquals("pending", result.get("approvalStatus"));
        verify(approvalService).startApproval(88L, 10L, "quote", 701L, "报价单审批");
        ArgumentCaptor<QuoteStatusHistory> historyCaptor = ArgumentCaptor.forClass(QuoteStatusHistory.class);
        verify(statusHistoryMapper, org.mockito.Mockito.times(2)).insert(historyCaptor.capture());
        QuoteStatusHistory approvalTriggered = historyCaptor.getAllValues().get(1);
        assertEquals("submitted", approvalTriggered.getToStatus());
        org.junit.jupiter.api.Assertions.assertTrue(
                approvalTriggered.getChangeReason().contains("quote_discount_threshold"));
        org.junit.jupiter.api.Assertions.assertTrue(approvalTriggered.getChangeReason().contains("渠道让利"));
    }

    /**
     * 低折扣报价可由后端自动通过，并将自动通过原因写入报价状态历史。
     */
    @Test
    @SuppressWarnings("unchecked")
    void shouldAutoApproveLowDiscountAndRecordHistoryReason() {
        OpportunityMapper opportunityMapper = mock(OpportunityMapper.class);
        QuoteMapper quoteMapper = mock(QuoteMapper.class);
        TenantApprovalService approvalService = mock(TenantApprovalService.class);
        TenantApprovalRuleService approvalRuleService = mock(TenantApprovalRuleService.class);
        QuoteStatusHistoryMapper statusHistoryMapper = mock(QuoteStatusHistoryMapper.class);
        when(quoteMapper.selectOne(any(QueryWrapper.class))).thenReturn(
                new Quote(701L, 88L, 901L, "Q-001", "年度报价", "draft", 1000L, 10L,
                        1, null, "2026-08-01", "标准折扣"));
        when(opportunityMapper.selectOne(any(QueryWrapper.class))).thenReturn(
                new Opportunity(901L, 88L, 501L, "年度采购", 10L, 1000, "proposal", null, null));
        when(quoteMapper.update(isNull(), any(UpdateWrapper.class))).thenReturn(1);
        when(approvalRuleService.quoteApprovalDecision(88L, 701L)).thenReturn(map(
                "approvalRequired", false,
                "triggerReason", "auto_approved",
                "quoteDiscountThresholdRate", 80,
                "actualDiscountRate", 95));
        TenantQuoteService service = service(opportunityMapper, null, quoteMapper, null,
                null, approvalService, approvalRuleService, statusHistoryMapper);

        Map<String, Object> result = service.updateQuoteStatus(88L, 10L, "tenant_admin", 701L,
                map("status", "submitted", "approvalRequired", true, "approvalStatus", "pending"));

        assertEquals("confirmed", result.get("quoteStatus"));
        assertEquals(false, result.get("approvalRequired"));
        assertEquals("auto_approved", result.get("approvalStatus"));
        verify(approvalService, never()).startApproval(any(), any(), any(), any(), any());
        ArgumentCaptor<QuoteStatusHistory> historyCaptor = ArgumentCaptor.forClass(QuoteStatusHistory.class);
        verify(statusHistoryMapper, org.mockito.Mockito.times(2)).insert(historyCaptor.capture());
        QuoteStatusHistory autoApproved = historyCaptor.getAllValues().get(1);
        assertEquals("submitted", autoApproved.getFromStatus());
        assertEquals("confirmed", autoApproved.getToStatus());
        org.junit.jupiter.api.Assertions.assertTrue(autoApproved.getChangeReason().contains("auto_approved"));
        org.junit.jupiter.api.Assertions.assertTrue(autoApproved.getChangeReason().contains("标准折扣"));
    }

    /**
     * 验证报价列表只返回当前租户当前商机数据。
     */
    @Test
    @SuppressWarnings("unchecked")
    void shouldListQuotesWithinTenantOpportunity() {
        OpportunityMapper opportunityMapper = mock(OpportunityMapper.class);
        QuoteMapper quoteMapper = mock(QuoteMapper.class);
        QuoteStatusHistoryMapper statusHistoryMapper = mock(QuoteStatusHistoryMapper.class);
        when(opportunityMapper.selectOne(any(QueryWrapper.class))).thenReturn(
                new Opportunity(901L, 88L, 501L, "年度采购", 10L, 1000, "proposal", null, null));
        when(quoteMapper.selectList(any(QueryWrapper.class))).thenReturn(Arrays.asList(
                new Quote(701L, 88L, 901L, "Q-001", "年度报价", "draft", 1000L, 10L),
                new Quote(702L, 99L, 901L, "Q-002", "外部报价", "draft", 1L, 10L)
        ));
        when(statusHistoryMapper.selectList(any(QueryWrapper.class))).thenReturn(Arrays.asList(
                new QuoteStatusHistory(1L, 88L, 701L, "draft", "submitted", 10L,
                        "报价提交触发折扣审批：quote_discount_threshold")
        ));
        TenantQuoteService service = service(opportunityMapper, null, quoteMapper, null,
                null, statusHistoryMapper);

        List<Map<String, Object>> rows = service.tenantQuotes(88L, 10L, "tenant_admin", 901L);

        assertEquals(1, rows.size());
        assertEquals("Q-001", rows.get(0).get("quoteNo"));
        assertEquals(1, rows.get(0).get("versionNo"));
        assertEquals(1, ((List<?>) rows.get(0).get("statusHistory")).size());
    }

    /**
     * 验证非法报价状态被拒绝。
     */
    @Test
    void shouldRejectInvalidQuoteStatus() {
        TenantQuoteService service = new TenantQuoteService(missingProvider(),
                missingProvider(), missingProvider(), missingProvider(), missingProvider());

        IllegalArgumentException ex = assertThrows(IllegalArgumentException.class,
                () -> service.updateQuoteStatus(88L, 10L, "tenant_admin", 701L, "paid"));

        assertEquals("报价状态无效", ex.getMessage());
    }

    @SuppressWarnings("unchecked")
    private <T> ObjectProvider<T> provider(T value) {
        ObjectProvider<T> provider = mock(ObjectProvider.class);
        when(provider.getIfAvailable()).thenReturn(value);
        return provider;
    }

    @SuppressWarnings("unchecked")
    private <T> ObjectProvider<T> missingProvider() {
        ObjectProvider<T> provider = mock(ObjectProvider.class);
        when(provider.getIfAvailable()).thenReturn(null);
        return provider;
    }

    private TenantQuoteService service(OpportunityMapper opportunityMapper,
                                       OpportunityLineItemMapper opportunityLineItemMapper,
                                       QuoteMapper quoteMapper,
                                       QuoteLineItemMapper quoteLineItemMapper,
                                       AuditLogMapper auditLogMapper,
                                       QuoteStatusHistoryMapper statusHistoryMapper) {
        return service(opportunityMapper, opportunityLineItemMapper, quoteMapper, quoteLineItemMapper,
                auditLogMapper, null, null, statusHistoryMapper);
    }

    private TenantQuoteService service(OpportunityMapper opportunityMapper,
                                       OpportunityLineItemMapper opportunityLineItemMapper,
                                       QuoteMapper quoteMapper,
                                       QuoteLineItemMapper quoteLineItemMapper,
                                       AuditLogMapper auditLogMapper,
                                       TenantApprovalService approvalService,
                                       TenantApprovalRuleService approvalRuleService,
                                       QuoteStatusHistoryMapper statusHistoryMapper) {
        return new TenantQuoteService(provider(opportunityMapper),
                opportunityLineItemMapper == null ? missingProvider() : provider(opportunityLineItemMapper),
                provider(quoteMapper),
                quoteLineItemMapper == null ? missingProvider() : provider(quoteLineItemMapper),
                auditLogMapper == null ? missingProvider() : provider(auditLogMapper),
                approvalService == null ? missingProvider() : provider(approvalService),
                approvalRuleService == null ? missingProvider() : provider(approvalRuleService),
                statusHistoryMapper == null ? missingProvider() : provider(statusHistoryMapper));
    }

    private Map<String, Object> map(Object... values) {
        Map<String, Object> data = new java.util.LinkedHashMap<>();
        for (int i = 0; i < values.length; i += 2) {
            data.put(String.valueOf(values[i]), values[i + 1]);
        }
        return data;
    }
}
