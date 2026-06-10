package com.aicode.saas;

import com.aicode.saas.module.audit.mapper.AuditLogMapper;
import com.aicode.saas.module.audit.model.AuditLog;
import com.aicode.saas.module.crm.mapper.OpportunityLineItemMapper;
import com.aicode.saas.module.crm.mapper.OpportunityMapper;
import com.aicode.saas.module.crm.mapper.QuoteLineItemMapper;
import com.aicode.saas.module.crm.mapper.QuoteMapper;
import com.aicode.saas.module.crm.model.Opportunity;
import com.aicode.saas.module.crm.model.OpportunityLineItem;
import com.aicode.saas.module.crm.model.Quote;
import com.aicode.saas.service.TenantQuoteService;
import com.aicode.saas.service.TenantCustomerObjectAccessService;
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
 * 租户报价单服务测试，验证从商机生成报价和状态流转审计。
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
        TenantQuoteService service = new TenantQuoteService(provider(opportunityMapper),
                missingProvider(), provider(quoteMapper), missingProvider(), missingProvider());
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
        TenantQuoteService service = new TenantQuoteService(provider(opportunityMapper),
                provider(opportunityLineItemMapper), provider(quoteMapper), provider(quoteLineItemMapper),
                provider(auditLogMapper));

        Map<String, Object> result = service.createQuoteFromOpportunity(88L, 10L, "tenant_admin", 901L,
                map("quoteName", "年度报价"));

        assertEquals("draft", result.get("quoteStatus"));
        assertEquals(200000L, result.get("totalAmountCent"));
        verify(quoteMapper).insert(any(Quote.class));
        verify(quoteLineItemMapper).insert(any());
        verify(auditLogMapper).insert(any(AuditLog.class));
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
        TenantQuoteService service = new TenantQuoteService(provider(opportunityMapper),
                missingProvider(), provider(quoteMapper), missingProvider(), missingProvider());

        Map<String, Object> result = service.updateQuoteStatus(88L, 10L, "tenant_admin", 701L, "submitted");

        assertEquals("submitted", result.get("quoteStatus"));
        verify(quoteMapper).update(isNull(), any(UpdateWrapper.class));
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
     * 验证报价列表只返回当前租户当前商机数据。
     */
    @Test
    @SuppressWarnings("unchecked")
    void shouldListQuotesWithinTenantOpportunity() {
        OpportunityMapper opportunityMapper = mock(OpportunityMapper.class);
        QuoteMapper quoteMapper = mock(QuoteMapper.class);
        when(opportunityMapper.selectOne(any(QueryWrapper.class))).thenReturn(
                new Opportunity(901L, 88L, 501L, "年度采购", 10L, 1000, "proposal", null, null));
        when(quoteMapper.selectList(any(QueryWrapper.class))).thenReturn(Arrays.asList(
                new Quote(701L, 88L, 901L, "Q-001", "年度报价", "draft", 1000L, 10L),
                new Quote(702L, 99L, 901L, "Q-002", "外部报价", "draft", 1L, 10L)
        ));
        TenantQuoteService service = new TenantQuoteService(provider(opportunityMapper),
                missingProvider(), provider(quoteMapper), missingProvider(), missingProvider());

        List<Map<String, Object>> rows = service.tenantQuotes(88L, 10L, "tenant_admin", 901L);

        assertEquals(1, rows.size());
        assertEquals("Q-001", rows.get(0).get("quoteNo"));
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

    private Map<String, Object> map(Object... values) {
        Map<String, Object> data = new java.util.LinkedHashMap<>();
        for (int i = 0; i < values.length; i += 2) {
            data.put(String.valueOf(values[i]), values[i + 1]);
        }
        return data;
    }
}
