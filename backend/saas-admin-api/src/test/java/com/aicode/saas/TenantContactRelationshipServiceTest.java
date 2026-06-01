package com.aicode.saas;

import com.aicode.saas.module.audit.mapper.AuditLogMapper;
import com.aicode.saas.module.crm.mapper.ContactMapper;
import com.aicode.saas.module.crm.mapper.ContactRelationshipMapper;
import com.aicode.saas.module.crm.model.Contact;
import com.aicode.saas.module.crm.model.ContactRelationship;
import com.aicode.saas.service.TenantContactRelationshipService;
import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import com.baomidou.mybatisplus.core.conditions.update.UpdateWrapper;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.ObjectProvider;

import java.util.Arrays;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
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
        ContactRelationshipMapper relationshipMapper = mock(ContactRelationshipMapper.class);
        AuditLogMapper auditLogMapper = mock(AuditLogMapper.class);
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

        Map<String, Object> created = service.createRelationship(88L, 10L, 501L, map(
                "fromContactId", 1L, "toContactId", 2L, "relationType", "influence", "remark", "关键影响"));
        List<Map<String, Object>> rows = service.relationships(88L, 501L);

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
        ContactRelationshipMapper relationshipMapper = mock(ContactRelationshipMapper.class);
        when(relationshipMapper.update(nullable(ContactRelationship.class), any(UpdateWrapper.class))).thenReturn(1);
        TenantContactRelationshipService service = new TenantContactRelationshipService(
                missingProvider(), provider(relationshipMapper), missingProvider());

        Map<String, Object> result = service.moveRelationshipsForMerge(88L, 501L, 1L, 2L);

        assertEquals(2, result.get("movedUpdates"));
        verify(relationshipMapper, org.mockito.Mockito.times(2)).update(nullable(ContactRelationship.class), any(UpdateWrapper.class));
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
