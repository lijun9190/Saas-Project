package com.aicode.saas;

import com.aicode.saas.module.audit.mapper.AuditLogMapper;
import com.aicode.saas.module.audit.model.AuditLog;
import com.aicode.saas.module.crm.mapper.ProductBundleItemMapper;
import com.aicode.saas.module.crm.mapper.ProductMapper;
import com.aicode.saas.module.crm.mapper.ProductStatusHistoryMapper;
import com.aicode.saas.module.crm.mapper.ProductVersionMapper;
import com.aicode.saas.module.crm.model.Product;
import com.aicode.saas.module.crm.model.ProductBundleItem;
import com.aicode.saas.module.crm.model.ProductStatusHistory;
import com.aicode.saas.module.crm.model.ProductVersion;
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
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * 租户产品目录服务测试，验证产品基础维护、版本快照、组合校验、租户边界和停用审计。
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
        ProductVersionMapper versionMapper = mock(ProductVersionMapper.class);
        ProductBundleItemMapper bundleItemMapper = mock(ProductBundleItemMapper.class);
        ProductStatusHistoryMapper statusHistoryMapper = mock(ProductStatusHistoryMapper.class);
        when(versionMapper.selectList(any(QueryWrapper.class))).thenReturn(Arrays.asList(
                new ProductVersion(201L, 88L, 101L, 2, 150000L, "2026-06-01", null, "提价")
        ));
        when(bundleItemMapper.selectList(any(QueryWrapper.class))).thenReturn(Arrays.asList(
                new ProductBundleItem(301L, 88L, 101L, 103L, "实施顾问包", 2)
        ));
        when(statusHistoryMapper.selectList(any(QueryWrapper.class))).thenReturn(Arrays.asList(
                new ProductStatusHistory(401L, 88L, 101L, "active", "inactive", 10L, "暂停销售")
        ));
        TenantProductService service = service(productMapper, missingProvider(),
                versionMapper, bundleItemMapper, statusHistoryMapper);

        List<Map<String, Object>> rows = service.tenantProducts(88L, null);

        assertEquals(1, rows.size());
        assertEquals("CRM实施服务", rows.get(0).get("name"));
        assertEquals(120000L, rows.get(0).get("standardPriceCent"));
        assertEquals(2, rows.get(0).get("currentVersionNo"));
        assertEquals(1, rows.get(0).get("priceVersionCount"));
        assertEquals(1, ((List<?>) rows.get(0).get("bundleItems")).size());
        assertEquals(1, ((List<?>) rows.get(0).get("statusHistory")).size());
        verify(productMapper).selectList(any(QueryWrapper.class));
    }

    /**
     * 验证新增产品会校验必填字段，并写入当前租户和操作者审计。
     */
    @Test
    void shouldCreateTenantProductAndWriteAudit() {
        ProductMapper productMapper = mock(ProductMapper.class);
        AuditLogMapper auditLogMapper = mock(AuditLogMapper.class);
        ProductVersionMapper versionMapper = mock(ProductVersionMapper.class);
        TenantProductService service = service(productMapper, provider(auditLogMapper),
                versionMapper, mock(ProductBundleItemMapper.class), mock(ProductStatusHistoryMapper.class));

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
        verify(versionMapper).insert(any(ProductVersion.class));
        verify(auditLogMapper).insert(any(AuditLog.class));
    }

    /**
     * 验证组合产品只允许引用当前租户启用产品，并把组合成员写入受控明细。
     */
    @Test
    void shouldCreateBundleProductWithActiveTenantMembers() {
        ProductMapper productMapper = mock(ProductMapper.class);
        ProductVersionMapper versionMapper = mock(ProductVersionMapper.class);
        ProductBundleItemMapper bundleItemMapper = mock(ProductBundleItemMapper.class);
        when(productMapper.selectList(any(QueryWrapper.class))).thenReturn(Arrays.asList(
                new Product(201L, 88L, "顾问服务", "SVC", "service", 50000L, "天", "active", null),
                new Product(202L, 99L, "外部产品", "OUT", "service", 1L, "次", "active", null),
                new Product(203L, 88L, "停用产品", "OLD", "service", 1L, "次", "inactive", null)
        ));
        TenantProductService service = service(productMapper, missingProvider(),
                versionMapper, bundleItemMapper, mock(ProductStatusHistoryMapper.class));

        Map<String, Object> row = service.createTenantProduct(88L, 10L, map(
                "name", "实施组合包",
                "productCode", "BUNDLE-IMPL",
                "productType", "bundle",
                "standardPriceCent", 100000L,
                "bundleItems", Arrays.asList(
                        map("productId", 201L, "quantity", 2),
                        map("productId", 202L, "quantity", 1),
                        map("productId", 203L, "quantity", 1)
                )
        ));

        assertEquals("bundle", row.get("productType"));
        ArgumentCaptor<ProductBundleItem> captor = ArgumentCaptor.forClass(ProductBundleItem.class);
        verify(bundleItemMapper).insert(captor.capture());
        assertEquals(88L, captor.getValue().getTenantId());
        assertEquals(201L, captor.getValue().getComponentProductId());
        assertEquals(2, captor.getValue().getQuantity());
    }

    /**
     * 验证组合产品没有任何当前租户启用成员时拒绝创建，避免跨租户或停用产品进入新报价。
     */
    @Test
    void shouldRejectBundleProductWithoutActiveTenantMembers() {
        ProductMapper productMapper = mock(ProductMapper.class);
        ProductBundleItemMapper bundleItemMapper = mock(ProductBundleItemMapper.class);
        when(productMapper.selectList(any(QueryWrapper.class))).thenReturn(Arrays.asList(
                new Product(202L, 99L, "外部产品", "OUT", "service", 1L, "次", "active", null),
                new Product(203L, 88L, "停用产品", "OLD", "service", 1L, "次", "inactive", null)
        ));
        TenantProductService service = service(productMapper, missingProvider(),
                mock(ProductVersionMapper.class), bundleItemMapper, mock(ProductStatusHistoryMapper.class));

        IllegalArgumentException error = assertThrows(IllegalArgumentException.class,
                () -> service.createTenantProduct(88L, 10L, map(
                        "name", "错误组合",
                        "productCode", "BAD-BUNDLE",
                        "productType", "bundle",
                        "bundleItems", Arrays.asList(map("productId", 202L), map("productId", 203L))
                )));

        assertEquals("组合产品至少需要一个当前企业启用成员", error.getMessage());
        verify(bundleItemMapper, never()).insert(any(ProductBundleItem.class));
    }

    /**
     * 验证停用产品使用租户和产品编号作为更新边界，避免跨租户停用。
     */
    @Test
    void shouldDisableTenantProductWithinTenant() {
        ProductMapper productMapper = mock(ProductMapper.class);
        when(productMapper.selectOne(any(QueryWrapper.class))).thenReturn(
                new Product(101L, 88L, "CRM实施服务", "CRM-SVC", "service", 120000L, "次", "active", "标准实施"));
        when(productMapper.update(isNull(), any(UpdateWrapper.class))).thenReturn(1);
        ProductStatusHistoryMapper statusHistoryMapper = mock(ProductStatusHistoryMapper.class);
        TenantProductService service = service(productMapper, missingProvider(),
                mock(ProductVersionMapper.class), mock(ProductBundleItemMapper.class), statusHistoryMapper);

        Map<String, Object> row = service.updateTenantProductStatus(88L, 10L, 101L, "inactive");

        assertEquals("inactive", row.get("status"));
        verify(productMapper).update(isNull(), any(UpdateWrapper.class));
        verify(statusHistoryMapper).insert(any(ProductStatusHistory.class));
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

    private TenantProductService service(ProductMapper productMapper,
                                         ObjectProvider<AuditLogMapper> auditLogMapperProvider,
                                         ProductVersionMapper versionMapper,
                                         ProductBundleItemMapper bundleItemMapper,
                                         ProductStatusHistoryMapper statusHistoryMapper) {
        return new TenantProductService(provider(productMapper), auditLogMapperProvider,
                provider(versionMapper), provider(bundleItemMapper), provider(statusHistoryMapper));
    }

    private Map<String, Object> map(Object... values) {
        Map<String, Object> data = new java.util.LinkedHashMap<>();
        for (int i = 0; i < values.length; i += 2) {
            data.put(String.valueOf(values[i]), values[i + 1]);
        }
        return data;
    }
}
