package com.aicode.saas;

import com.aicode.saas.module.audit.mapper.AuditLogMapper;
import com.aicode.saas.module.audit.model.AuditLog;
import com.aicode.saas.module.crm.mapper.OpportunityLineItemMapper;
import com.aicode.saas.module.crm.mapper.OpportunityMapper;
import com.aicode.saas.module.crm.mapper.ProductMapper;
import com.aicode.saas.module.crm.model.Opportunity;
import com.aicode.saas.module.crm.model.OpportunityLineItem;
import com.aicode.saas.module.crm.model.Product;
import com.aicode.saas.service.TenantOpportunityLineItemService;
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

/**
 * 商机产品明细服务测试，验证明细汇总金额和租户边界。
 */
class TenantOpportunityLineItemServiceTest {

    /**
     * 验证保存商机产品明细时会计算行金额，并同步商机金额为明细合计。
     */
    @Test
    @SuppressWarnings("unchecked")
    void shouldSaveOpportunityLineItemsAndSyncAmount() {
        OpportunityMapper opportunityMapper = mock(OpportunityMapper.class);
        ProductMapper productMapper = mock(ProductMapper.class);
        OpportunityLineItemMapper lineItemMapper = mock(OpportunityLineItemMapper.class);
        AuditLogMapper auditLogMapper = mock(AuditLogMapper.class);
        Opportunity opportunity = new Opportunity(901L, 88L, 501L, "年度采购", 10L,
                0, "proposal", LocalDate.of(2026, 7, 1), null);
        when(opportunityMapper.selectOne(any(QueryWrapper.class))).thenReturn(opportunity);
        when(productMapper.selectOne(any(QueryWrapper.class))).thenReturn(
                new Product(101L, 88L, "CRM实施", "CRM-SVC", "service", 200000L, "次", "active", null)
        );
        TenantOpportunityLineItemService service = new TenantOpportunityLineItemService(provider(opportunityMapper),
                provider(productMapper), provider(lineItemMapper), provider(auditLogMapper));

        Map<String, Object> result = service.saveOpportunityLineItems(88L, 10L, "tenant_admin", 901L,
                Arrays.asList(map("productId", 101L, "quantity", 2, "unitPriceCent", 200000L, "discountRate", 80)));

        assertEquals(320000L, result.get("totalAmountCent"));
        ArgumentCaptor<OpportunityLineItem> itemCaptor = ArgumentCaptor.forClass(OpportunityLineItem.class);
        verify(lineItemMapper).delete(any(QueryWrapper.class));
        verify(lineItemMapper).insert(itemCaptor.capture());
        assertEquals(320000L, itemCaptor.getValue().getAmountCent());
        verify(opportunityMapper).update(isNull(), any(UpdateWrapper.class));
        verify(auditLogMapper).insert(any(AuditLog.class));
    }

    /**
     * 验证明细查询会过滤异常跨租户数据。
     */
    @Test
    @SuppressWarnings("unchecked")
    void shouldListOpportunityLineItemsWithinTenant() {
        OpportunityMapper opportunityMapper = mock(OpportunityMapper.class);
        OpportunityLineItemMapper lineItemMapper = mock(OpportunityLineItemMapper.class);
        when(opportunityMapper.selectOne(any(QueryWrapper.class))).thenReturn(
                new Opportunity(901L, 88L, 501L, "年度采购", 10L, 0, "proposal", null, null));
        when(lineItemMapper.selectList(any(QueryWrapper.class))).thenReturn(Arrays.asList(
                new OpportunityLineItem(1L, 88L, 901L, 101L, "CRM实施", 2, 1000L, 100, 2000L),
                new OpportunityLineItem(2L, 99L, 901L, 101L, "外部", 1, 1L, 100, 1L)
        ));
        TenantOpportunityLineItemService service = new TenantOpportunityLineItemService(provider(opportunityMapper),
                missingProvider(), provider(lineItemMapper), missingProvider());

        List<Map<String, Object>> rows = service.opportunityLineItems(88L, 10L, "member", 901L);

        assertEquals(1, rows.size());
        assertEquals("CRM实施", rows.get(0).get("productName"));
    }

    /**
     * 验证数量必须大于 0。
     */
    @Test
    void shouldRejectInvalidQuantity() {
        TenantOpportunityLineItemService service = new TenantOpportunityLineItemService(missingProvider(),
                missingProvider(), missingProvider(), missingProvider());

        IllegalArgumentException ex = assertThrows(IllegalArgumentException.class,
                () -> service.saveOpportunityLineItems(88L, 10L, "tenant_admin", 901L,
                        Arrays.asList(map("productId", 101L, "quantity", 0))));

        assertEquals("数量必须大于 0", ex.getMessage());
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
