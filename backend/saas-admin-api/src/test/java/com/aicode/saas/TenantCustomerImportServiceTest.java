package com.aicode.saas;

import com.aicode.saas.module.crm.mapper.ContactMapper;
import com.aicode.saas.module.crm.mapper.CustomerMapper;
import com.aicode.saas.module.crm.model.Contact;
import com.aicode.saas.module.crm.model.Customer;
import com.aicode.saas.module.tenant.mapper.TenantMemberMapper;
import com.aicode.saas.module.tenant.model.TenantMember;
import com.aicode.saas.service.TenantCustomerImportService;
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
 * 租户客户导入服务测试，验证客户 CSV 预检去重、负责人校验和默认跳过重复导入。
 */
class TenantCustomerImportServiceTest {

    /**
     * 验证客户导入预检会叠加租户内客户名称、主联系人手机号/邮箱和负责人有效性错误，且不写客户表。
     */
    @Test
    @SuppressWarnings("unchecked")
    void shouldPreviewCustomerImportWithDuplicateAndOwnerErrorsWithoutWriting() {
        TenantImportPreviewService previewService = mock(TenantImportPreviewService.class);
        CustomerMapper customerMapper = mock(CustomerMapper.class);
        ContactMapper contactMapper = mock(ContactMapper.class);
        TenantMemberMapper memberMapper = mock(TenantMemberMapper.class);
        String csv = "客户名称,客户等级,客户来源,负责人,生命周期,手机号,邮箱,地址,备注\n"
                + "新客户,vip,manual,10,active,13800000001,new@example.com,上海,首批\n"
                + "已存在客户,high,manual,10,active,13800000002,name@example.com,北京,重名\n"
                + "电话重复,normal,manual,10,active,13900000001,phone@example.com,广州,电话重复\n"
                + "邮箱重复,normal,manual,10,active,13800000003,dup@example.com,深圳,邮箱重复\n"
                + "负责人异常,normal,manual,999,active,13800000004,owner@example.com,杭州,负责人无效\n";
        when(previewService.previewCsv(88L, "customer", map("content", csv))).thenReturn(basePreview(5, 5, 0));
        Customer existingByName = new Customer(501L, 88L, "已存在客户", 10L, null, "陈总");
        Customer existingByContact = new Customer(502L, 88L, "历史客户", 10L, null, "李总");
        when(customerMapper.selectList(any(QueryWrapper.class))).thenReturn(Arrays.asList(existingByName, existingByContact));
        when(contactMapper.selectList(any(QueryWrapper.class))).thenReturn(Arrays.asList(
                new Contact(701L, 88L, 502L, "李总", "CEO", "13900000001", "dup@example.com", true)
        ));
        when(memberMapper.selectOne(any(QueryWrapper.class))).thenAnswer(invocation -> {
            QueryWrapper<?> query = invocation.getArgument(0);
            return query.getParamNameValuePairs().containsValue(999L) ? null : new TenantMember(1L, 88L, 10L, "tenant_admin");
        });
        TenantCustomerImportService service = new TenantCustomerImportService(provider(previewService),
                provider(customerMapper), provider(contactMapper), provider(memberMapper), missingProvider());

        Map<String, Object> result = service.previewCustomers(88L, map("content", csv));
        Map<String, Object> summary = (Map<String, Object>) result.get("summary");
        List<Map<String, Object>> errors = (List<Map<String, Object>>) summary.get("rowErrors");

        assertEquals(false, result.get("imported"));
        assertEquals(5, summary.get("totalRows"));
        assertEquals(1, summary.get("validRows"));
        assertEquals(4, summary.get("errorRows"));
        assertEquals(3, summary.get("duplicateRows"));
        assertTrue(errors.stream().anyMatch(error -> Integer.valueOf(3).equals(error.get("lineNumber"))
                && String.valueOf(error.get("reason")).contains("重复客户")));
        assertTrue(errors.stream().anyMatch(error -> Integer.valueOf(4).equals(error.get("lineNumber"))
                && String.valueOf(error.get("reason")).contains("手机号重复")));
        assertTrue(errors.stream().anyMatch(error -> Integer.valueOf(5).equals(error.get("lineNumber"))
                && String.valueOf(error.get("reason")).contains("邮箱重复")));
        assertTrue(errors.stream().anyMatch(error -> Integer.valueOf(6).equals(error.get("lineNumber"))
                && String.valueOf(error.get("reason")).contains("负责人无效")));
        verify(customerMapper, never()).insert(any(Customer.class));
    }

    /**
     * 验证正式导入默认跳过重复客户，只创建当前租户内通过预检的客户记录。
     */
    @Test
    @SuppressWarnings("unchecked")
    void shouldImportOnlyValidNonDuplicateCustomersAndSkipDuplicatesByDefault() {
        TenantImportPreviewService previewService = mock(TenantImportPreviewService.class);
        CustomerMapper customerMapper = mock(CustomerMapper.class);
        ContactMapper contactMapper = mock(ContactMapper.class);
        TenantMemberMapper memberMapper = mock(TenantMemberMapper.class);
        String csv = "客户名称,客户等级,客户来源,负责人,生命周期,手机号,邮箱,地址,备注\n"
                + "新客户,vip,manual,10,active,13800000001,new@example.com,上海,首批\n"
                + "已存在客户,high,manual,10,active,13800000002,name@example.com,北京,重名\n";
        when(previewService.previewCsv(88L, "customer", map("content", csv))).thenReturn(basePreview(2, 2, 0));
        when(customerMapper.selectList(any(QueryWrapper.class)))
                .thenReturn(Collections.singletonList(new Customer(501L, 88L, "已存在客户", 10L, null, "陈总")));
        when(contactMapper.selectList(any(QueryWrapper.class))).thenReturn(Collections.emptyList());
        when(memberMapper.selectOne(any(QueryWrapper.class))).thenReturn(new TenantMember(1L, 88L, 10L, "tenant_admin"));
        TenantCustomerImportService service = new TenantCustomerImportService(provider(previewService),
                provider(customerMapper), provider(contactMapper), provider(memberMapper), missingProvider());

        Map<String, Object> result = service.importCustomers(88L, 10L, map("content", csv));

        assertEquals(88L, result.get("tenantId"));
        assertEquals(true, result.get("imported"));
        assertEquals(1, result.get("createdCount"));
        assertEquals(1, result.get("skippedDuplicateCount"));
        assertEquals(0, result.get("errorRows"));
        ArgumentCaptor<Customer> customerCaptor = ArgumentCaptor.forClass(Customer.class);
        verify(customerMapper).insert(customerCaptor.capture());
        Customer created = customerCaptor.getValue();
        assertEquals(88L, created.getTenantId());
        assertEquals("新客户", created.getName());
        assertEquals(10L, created.getOwnerUserId());
        assertEquals("vip", created.getPriority());
        assertEquals("manual", created.getSource());
        assertEquals("active", created.getLifecycleStage());
        assertEquals("上海", created.getAddress());
        assertTrue(created.getCustomerNo().startsWith("IMP-88-"));
    }

    /**
     * 验证正式导入解析层会消费可视化字段映射，自定义表头不能只停留在通用预检阶段。
     */
    @Test
    @SuppressWarnings("unchecked")
    void shouldImportCustomersWithVisualFieldMappingHeaders() {
        TenantImportPreviewService previewService = mock(TenantImportPreviewService.class);
        CustomerMapper customerMapper = mock(CustomerMapper.class);
        ContactMapper contactMapper = mock(ContactMapper.class);
        TenantMemberMapper memberMapper = mock(TenantMemberMapper.class);
        String csv = "客户列,等级列,来源列,负责人列,阶段列,地址列\n新客户,vip,manual,10,active,上海\n";
        Map<String, Object> fieldMapping = map("客户列", "name",
                "等级列", "customerLevel",
                "来源列", "source",
                "负责人列", "ownerUserId",
                "阶段列", "lifecycleStage",
                "地址列", "address");
        Map<String, Object> body = map("content", csv, "fieldMapping", fieldMapping);
        when(previewService.previewCsv(88L, "customer", body)).thenReturn(basePreview(1, 1, 0));
        when(customerMapper.selectList(any(QueryWrapper.class))).thenReturn(Collections.emptyList());
        when(contactMapper.selectList(any(QueryWrapper.class))).thenReturn(Collections.emptyList());
        when(memberMapper.selectOne(any(QueryWrapper.class))).thenReturn(new TenantMember(1L, 88L, 10L, "tenant_admin"));
        TenantCustomerImportService service = new TenantCustomerImportService(provider(previewService),
                provider(customerMapper), provider(contactMapper), provider(memberMapper), missingProvider());

        Map<String, Object> result = service.importCustomers(88L, 10L, body);

        assertEquals(1, result.get("createdCount"));
        ArgumentCaptor<Customer> customerCaptor = ArgumentCaptor.forClass(Customer.class);
        verify(customerMapper).insert(customerCaptor.capture());
        Customer created = customerCaptor.getValue();
        assertEquals("新客户", created.getName());
        assertEquals("vip", created.getPriority());
        assertEquals("manual", created.getSource());
        assertEquals("active", created.getLifecycleStage());
        assertEquals("上海", created.getAddress());
    }

    /**
     * 验证正式导入遇到非重复类错误时不写入脏客户，并返回行级错误摘要。
     */
    @Test
    void shouldNotImportRowsWithInvalidOwner() {
        TenantImportPreviewService previewService = mock(TenantImportPreviewService.class);
        CustomerMapper customerMapper = mock(CustomerMapper.class);
        ContactMapper contactMapper = mock(ContactMapper.class);
        TenantMemberMapper memberMapper = mock(TenantMemberMapper.class);
        String csv = "客户名称,客户等级,客户来源,负责人,生命周期,手机号,邮箱,地址,备注\n"
                + "负责人异常,normal,manual,999,active,13800000004,owner@example.com,杭州,负责人无效\n";
        when(previewService.previewCsv(88L, "customer", map("content", csv))).thenReturn(basePreview(1, 1, 0));
        when(customerMapper.selectList(any(QueryWrapper.class))).thenReturn(Collections.emptyList());
        when(contactMapper.selectList(any(QueryWrapper.class))).thenReturn(Collections.emptyList());
        when(memberMapper.selectOne(any(QueryWrapper.class))).thenReturn(null);
        TenantCustomerImportService service = new TenantCustomerImportService(provider(previewService),
                provider(customerMapper), provider(contactMapper), provider(memberMapper), missingProvider());

        Map<String, Object> result = service.importCustomers(88L, 10L, map("content", csv));

        assertEquals(0, result.get("createdCount"));
        assertEquals(0, result.get("skippedDuplicateCount"));
        assertEquals(1, result.get("errorRows"));
        verify(customerMapper, never()).insert(any(Customer.class));
    }

    private Map<String, Object> basePreview(int totalRows, int validRows, int errorRows) {
        return map("imported", false, "summary", map(
                "totalRows", totalRows,
                "validRows", validRows,
                "errorRows", errorRows,
                "skippedRows", 0,
                "recognizedFields", Arrays.asList("name", "customerLevel", "source", "ownerUserId",
                        "lifecycleStage", "phone", "email", "address", "remark"),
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

    @SuppressWarnings("unchecked")
    private <T> ObjectProvider<T> missingProvider() {
        ObjectProvider<T> provider = mock(ObjectProvider.class);
        when(provider.getIfAvailable()).thenReturn(null);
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
