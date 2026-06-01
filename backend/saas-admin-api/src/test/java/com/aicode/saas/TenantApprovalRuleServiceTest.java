package com.aicode.saas;

import com.aicode.saas.module.crm.mapper.ApprovalRuleMapper;
import com.aicode.saas.module.crm.mapper.QuoteLineItemMapper;
import com.aicode.saas.module.crm.mapper.QuoteMapper;
import com.aicode.saas.module.crm.model.ApprovalRule;
import com.aicode.saas.module.crm.model.Quote;
import com.aicode.saas.module.crm.model.QuoteLineItem;
import com.aicode.saas.service.TenantApprovalRuleService;
import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.ObjectProvider;

import java.util.Arrays;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

/**
 * 租户审批规则服务测试，验证报价折扣和合同金额阈值判断。
 */
class TenantApprovalRuleServiceTest {

    /**
     * 验证报价明细折扣低于阈值时需要审批，并返回配置的审批角色。
     */
    @Test
    @SuppressWarnings("unchecked")
    void shouldRequireApprovalWhenQuoteDiscountBelowThreshold() {
        ApprovalRuleMapper ruleMapper = mock(ApprovalRuleMapper.class);
        QuoteMapper quoteMapper = mock(QuoteMapper.class);
        QuoteLineItemMapper lineItemMapper = mock(QuoteLineItemMapper.class);
        when(ruleMapper.selectOne(any(QueryWrapper.class))).thenReturn(
                new ApprovalRule(1L, 88L, 90, 1000000L, "finance_manager", 10L));
        when(quoteMapper.selectOne(any(QueryWrapper.class))).thenReturn(
                new Quote(701L, 88L, 901L, "Q-1", "折扣报价", "submitted", 800000L, 10L));
        when(lineItemMapper.selectList(any(QueryWrapper.class))).thenReturn(Arrays.asList(
                new QuoteLineItem(1L, 88L, 701L, 101L, "实施包", 1, 1000000L, 80, 800000L)
        ));
        TenantApprovalRuleService service = new TenantApprovalRuleService(provider(ruleMapper),
                provider(quoteMapper), provider(lineItemMapper));

        Map<String, Object> result = service.quoteApprovalDecision(88L, 701L);

        assertTrue(Boolean.TRUE.equals(result.get("approvalRequired")));
        assertEquals("quote_discount_threshold", result.get("triggerReason"));
        assertEquals("finance_manager", result.get("approverRoleCode"));
    }

    /**
     * 验证报价未触发阈值时可直接通过，不进入审批队列。
     */
    @Test
    @SuppressWarnings("unchecked")
    void shouldAutoApproveQuoteWhenThresholdNotReached() {
        ApprovalRuleMapper ruleMapper = mock(ApprovalRuleMapper.class);
        QuoteMapper quoteMapper = mock(QuoteMapper.class);
        QuoteLineItemMapper lineItemMapper = mock(QuoteLineItemMapper.class);
        when(ruleMapper.selectOne(any(QueryWrapper.class))).thenReturn(
                new ApprovalRule(1L, 88L, 80, 1000000L, "sales_manager", 10L));
        when(quoteMapper.selectOne(any(QueryWrapper.class))).thenReturn(
                new Quote(701L, 88L, 901L, "Q-1", "标准报价", "submitted", 800000L, 10L));
        when(lineItemMapper.selectList(any(QueryWrapper.class))).thenReturn(Arrays.asList(
                new QuoteLineItem(1L, 88L, 701L, 101L, "实施包", 1, 1000000L, 90, 900000L)
        ));
        TenantApprovalRuleService service = new TenantApprovalRuleService(provider(ruleMapper),
                provider(quoteMapper), provider(lineItemMapper));

        Map<String, Object> result = service.quoteApprovalDecision(88L, 701L);

        assertFalse(Boolean.TRUE.equals(result.get("approvalRequired")));
        assertEquals("auto_approved", result.get("triggerReason"));
    }

    /**
     * 验证合同金额达到阈值时需要审批。
     */
    @Test
    @SuppressWarnings("unchecked")
    void shouldRequireApprovalWhenContractAmountReachThreshold() {
        ApprovalRuleMapper ruleMapper = mock(ApprovalRuleMapper.class);
        when(ruleMapper.selectOne(any(QueryWrapper.class))).thenReturn(
                new ApprovalRule(1L, 88L, 80, 1000000L, "tenant_admin", 10L));
        TenantApprovalRuleService service = new TenantApprovalRuleService(provider(ruleMapper),
                missingProvider(), missingProvider());

        Map<String, Object> result = service.contractApprovalDecision(88L, 1500000L);

        assertTrue(Boolean.TRUE.equals(result.get("approvalRequired")));
        assertEquals("contract_amount_threshold", result.get("triggerReason"));
        assertEquals("tenant_admin", result.get("approverRoleCode"));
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
}
