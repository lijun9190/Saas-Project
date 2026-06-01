package com.aicode.saas;

import com.aicode.saas.module.crm.mapper.AttachmentMapper;
import com.aicode.saas.module.crm.mapper.CustomerMapper;
import com.aicode.saas.module.crm.mapper.VisitPlanMapper;
import com.aicode.saas.module.crm.model.Attachment;
import com.aicode.saas.module.crm.model.Customer;
import com.aicode.saas.module.crm.model.VisitPlan;
import com.aicode.saas.service.LocalFileStorageService;
import com.aicode.saas.service.StorageProperties;
import com.aicode.saas.service.TenantAttachmentService;
import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.beans.factory.ObjectProvider;

import java.nio.file.Path;
import java.time.LocalDateTime;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

/**
 * 租户拜访附件服务测试，验证签到和结果资料都通过真实附件元数据承载。
 */
class TenantVisitAttachmentServiceTest {
    @TempDir
    Path tempDir;

    /**
     * 验证拜访签到附件使用拜访计划和客户范围校验。
     */
    @Test
    void shouldUploadVisitCheckinAttachmentWithinVisitPlanScope() {
        CustomerMapper customerMapper = mock(CustomerMapper.class);
        VisitPlanMapper visitPlanMapper = mock(VisitPlanMapper.class);
        AttachmentMapper attachmentMapper = mock(AttachmentMapper.class);
        when(visitPlanMapper.selectOne(any(QueryWrapper.class))).thenReturn(new VisitPlan(301L, 88L, 501L,
                null, 10L, LocalDateTime.now(), "拜访", "checked_in", 10L));
        when(customerMapper.selectOne(any(QueryWrapper.class))).thenReturn(new Customer(501L, 88L, "未来客户", 10L, null, "陈总"));
        when(attachmentMapper.insert(any(Attachment.class))).thenAnswer(invocation -> {
            Attachment attachment = invocation.getArgument(0);
            attachment.assignIdForTest(8003L);
            return 1;
        });
        TenantAttachmentService service = newService(attachmentMapper, customerMapper, visitPlanMapper);

        Map<String, Object> row = service.upload(88L, 10L, "member", "visit_checkin", 301L,
                map("fileName", "签到照片.png", "contentType", "image/png", "content", "ok"));

        assertEquals("visit_checkin", row.get("objectType"));
        assertEquals(301L, row.get("objectId"));
        assertEquals(501L, row.get("customerId"));
    }

    private TenantAttachmentService newService(AttachmentMapper a, CustomerMapper c, VisitPlanMapper v) {
        StorageProperties properties = new StorageProperties();
        properties.setRootPath(tempDir.toString());
        return new TenantAttachmentService(provider(a), provider(c), missingProvider(), missingProvider(), provider(v),
                new LocalFileStorageService(properties));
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
