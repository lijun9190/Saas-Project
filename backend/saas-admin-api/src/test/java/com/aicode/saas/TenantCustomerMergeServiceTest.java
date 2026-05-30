package com.aicode.saas;

import com.aicode.saas.module.audit.mapper.AuditLogMapper;
import com.aicode.saas.module.audit.model.AuditLog;
import com.aicode.saas.module.crm.mapper.ContactMapper;
import com.aicode.saas.module.crm.mapper.CustomerAttachmentMapper;
import com.aicode.saas.module.crm.mapper.CustomerBusinessRecordMapper;
import com.aicode.saas.module.crm.mapper.CustomerCommunicationMapper;
import com.aicode.saas.module.crm.mapper.CustomerMapper;
import com.aicode.saas.module.crm.mapper.CustomerNoteMapper;
import com.aicode.saas.module.crm.mapper.FollowTaskMapper;
import com.aicode.saas.module.crm.mapper.ObjectTagMapper;
import com.aicode.saas.module.crm.mapper.OpportunityMapper;
import com.aicode.saas.module.crm.model.Contact;
import com.aicode.saas.module.crm.model.Customer;
import com.aicode.saas.module.crm.model.ObjectTag;
import com.aicode.saas.service.TenantCustomerMergeService;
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
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * 租户客户合并服务测试，验证重复客户识别、合并迁移和租户边界。
 */
class TenantCustomerMergeServiceTest {

    /**
     * 验证重复客户识别支持按客户名称和主联系人电话聚合候选客户。
     */
    @Test
    @SuppressWarnings("unchecked")
    void shouldFindDuplicateCustomersByNameAndPrimaryContactPhone() {
        CustomerMapper customerMapper = mock(CustomerMapper.class);
        ContactMapper contactMapper = mock(ContactMapper.class);
        Customer first = new Customer(501L, 88L, "北辰科技", 10L, null, "陈总");
        Customer second = new Customer(502L, 88L, "北辰科技", 11L, null, "王总");
        Customer third = new Customer(503L, 88L, "星河软件", 12L, null, "李总");
        when(customerMapper.selectList(any(QueryWrapper.class))).thenReturn(Arrays.asList(first, second, third));
        when(contactMapper.selectList(any(QueryWrapper.class))).thenReturn(Arrays.asList(
                new Contact(701L, 88L, 501L, "陈总", "CEO", "138-0000-0001", "chen@example.com", true),
                new Contact(702L, 88L, 503L, "李总", "CEO", "13800000001", "li@example.com", true)
        ));
        TenantCustomerMergeService service = new TenantCustomerMergeService(provider(customerMapper),
                provider(contactMapper), missingProvider());

        List<Map<String, Object>> nameGroups = service.findDuplicateTenantCustomers(88L, "name");
        List<Map<String, Object>> phoneGroups = service.findDuplicateTenantCustomers(88L, "phone");

        assertEquals(1, nameGroups.size());
        assertEquals(1, phoneGroups.size());
        assertTrue(String.valueOf(nameGroups).contains("北辰科技"));
        assertTrue(String.valueOf(phoneGroups).contains("13800000001"));
        verify(customerMapper, times(2)).selectList(any(QueryWrapper.class));
        verify(contactMapper, times(2)).selectList(any(QueryWrapper.class));
    }

    /**
     * 验证合并客户迁移关联对象、删除被合并客户，并且所有更新和删除都绑定当前租户。
     */
    @Test
    @SuppressWarnings("unchecked")
    void shouldMergeDuplicateCustomersAndMigrateRelatedRecordsWithinTenant() {
        CustomerMapper customerMapper = mock(CustomerMapper.class);
        ContactMapper contactMapper = mock(ContactMapper.class);
        CustomerNoteMapper noteMapper = mock(CustomerNoteMapper.class);
        CustomerCommunicationMapper communicationMapper = mock(CustomerCommunicationMapper.class);
        CustomerBusinessRecordMapper businessRecordMapper = mock(CustomerBusinessRecordMapper.class);
        CustomerAttachmentMapper attachmentMapper = mock(CustomerAttachmentMapper.class);
        OpportunityMapper opportunityMapper = mock(OpportunityMapper.class);
        FollowTaskMapper followTaskMapper = mock(FollowTaskMapper.class);
        ObjectTagMapper objectTagMapper = mock(ObjectTagMapper.class);
        AuditLogMapper auditLogMapper = mock(AuditLogMapper.class);
        Customer master = new Customer(501L, 88L, "北辰科技", 10L, null, "陈总");
        Customer merged = new Customer(502L, 88L, "北辰科技", 11L, null, "王总");
        when(customerMapper.selectOne(any(QueryWrapper.class))).thenReturn(master, merged);
        when(objectTagMapper.selectList(any(QueryWrapper.class))).thenReturn(Arrays.asList(
                new ObjectTag(1L, 88L, "customer", 502L, 9L, 11L)
        ));
        when(objectTagMapper.selectCount(any(QueryWrapper.class))).thenReturn(0L);
        TenantCustomerMergeService service = new TenantCustomerMergeService(provider(customerMapper),
                provider(contactMapper), provider(auditLogMapper));
        service.setCustomerNoteMapper(noteMapper);
        service.setCustomerCommunicationMapper(communicationMapper);
        service.setCustomerBusinessRecordMapper(businessRecordMapper);
        service.setCustomerAttachmentMapper(attachmentMapper);
        service.setOpportunityMapper(opportunityMapper);
        service.setFollowTaskMapper(followTaskMapper);
        service.setObjectTagMapper(objectTagMapper);

        Map<String, Object> result = service.mergeTenantCustomers(88L, 10L, "tenant_admin", map(
                "masterCustomerId", 501L,
                "mergedCustomerIds", Arrays.asList(502L),
                "duplicateType", "name"
        ));

        assertEquals(501L, result.get("masterCustomerId"));
        assertEquals(1, result.get("mergedCount"));
        verify(contactMapper, times(2)).update((Contact) isNull(), any(UpdateWrapper.class));
        verify(noteMapper).update(isNull(), any(UpdateWrapper.class));
        verify(communicationMapper).update(isNull(), any(UpdateWrapper.class));
        verify(businessRecordMapper).update(isNull(), any(UpdateWrapper.class));
        verify(attachmentMapper).update(isNull(), any(UpdateWrapper.class));
        verify(opportunityMapper).update(isNull(), any(UpdateWrapper.class));
        verify(followTaskMapper).update(isNull(), any(UpdateWrapper.class));
        verify(objectTagMapper).insert(any(ObjectTag.class));
        verify(objectTagMapper).delete(any(QueryWrapper.class));
        ArgumentCaptor<QueryWrapper> deleteCaptor = ArgumentCaptor.forClass(QueryWrapper.class);
        verify(customerMapper).delete(deleteCaptor.capture());
        assertTrue(deleteCaptor.getValue().getSqlSegment().contains("tenant_id"));
        assertTrue(deleteCaptor.getValue().getSqlSegment().contains("id"));
        verify(auditLogMapper).insert(any(AuditLog.class));
    }

    /**
     * 验证按主联系人电话合并时会读取主联系人参与重复维度校验。
     */
    @Test
    @SuppressWarnings("unchecked")
    void shouldMergeDuplicateCustomersByPrimaryContactPhone() {
        CustomerMapper customerMapper = mock(CustomerMapper.class);
        ContactMapper contactMapper = mock(ContactMapper.class);
        Customer master = new Customer(501L, 88L, "北辰科技总部", 10L, null, "陈总");
        Customer merged = new Customer(502L, 88L, "北辰科技分部", 11L, null, "王总");
        when(customerMapper.selectOne(any(QueryWrapper.class))).thenReturn(master, merged);
        when(contactMapper.selectList(any(QueryWrapper.class))).thenReturn(Arrays.asList(
                new Contact(701L, 88L, 501L, "陈总", "CEO", "138-0000-0001", "chen@example.com", true),
                new Contact(702L, 88L, 502L, "王总", "CFO", "13800000001", "wang@example.com", true)
        ));
        TenantCustomerMergeService service = new TenantCustomerMergeService(provider(customerMapper),
                provider(contactMapper), missingProvider());

        Map<String, Object> result = service.mergeTenantCustomers(88L, 10L, "tenant_admin", map(
                "masterCustomerId", 501L,
                "mergedCustomerIds", Arrays.asList(502L),
                "duplicateType", "phone"
        ));

        assertEquals("phone", result.get("duplicateReason"));
        verify(contactMapper, times(1)).selectList(any(QueryWrapper.class));
        verify(customerMapper).delete(any(QueryWrapper.class));
    }

    /**
     * 验证普通成员不能执行客户合并，避免跨负责人误合并客户。
     */
    @Test
    void shouldRejectMemberCustomerMerge() {
        TenantCustomerMergeService service = new TenantCustomerMergeService(missingProvider(),
                missingProvider(), missingProvider());

        IllegalStateException exception = assertThrows(IllegalStateException.class,
                () -> service.mergeTenantCustomers(88L, 10L, "member", map(
                        "masterCustomerId", 501L,
                        "mergedCustomerIds", Arrays.asList(502L),
                        "duplicateType", "name"
                )));

        assertEquals("普通成员不能合并客户", exception.getMessage());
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
