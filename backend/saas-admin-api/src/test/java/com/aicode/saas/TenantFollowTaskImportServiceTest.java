package com.aicode.saas;

import com.aicode.saas.module.crm.mapper.ContactMapper;
import com.aicode.saas.module.crm.mapper.CustomerMapper;
import com.aicode.saas.module.crm.mapper.FollowTaskMapper;
import com.aicode.saas.module.crm.model.Contact;
import com.aicode.saas.module.crm.model.Customer;
import com.aicode.saas.module.crm.model.FollowTask;
import com.aicode.saas.module.system.mapper.UserAccountMapper;
import com.aicode.saas.module.system.model.UserAccount;
import com.aicode.saas.module.tenant.mapper.TenantMemberMapper;
import com.aicode.saas.module.tenant.model.TenantMember;
import com.aicode.saas.service.TenantFollowTaskImportService;
import com.aicode.saas.service.TenantImportPreviewService;
import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.beans.factory.ObjectProvider;

import java.time.LocalDateTime;
import java.util.Arrays;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * 租户跟进记录导入服务测试，验证历史跟进记录按客户或联系人关联并保存为已完成历史任务。
 */
class TenantFollowTaskImportServiceTest {

    /**
     * 验证正式导入将跟进记录关联到客户，联系人只做归属校验，不创建新的当前待办。
     */
    @Test
    void shouldImportFollowRecordAsCompletedHistoricalTask() {
        TenantImportPreviewService previewService = mock(TenantImportPreviewService.class);
        CustomerMapper customerMapper = mock(CustomerMapper.class);
        ContactMapper contactMapper = mock(ContactMapper.class);
        FollowTaskMapper followTaskMapper = mock(FollowTaskMapper.class);
        TenantMemberMapper memberMapper = mock(TenantMemberMapper.class);
        UserAccountMapper userAccountMapper = mock(UserAccountMapper.class);
        String csv = "客户名称,联系人姓名,跟进时间,跟进方式,跟进内容,下次跟进时间,负责人\n"
                + "未来科技,张三,2026-06-01 15:00:00,phone,电话确认采购计划,,20\n";
        when(previewService.previewCsv(88L, "follow_record", map("content", csv))).thenReturn(basePreview(1));
        Customer customer = new Customer(501L, 88L, "CUST-001", "未来科技", 20L, null, null);
        when(customerMapper.selectList(any(QueryWrapper.class))).thenReturn(Collections.singletonList(customer));
        when(contactMapper.selectList(any(QueryWrapper.class))).thenReturn(Collections.singletonList(
                new Contact(701L, 88L, 501L, "张三", "采购", "13800000001", "a@example.com", true)
        ));
        when(memberMapper.selectOne(any(QueryWrapper.class))).thenReturn(new TenantMember(1L, 88L, 20L, "member"));
        when(userAccountMapper.selectById(20L)).thenReturn(new UserAccount(20L, "销售A", "a@example.com", "hash"));
        TenantFollowTaskImportService service = new TenantFollowTaskImportService(provider(previewService),
                provider(customerMapper), provider(contactMapper), provider(followTaskMapper),
                provider(memberMapper), provider(userAccountMapper));

        Map<String, Object> result = service.importFollowRecords(88L, 10L, "tenant_admin", map("content", csv));

        assertEquals(1, result.get("createdCount"));
        ArgumentCaptor<FollowTask> taskCaptor = ArgumentCaptor.forClass(FollowTask.class);
        verify(followTaskMapper).insert(taskCaptor.capture());
        FollowTask task = taskCaptor.getValue();
        assertEquals("customer", task.getSourceType());
        assertEquals(501L, task.getSourceId());
        assertEquals("completed", task.getStatus());
        assertEquals(LocalDateTime.of(2026, 6, 1, 15, 0), task.getCompletedAt());
        assertEquals("phone：电话确认采购计划", task.getContent());
    }

    private Map<String, Object> basePreview(int totalRows) {
        return map("imported", false, "summary", map(
                "totalRows", totalRows, "validRows", totalRows, "errorRows", 0, "skippedRows", 0,
                "recognizedFields", Arrays.asList("customerName", "contactName", "followedAt", "followType",
                        "content", "nextFollowAt", "ownerUserId"),
                "headerErrors", Collections.emptyList(), "rowErrors", Collections.emptyList()));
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
