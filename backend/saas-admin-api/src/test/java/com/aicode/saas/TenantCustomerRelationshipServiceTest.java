package com.aicode.saas;

import com.aicode.saas.module.audit.mapper.AuditLogMapper;
import com.aicode.saas.module.crm.mapper.CustomerMapper;
import com.aicode.saas.module.crm.mapper.CustomerRelationshipMapper;
import com.aicode.saas.module.crm.model.Customer;
import com.aicode.saas.module.crm.model.CustomerRelationship;
import com.aicode.saas.service.TenantCustomerRelationshipService;
import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.ObjectProvider;

import java.util.Arrays;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * 客户关系图谱服务测试，验证关系类型、租户边界和审计。
 */
class TenantCustomerRelationshipServiceTest {

    /**
     * 验证创建客户关系时校验当前租户客户并写入审计。
     */
    @Test
    void shouldCreateCustomerRelationshipWithAudit() throws Exception {
        CustomerMapper customerMapper = mock(CustomerMapper.class);
        CustomerRelationshipMapper relationshipMapper = mock(CustomerRelationshipMapper.class);
        AuditLogMapper auditLogMapper = mock(AuditLogMapper.class);
        when(customerMapper.selectOne(any(QueryWrapper.class))).thenReturn(customer(1L, "甲方"), customer(2L, "渠道商"));
        when(relationshipMapper.insert(any(CustomerRelationship.class))).thenAnswer(invocation -> {
            setId(invocation.getArgument(0), 701L);
            return 1;
        });
        TenantCustomerRelationshipService service = new TenantCustomerRelationshipService(
                provider(customerMapper), provider(relationshipMapper), provider(auditLogMapper));

        Map<String, Object> row = service.createRelationship(88L, 10L, map(
                "fromCustomerId", 1L, "toCustomerId", 2L, "relationType", "channel", "remark", "渠道合作"));

        assertEquals(701L, row.get("id"));
        assertEquals("channel", row.get("relationType"));
        verify(auditLogMapper).insert(any());
    }

    /**
     * 验证客户关系列表聚合当前客户的双向关系。
     */
    @Test
    @SuppressWarnings("unchecked")
    void shouldListCustomerRelationshipGraph() {
        CustomerMapper customerMapper = mock(CustomerMapper.class);
        CustomerRelationshipMapper relationshipMapper = mock(CustomerRelationshipMapper.class);
        when(customerMapper.selectOne(any(QueryWrapper.class))).thenReturn(customer(1L, "甲方"));
        when(relationshipMapper.selectList(any(QueryWrapper.class))).thenReturn(Arrays.asList(
                new CustomerRelationship(1L, 88L, 1L, 2L, "partner", "联合投标", 10L),
                new CustomerRelationship(2L, 99L, 1L, 3L, "partner", "外部", 10L)
        ));
        TenantCustomerRelationshipService service = new TenantCustomerRelationshipService(
                provider(customerMapper), provider(relationshipMapper), missingProvider());

        List<Map<String, Object>> rows = service.relationships(88L, 1L, 10L, "tenant_admin");

        assertEquals(1, rows.size());
        assertEquals("outbound", rows.get(0).get("direction"));
    }

    /**
     * 验证不支持的客户关系类型会被拒绝。
     */
    @Test
    void shouldRejectUnsupportedRelationshipType() {
        TenantCustomerRelationshipService service = new TenantCustomerRelationshipService(
                missingProvider(), missingProvider(), missingProvider());

        assertThrows(IllegalArgumentException.class, () -> service.createRelationship(88L, 10L, map(
                "fromCustomerId", 1L, "toCustomerId", 2L, "relationType", "sql")));
    }

    private Customer customer(Long id, String name) {
        return new Customer(id, 88L, name, 10L, null, "联系人");
    }

    private void setId(Object target, Long value) throws Exception {
        java.lang.reflect.Field field = target.getClass().getDeclaredField("id");
        field.setAccessible(true);
        field.set(target, value);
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
