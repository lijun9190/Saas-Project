package com.aicode.saas;

import com.aicode.saas.module.crm.mapper.CustomerAttachmentMapper;
import com.aicode.saas.module.crm.mapper.CustomerMapper;
import com.aicode.saas.module.crm.model.Customer;
import com.aicode.saas.module.crm.model.CustomerAttachment;
import com.aicode.saas.service.TenantCustomerAttachmentService;
import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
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
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * 租户客户附件服务测试，验证附件元数据始终绑定租户、客户和上传人。
 */
class TenantCustomerAttachmentServiceTest {

    /**
     * 验证新增附件元数据前会校验客户归属，并且忽略前端伪造的租户和客户字段。
     */
    @Test
    @SuppressWarnings("unchecked")
    void shouldCreateCustomerAttachmentMetadataWithinTenantCustomer() {
        CustomerMapper customerMapper = mock(CustomerMapper.class);
        CustomerAttachmentMapper attachmentMapper = mock(CustomerAttachmentMapper.class);
        when(customerMapper.selectOne(any(QueryWrapper.class)))
                .thenReturn(new Customer(501L, 88L, "未来客户", 10L, null, "陈总"));
        TenantCustomerAttachmentService service = new TenantCustomerAttachmentService(
                provider(customerMapper), provider(attachmentMapper));

        Map<String, Object> row = service.createAttachment(88L, 10L, 501L, map(
                "tenantId", 99L,
                "customerId", 999L,
                "fileName", "合同.pdf",
                "contentType", "application/pdf",
                "fileSize", 2048L,
                "storageKey", "tenant/88/customer/501/contract.pdf"
        ));

        assertEquals(88L, row.get("tenantId"));
        assertEquals(501L, row.get("customerId"));
        assertEquals("合同.pdf", row.get("fileName"));
        ArgumentCaptor<CustomerAttachment> attachmentCaptor = ArgumentCaptor.forClass(CustomerAttachment.class);
        verify(attachmentMapper).insert(attachmentCaptor.capture());
        assertEquals(88L, attachmentCaptor.getValue().getTenantId());
        assertEquals(501L, attachmentCaptor.getValue().getCustomerId());
        assertEquals(10L, attachmentCaptor.getValue().getUploadedByUserId());
    }

    /**
     * 验证附件列表只返回当前租户当前客户的记录，即使测试桩返回异常数据也会二次过滤。
     */
    @Test
    @SuppressWarnings("unchecked")
    void shouldListCustomerAttachmentsWithinTenantCustomer() {
        CustomerMapper customerMapper = mock(CustomerMapper.class);
        CustomerAttachmentMapper attachmentMapper = mock(CustomerAttachmentMapper.class);
        when(customerMapper.selectOne(any(QueryWrapper.class)))
                .thenReturn(new Customer(501L, 88L, "未来客户", 10L, null, "陈总"));
        CustomerAttachment valid = new CustomerAttachment(701L, 88L, 501L, "合同.pdf",
                "application/pdf", 2048L, "tenant/88/customer/501/contract.pdf", 10L);
        CustomerAttachment foreignTenant = new CustomerAttachment(702L, 99L, 501L, "跨租户.pdf",
                "application/pdf", 2048L, "tenant/99/customer/501/file.pdf", 10L);
        when(attachmentMapper.selectList(any(QueryWrapper.class))).thenReturn(Arrays.asList(valid, foreignTenant));
        TenantCustomerAttachmentService service = new TenantCustomerAttachmentService(
                provider(customerMapper), provider(attachmentMapper));

        List<Map<String, Object>> rows = service.attachments(88L, 10L, "member", 501L);

        assertEquals(1, rows.size());
        assertEquals(701L, rows.get(0).get("id"));
        assertTrue(!String.valueOf(rows).contains("跨租户"));
        ArgumentCaptor<QueryWrapper> queryCaptor = ArgumentCaptor.forClass(QueryWrapper.class);
        verify(attachmentMapper).selectList(queryCaptor.capture());
        String sql = queryCaptor.getValue().getSqlSegment();
        assertTrue(sql.contains("tenant_id"));
        assertTrue(sql.contains("customer_id"));
    }

    /**
     * 验证删除附件必须同时命中租户、客户和附件编号，避免只按全局 ID 误删。
     */
    @Test
    @SuppressWarnings("unchecked")
    void shouldDeleteCustomerAttachmentByTenantCustomerAndAttachmentId() {
        CustomerMapper customerMapper = mock(CustomerMapper.class);
        CustomerAttachmentMapper attachmentMapper = mock(CustomerAttachmentMapper.class);
        when(customerMapper.selectOne(any(QueryWrapper.class)))
                .thenReturn(new Customer(501L, 88L, "未来客户", 10L, null, "陈总"));
        CustomerAttachment attachment = new CustomerAttachment(701L, 88L, 501L, "合同.pdf",
                "application/pdf", 2048L, "tenant/88/customer/501/contract.pdf", 10L);
        when(attachmentMapper.selectOne(any(QueryWrapper.class))).thenReturn(attachment);
        when(attachmentMapper.delete(any(QueryWrapper.class))).thenReturn(1);
        TenantCustomerAttachmentService service = new TenantCustomerAttachmentService(
                provider(customerMapper), provider(attachmentMapper));

        Map<String, Object> result = service.deleteAttachment(88L, 10L, "member", 501L, 701L);

        assertEquals(true, result.get("deleted"));
        ArgumentCaptor<QueryWrapper> deleteCaptor = ArgumentCaptor.forClass(QueryWrapper.class);
        verify(attachmentMapper).delete(deleteCaptor.capture());
        String sql = deleteCaptor.getValue().getSqlSegment();
        assertTrue(sql.contains("tenant_id"));
        assertTrue(sql.contains("customer_id"));
        assertTrue(sql.contains("id"));
    }

    /**
     * 验证普通成员不能读取或删除非本人负责客户的附件。
     */
    @Test
    void shouldRejectMemberAccessToOtherOwnerCustomerAttachment() {
        CustomerMapper customerMapper = mock(CustomerMapper.class);
        when(customerMapper.selectOne(any(QueryWrapper.class))).thenReturn(null);
        TenantCustomerAttachmentService service = new TenantCustomerAttachmentService(
                provider(customerMapper), missingProvider());

        IllegalArgumentException exception = assertThrows(IllegalArgumentException.class,
                () -> service.attachments(88L, 10L, "member", 501L));

        assertEquals("客户不存在或不属于当前企业", exception.getMessage());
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
        java.util.Map<String, Object> data = new java.util.LinkedHashMap<>();
        for (int i = 0; i < values.length; i += 2) {
            data.put(String.valueOf(values[i]), values[i + 1]);
        }
        return data;
    }
}
