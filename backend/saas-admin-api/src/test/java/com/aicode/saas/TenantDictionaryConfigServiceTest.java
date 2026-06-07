package com.aicode.saas;

import com.aicode.saas.module.audit.mapper.AuditLogMapper;
import com.aicode.saas.module.crm.mapper.TenantDictionaryItemMapper;
import com.aicode.saas.module.crm.model.TenantDictionaryItem;
import com.aicode.saas.service.TenantDictionaryConfigService;
import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.beans.factory.ObjectProvider;

import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * 租户业务字典配置服务测试，验证字典项按租户覆盖、默认回退和停用语义。
 */
class TenantDictionaryConfigServiceTest {

    /**
     * 验证查询客户等级字典时优先返回当前租户配置，缺失时回退平台默认值。
     */
    @Test
    @SuppressWarnings("unchecked")
    void shouldListTenantDictionaryItemsWithDefaultFallback() {
        TenantDictionaryItemMapper dictionaryMapper = mock(TenantDictionaryItemMapper.class);
        when(dictionaryMapper.selectList(any(QueryWrapper.class))).thenReturn(Arrays.asList(
                new TenantDictionaryItem(1L, null, "customer_level", "normal", "普通客户", 10, true, true),
                new TenantDictionaryItem(2L, 88L, "customer_level", "vip", "战略客户", 20, true, false),
                new TenantDictionaryItem(3L, 99L, "customer_level", "secret", "外部客户", 30, true, false)
        ));
        TenantDictionaryConfigService service = new TenantDictionaryConfigService(provider(dictionaryMapper), missingProvider());

        List<Map<String, Object>> items = service.dictionaryItems(88L, "customer_level");

        assertEquals(2, items.size());
        assertTrue(items.stream().anyMatch(item -> "normal".equals(item.get("itemCode"))
                && Boolean.TRUE.equals(item.get("builtIn"))));
        assertTrue(items.stream().anyMatch(item -> "vip".equals(item.get("itemCode"))
                && "战略客户".equals(item.get("itemName"))));
    }

    /**
     * 验证字典表暂无平台种子数据时，仍返回当前类型的内置默认字典项。
     */
    @Test
    @SuppressWarnings("unchecked")
    void shouldFallbackToBuiltInDictionaryWhenTableIsEmpty() {
        TenantDictionaryItemMapper dictionaryMapper = mock(TenantDictionaryItemMapper.class);
        when(dictionaryMapper.selectList(any(QueryWrapper.class))).thenReturn(Collections.emptyList());
        TenantDictionaryConfigService service = new TenantDictionaryConfigService(provider(dictionaryMapper), missingProvider());

        List<Map<String, Object>> items = service.dictionaryItems(88L, "contract_type");

        assertEquals(2, items.size());
        assertTrue(items.stream().anyMatch(item -> "new_sale".equals(item.get("itemCode"))));
        assertTrue(items.stream().allMatch(item -> Boolean.TRUE.equals(item.get("readonly"))));
    }

    /**
     * 验证保存字典项时只允许业务白名单类型，并忽略前端提交的租户编号。
     */
    @Test
    @SuppressWarnings("unchecked")
    void shouldSaveDictionaryItemWithinCurrentTenant() {
        TenantDictionaryItemMapper dictionaryMapper = mock(TenantDictionaryItemMapper.class);
        AuditLogMapper auditLogMapper = mock(AuditLogMapper.class);
        TenantDictionaryConfigService service = new TenantDictionaryConfigService(provider(dictionaryMapper), provider(auditLogMapper));

        Map<String, Object> row = service.saveDictionaryItem(88L, 20L, map(
                "tenantId", 999L,
                "dictionaryType", "contract_type",
                "itemCode", "renewal",
                "itemName", "续费合同",
                "sortOrder", 30,
                "enabled", true
        ));

        ArgumentCaptor<TenantDictionaryItem> captor = ArgumentCaptor.forClass(TenantDictionaryItem.class);
        verify(dictionaryMapper).insert(captor.capture());
        assertEquals(88L, captor.getValue().getTenantId());
        assertEquals("contract_type", row.get("dictionaryType"));
        assertEquals("renewal", row.get("itemCode"));
        verify(auditLogMapper).insert(any());
    }

    /**
     * 验证停用字典项使用状态更新，不提供物理删除入口，避免已引用字典项丢失历史含义。
     */
    @Test
    @SuppressWarnings("unchecked")
    void shouldDisableDictionaryItemInsteadOfPhysicalDelete() {
        TenantDictionaryItemMapper dictionaryMapper = mock(TenantDictionaryItemMapper.class);
        when(dictionaryMapper.selectOne(any(QueryWrapper.class))).thenReturn(
                new TenantDictionaryItem(8L, 88L, "ticket_type", "after_sale", "售后问题", 10, true, false)
        );
        TenantDictionaryConfigService service = new TenantDictionaryConfigService(provider(dictionaryMapper), missingProvider());

        Map<String, Object> row = service.changeItemStatus(88L, 20L, "ticket_type", "after_sale", false);

        ArgumentCaptor<TenantDictionaryItem> captor = ArgumentCaptor.forClass(TenantDictionaryItem.class);
        verify(dictionaryMapper).updateById(captor.capture());
        assertEquals(Boolean.FALSE, row.get("enabled"));
        assertEquals(Boolean.FALSE, captor.getValue().getEnabled());
    }

    /**
     * 验证非法字典类型不能写入，避免租户伪造任意配置类别。
     */
    @Test
    void shouldRejectUnsupportedDictionaryType() {
        TenantDictionaryConfigService service = new TenantDictionaryConfigService(missingProvider(), missingProvider());

        IllegalArgumentException error = assertThrows(IllegalArgumentException.class,
                () -> service.saveDictionaryItem(88L, 20L, map(
                        "dictionaryType", "invoice_status",
                        "itemCode", "paid",
                        "itemName", "已支付"
                )));

        assertEquals("字典类型不支持", error.getMessage());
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
