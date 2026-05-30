package com.aicode.saas;

import com.aicode.saas.module.audit.mapper.AuditLogMapper;
import com.aicode.saas.module.audit.model.AuditLog;
import com.aicode.saas.module.crm.mapper.ProductMapper;
import com.aicode.saas.module.crm.model.Product;
import com.aicode.saas.service.TenantProductService;
import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import com.baomidou.mybatisplus.core.conditions.update.UpdateWrapper;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.beans.factory.ObjectProvider;

import java.util.Arrays;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * 租户产品目录服务测试，验证产品基础维护、租户边界和停用审计。
 */
class TenantProductServiceTest {

    /**
     * 验证产品目录只返回当前租户启用产品，并按服务端字段组装前端行。
     */
    @Test
    @SuppressWarnings("unchecked")
    void shouldListTenantProductCatalogWithinTenant() {
        ProductMapper productMapper = mock(ProductMapper.class);
        Product valid = new Product(101L, 88L, "CRM实施服务", "CRM-SVC", "service", 120000L, "次", "active", "标准实施");
        Product foreign = new Product(102L, 99L, "外部产品", "OUT", "goods", 1L, "个", "active", null);
        when(productMapper.selectList(any(QueryWrapper.class))).thenReturn(Arrays.asList(valid, foreign));
        TenantProductService service = new TenantProductService(provider(productMapper), missingProvider());

        List<Map<String, Object>> rows = service.tenantProducts(88L, null);

        assertEquals(1, rows.size());
        assertEquals("CRM实施服务", rows.get(0).get("name"));
        assertEquals(120000L, rows.get(0).get("standardPriceCent"));
        verify(productMapper).selectList(any(QueryWrapper.class));
    }

    /**
     * 验证新增产品会校验必填字段，并写入当前租户和操作者审计。
     */
    @Test
    void shouldCreateTenantProductAndWriteAudit() {
        ProductMapper productMapper = mock(ProductMapper.class);
        AuditLogMapper auditLogMapper = mock(AuditLogMapper.class);
        TenantProductService service = new TenantProductService(provider(productMapper), provider(auditLogMapper));

        Map<String, Object> row = service.createTenantProduct(88L, 10L, map(
                "name", "年度订阅服务",
                "productCode", "SUB-YEAR",
                "productType", "service",
                "standardPriceCent", 990000,
                "unit", "年",
                "description", "年度服务包"
        ));

        assertEquals("年度订阅服务", row.get("name"));
        ArgumentCaptor<Product> captor = ArgumentCaptor.forClass(Product.class);
        verify(productMapper).insert(captor.capture());
        assertEquals(88L, captor.getValue().getTenantId());
        assertEquals("SUB-YEAR", captor.getValue().getProductCode());
        verify(auditLogMapper).insert(any(AuditLog.class));
    }

    /**
     * 验证停用产品使用租户和产品编号作为更新边界，避免跨租户停用。
     */
    @Test
    void shouldDisableTenantProductWithinTenant() {
        ProductMapper productMapper = mock(ProductMapper.class);
        when(productMapper.update(isNull(), any(UpdateWrapper.class))).thenReturn(1);
        TenantProductService service = new TenantProductService(provider(productMapper), missingProvider());

        Map<String, Object> row = service.updateTenantProductStatus(88L, 10L, 101L, "inactive");

        assertEquals("inactive", row.get("status"));
        verify(productMapper).update(isNull(), any(UpdateWrapper.class));
    }

    /**
     * 验证产品价格不能为负数。
     */
    @Test
    void shouldRejectNegativeProductPrice() {
        TenantProductService service = new TenantProductService(missingProvider(), missingProvider());

        IllegalArgumentException ex = assertThrows(IllegalArgumentException.class,
                () -> service.createTenantProduct(88L, 10L, map(
                        "name", "错误产品",
                        "productCode", "BAD",
                        "productType", "service",
                        "standardPriceCent", -1
                )));

        assertEquals("标准价不能小于 0", ex.getMessage());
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
