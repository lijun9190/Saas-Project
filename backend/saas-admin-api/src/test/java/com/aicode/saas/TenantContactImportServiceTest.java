package com.aicode.saas;

import com.aicode.saas.module.crm.mapper.ContactMapper;
import com.aicode.saas.module.crm.mapper.CustomerMapper;
import com.aicode.saas.module.crm.model.Contact;
import com.aicode.saas.module.crm.model.Customer;
import com.aicode.saas.service.TenantContactImportService;
import com.aicode.saas.service.TenantImportPreviewService;
import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.beans.factory.ObjectProvider;

import java.util.Arrays;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * 租户联系人导入服务测试，验证联系人按客户名称或编号关联、客户范围和联系人去重。
 */
class TenantContactImportServiceTest {

    /**
     * 验证联系人预检会识别客户关联、同客户下姓名/手机号/邮箱重复和成员数据范围错误，且不写联系人表。
     */
    @Test
    @SuppressWarnings("unchecked")
    void shouldPreviewContactImportWithCustomerLinkDuplicateAndScopeErrors() {
        TenantImportPreviewService previewService = mock(TenantImportPreviewService.class);
        CustomerMapper customerMapper = mock(CustomerMapper.class);
        ContactMapper contactMapper = mock(ContactMapper.class);
        String csv = "客户编号,客户名称,联系人姓名,手机号,邮箱,职务,部门,备注\n"
                + "CUST-001,,李四,13800000002,new@example.com,采购经理,采购部,新联系人\n"
                + ",未来科技,张三,13800000003,name@example.com,CEO,管理层,姓名重复\n"
                + ",未来科技,王五,13800000001,phone@example.com,CTO,技术部,电话重复\n"
                + ",未来科技,赵六,13800000004,dup@example.com,CFO,财务部,邮箱重复\n"
                + "NO-SUCH,,钱七,13800000005,qian@example.com,经理,销售部,客户不存在\n"
                + "CUST-002,,孙八,13800000006,sun@example.com,经理,销售部,无权限\n";
        when(previewService.previewCsv(88L, "contact", map("content", csv))).thenReturn(basePreview(6, 6, 0));
        Customer ownedCustomer = new Customer(501L, 88L, "CUST-001", "未来科技", 10L, null, null);
        Customer otherOwnerCustomer = new Customer(502L, 88L, "CUST-002", "他人客户", 11L, null, null);
        when(customerMapper.selectList(any(QueryWrapper.class))).thenReturn(Arrays.asList(ownedCustomer, otherOwnerCustomer));
        when(contactMapper.selectList(any(QueryWrapper.class))).thenReturn(Collections.singletonList(
                new Contact(701L, 88L, 501L, "张三", "CEO", "13800000001", "dup@example.com", true)
        ));
        TenantContactImportService service = new TenantContactImportService(provider(previewService),
                provider(customerMapper), provider(contactMapper));

        Map<String, Object> result = service.previewContacts(88L, 10L, "member", map("content", csv));
        Map<String, Object> summary = (Map<String, Object>) result.get("summary");
        List<Map<String, Object>> errors = (List<Map<String, Object>>) summary.get("rowErrors");

        assertEquals(false, result.get("imported"));
        assertEquals(6, summary.get("totalRows"));
        assertEquals(1, summary.get("validRows"));
        assertEquals(5, summary.get("errorRows"));
        assertEquals(3, summary.get("duplicateRows"));
        assertTrue(errors.stream().anyMatch(error -> Integer.valueOf(3).equals(error.get("lineNumber"))
                && String.valueOf(error.get("reason")).contains("联系人重复")));
        assertTrue(errors.stream().anyMatch(error -> Integer.valueOf(4).equals(error.get("lineNumber"))
                && String.valueOf(error.get("reason")).contains("手机号重复")));
        assertTrue(errors.stream().anyMatch(error -> Integer.valueOf(5).equals(error.get("lineNumber"))
                && String.valueOf(error.get("reason")).contains("邮箱重复")));
        assertTrue(errors.stream().anyMatch(error -> Integer.valueOf(6).equals(error.get("lineNumber"))
                && String.valueOf(error.get("reason")).contains("客户不存在")));
        assertTrue(errors.stream().anyMatch(error -> Integer.valueOf(7).equals(error.get("lineNumber"))
                && String.valueOf(error.get("reason")).contains("无权为该客户导入联系人")));
        verify(contactMapper, never()).insert(any(Contact.class));
    }

    /**
     * 验证正式导入只写入成功关联客户且不重复的联系人，重复联系人默认跳过。
     */
    @Test
    @SuppressWarnings("unchecked")
    void shouldImportOnlyLinkedNonDuplicateContacts() {
        TenantImportPreviewService previewService = mock(TenantImportPreviewService.class);
        CustomerMapper customerMapper = mock(CustomerMapper.class);
        ContactMapper contactMapper = mock(ContactMapper.class);
        String csv = "客户编号,客户名称,联系人姓名,手机号,邮箱,职务,部门,备注\n"
                + "CUST-001,,李四,13800000002,new@example.com,采购经理,采购部,新联系人\n"
                + ",未来科技,张三,13800000001,dup@example.com,CEO,管理层,重复联系人\n";
        when(previewService.previewCsv(88L, "contact", map("content", csv))).thenReturn(basePreview(2, 2, 0));
        Customer customer = new Customer(501L, 88L, "CUST-001", "未来科技", 10L, null, null);
        when(customerMapper.selectList(any(QueryWrapper.class))).thenReturn(Collections.singletonList(customer));
        when(contactMapper.selectList(any(QueryWrapper.class))).thenReturn(Collections.singletonList(
                new Contact(701L, 88L, 501L, "张三", "CEO", "13800000001", "dup@example.com", true)
        ));
        TenantContactImportService service = new TenantContactImportService(provider(previewService),
                provider(customerMapper), provider(contactMapper));

        Map<String, Object> result = service.importContacts(88L, 10L, "tenant_admin", map("content", csv));

        assertEquals(true, result.get("imported"));
        assertEquals(1, result.get("createdCount"));
        assertEquals(1, result.get("skippedDuplicateCount"));
        assertEquals(0, result.get("errorRows"));
        ArgumentCaptor<Contact> contactCaptor = ArgumentCaptor.forClass(Contact.class);
        verify(contactMapper).insert(contactCaptor.capture());
        Contact created = contactCaptor.getValue();
        assertEquals(88L, created.getTenantId());
        assertEquals(501L, created.getCustomerId());
        assertEquals("李四", created.getName());
        assertEquals("采购经理", created.getTitle());
        assertEquals("13800000002", created.getPhone());
        assertEquals("new@example.com", created.getEmail());
        assertEquals("采购部", created.getDepartment());
        assertEquals("新联系人", created.getRemark());
    }

    /**
     * 验证客户不存在时正式导入不会自动创建客户或联系人。
     */
    @Test
    void shouldNotCreateCustomerWhenContactImportCannotLinkCustomer() {
        TenantImportPreviewService previewService = mock(TenantImportPreviewService.class);
        CustomerMapper customerMapper = mock(CustomerMapper.class);
        ContactMapper contactMapper = mock(ContactMapper.class);
        String csv = "客户编号,联系人姓名,手机号,邮箱\nNO-SUCH,钱七,13800000005,qian@example.com\n";
        when(previewService.previewCsv(88L, "contact", map("content", csv))).thenReturn(basePreview(1, 1, 0));
        when(customerMapper.selectList(any(QueryWrapper.class))).thenReturn(Collections.emptyList());
        when(contactMapper.selectList(any(QueryWrapper.class))).thenReturn(Collections.emptyList());
        TenantContactImportService service = new TenantContactImportService(provider(previewService),
                provider(customerMapper), provider(contactMapper));

        Map<String, Object> result = service.importContacts(88L, 10L, "tenant_admin", map("content", csv));

        assertEquals(0, result.get("createdCount"));
        assertEquals(1, result.get("errorRows"));
        verify(contactMapper, never()).insert(any(Contact.class));
        verify(customerMapper, never()).insert(any(Customer.class));
    }

    private Map<String, Object> basePreview(int totalRows, int validRows, int errorRows) {
        return map("imported", false, "summary", map(
                "totalRows", totalRows,
                "validRows", validRows,
                "errorRows", errorRows,
                "skippedRows", 0,
                "recognizedFields", Arrays.asList("customerNo", "customerName", "name", "phone",
                        "email", "title", "department", "remark"),
                "headerErrors", Collections.emptyList(),
                "rowErrors", Collections.emptyList()
        ));
    }

    @SuppressWarnings("unchecked")
    private <T> ObjectProvider<T> provider(T value) {
        ObjectProvider<T> provider = mock(ObjectProvider.class);
        when(provider.getIfAvailable()).thenReturn(value);
        return provider;
    }

    private Map<String, Object> map(Object... values) {
        Map<String, Object> data = new LinkedHashMap<>();
        for (int i = 0; i < values.length; i += 2) {
            data.put(String.valueOf(values[i]), values[i + 1]);
        }
        return data;
    }
}
