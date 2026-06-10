package com.aicode.saas;

import com.aicode.saas.module.audit.mapper.AuditLogMapper;
import com.aicode.saas.module.crm.mapper.ContactMapper;
import com.aicode.saas.module.crm.mapper.ContactRelationshipMapper;
import com.aicode.saas.module.crm.mapper.CustomerMapper;
import com.aicode.saas.module.crm.model.Contact;
import com.aicode.saas.module.crm.model.ContactRelationship;
import com.aicode.saas.module.crm.model.Customer;
import com.aicode.saas.service.TenantContactRelationshipService;
import com.aicode.saas.service.TenantDataScopeService;
import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import com.baomidou.mybatisplus.core.conditions.update.UpdateWrapper;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.ObjectProvider;

import java.util.Arrays;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.nullable;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * 联系人关系网络服务测试，验证决策链关系和联系人合并迁移。
 */
class TenantContactRelationshipServiceTest {

    /**
     * 验证联系人关系网络支持汇报、影响、推荐和阻碍关系。
     */
    @Test
    @SuppressWarnings("unchecked")
    void shouldCreateAndListContactRelationshipNetwork() throws Exception {
        ContactMapper contactMapper = mock(ContactMapper.class);
        CustomerMapper customerMapper = mock(CustomerMapper.class);
        ContactRelationshipMapper relationshipMapper = mock(ContactRelationshipMapper.class);
        AuditLogMapper auditLogMapper = mock(AuditLogMapper.class);
        TenantDataScopeService dataScopeService = mock(TenantDataScopeService.class);
        when(customerMapper.selectOne(any(QueryWrapper.class)))
                .thenReturn(new Customer(501L, 88L, "决策客户", 10L, null, "陈总"));
        when(dataScopeService.canWriteObject(88L, 10L, "member", "customer", 501L, 10L)).thenReturn(true);
        when(dataScopeService.canReadObject(88L, 10L, "member", "customer", 501L, 10L)).thenReturn(true);
        when(contactMapper.selectOne(any(QueryWrapper.class))).thenReturn(contact(1L, "采购经理"), contact(2L, "CEO"));
        when(relationshipMapper.insert(any(ContactRelationship.class))).thenAnswer(invocation -> {
            setId(invocation.getArgument(0), 801L);
            return 1;
        });
        when(relationshipMapper.selectList(any(QueryWrapper.class))).thenReturn(Arrays.asList(
                new ContactRelationship(801L, 88L, 501L, 1L, 2L, "influence", "关键影响", 10L)
        ));
        TenantContactRelationshipService service = new TenantContactRelationshipService(
                provider(contactMapper), provider(relationshipMapper), provider(auditLogMapper));
        service.setCustomerMapperProvider(provider(customerMapper));
        service.setTenantDataScopeService(dataScopeService);

        Map<String, Object> created = service.createRelationship(88L, 10L, "member", 501L, map(
                "fromContactId", 1L, "toContactId", 2L, "relationType", "influence", "remark", "关键影响"));
        List<Map<String, Object>> rows = service.relationships(88L, 10L, "member", 501L);

        assertEquals(801L, created.get("id"));
        assertEquals(1, rows.size());
        assertEquals("influence", rows.get(0).get("relationType"));
        verify(auditLogMapper).insert(any());
    }

    /**
     * 验证合并联系人时会迁移来源联系人作为起点或终点的关系。
     */
    @Test
    void shouldMoveRelationshipWhenContactMerged() {
        CustomerMapper customerMapper = mock(CustomerMapper.class);
        ContactMapper contactMapper = mock(ContactMapper.class);
        ContactRelationshipMapper relationshipMapper = mock(ContactRelationshipMapper.class);
        TenantDataScopeService dataScopeService = mock(TenantDataScopeService.class);
        when(customerMapper.selectOne(any(QueryWrapper.class)))
                .thenReturn(new Customer(501L, 88L, "决策客户", 10L, null, "陈总"));
        when(contactMapper.selectOne(any(QueryWrapper.class))).thenReturn(contact(1L, "采购经理"), contact(2L, "CEO"));
        when(dataScopeService.canWriteObject(88L, 10L, "member", "customer", 501L, 10L)).thenReturn(true);
        when(relationshipMapper.update(nullable(ContactRelationship.class), any(UpdateWrapper.class))).thenReturn(1);
        TenantContactRelationshipService service = new TenantContactRelationshipService(
                provider(contactMapper), provider(relationshipMapper), missingProvider());
        service.setCustomerMapperProvider(provider(customerMapper));
        service.setTenantDataScopeService(dataScopeService);

        Map<String, Object> result = service.moveRelationshipsForMerge(88L, 10L, "member", 501L, 1L, 2L);

        assertEquals(2, result.get("movedUpdates"));
        verify(relationshipMapper, org.mockito.Mockito.times(2)).update(nullable(ContactRelationship.class), any(UpdateWrapper.class));
    }

    /**
     * 验证普通成员不能读取或创建其他负责人客户下的决策链关系。
     */
    @Test
    void shouldRejectDecisionChainOutsideCustomerScope() {
        CustomerMapper customerMapper = mock(CustomerMapper.class);
        TenantDataScopeService dataScopeService = mock(TenantDataScopeService.class);
        when(customerMapper.selectOne(any(QueryWrapper.class)))
                .thenReturn(new Customer(501L, 88L, "其他客户", 30L, null, "陈总"));
        when(dataScopeService.canReadObject(88L, 10L, "member", "customer", 501L, 30L)).thenReturn(false);
        when(dataScopeService.canWriteObject(88L, 10L, "member", "customer", 501L, 30L)).thenReturn(false);
        TenantContactRelationshipService service = new TenantContactRelationshipService(
                missingProvider(), missingProvider(), missingProvider());
        service.setCustomerMapperProvider(provider(customerMapper));
        service.setTenantDataScopeService(dataScopeService);

        assertThrows(IllegalArgumentException.class,
                () -> service.relationships(88L, 10L, "member", 501L));
        assertThrows(IllegalArgumentException.class,
                () -> service.createRelationship(88L, 10L, "member", 501L, map(
                        "fromContactId", 1L, "toContactId", 2L, "relationType", "influence")));
    }

    /**
     * 验证修改联系人关系时同时校验路径客户、关系对象和关系两端联系人。
     */
    @Test
    void shouldUpdateRelationshipWithinAuthorizedCustomer() {
        CustomerMapper customerMapper = mock(CustomerMapper.class);
        ContactMapper contactMapper = mock(ContactMapper.class);
        ContactRelationshipMapper relationshipMapper = mock(ContactRelationshipMapper.class);
        TenantDataScopeService dataScopeService = mock(TenantDataScopeService.class);
        when(customerMapper.selectOne(any(QueryWrapper.class)))
                .thenReturn(new Customer(501L, 88L, "决策客户", 10L, null, "陈总"));
        when(dataScopeService.canWriteObject(88L, 10L, "member", "customer", 501L, 10L)).thenReturn(true);
        when(contactMapper.selectOne(any(QueryWrapper.class))).thenReturn(contact(1L, "采购经理"), contact(2L, "CEO"));
        when(relationshipMapper.selectOne(any(QueryWrapper.class))).thenReturn(
                new ContactRelationship(801L, 88L, 501L, 1L, 2L, "influence", "旧关系", 10L));
        when(relationshipMapper.update(any(ContactRelationship.class), any(UpdateWrapper.class))).thenReturn(1);
        TenantContactRelationshipService service = new TenantContactRelationshipService(
                provider(contactMapper), provider(relationshipMapper), missingProvider());
        service.setCustomerMapperProvider(provider(customerMapper));
        service.setTenantDataScopeService(dataScopeService);

        Map<String, Object> updated = service.updateRelationship(88L, 10L, "member", 501L, 801L, map(
                "fromContactId", 1L, "toContactId", 2L, "relationType", "report_to", "remark", "直接汇报"));

        assertEquals("report_to", updated.get("relationType"));
        assertEquals("直接汇报", updated.get("remark"));
    }

    private Contact contact(Long id, String name) {
        return new Contact(id, 88L, 501L, name, "职务", null, null, false);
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
