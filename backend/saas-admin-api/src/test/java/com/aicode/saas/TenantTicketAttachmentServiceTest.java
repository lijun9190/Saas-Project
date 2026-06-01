package com.aicode.saas;

import com.aicode.saas.module.crm.mapper.AttachmentMapper;
import com.aicode.saas.module.crm.mapper.CustomerMapper;
import com.aicode.saas.module.crm.mapper.TicketMapper;
import com.aicode.saas.module.crm.model.Attachment;
import com.aicode.saas.module.crm.model.Customer;
import com.aicode.saas.module.crm.model.Ticket;
import com.aicode.saas.service.LocalFileStorageService;
import com.aicode.saas.service.StorageProperties;
import com.aicode.saas.service.TenantAttachmentService;
import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.beans.factory.ObjectProvider;

import java.nio.file.Path;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

/**
 * 租户工单附件服务测试，验证工单状态变化不影响附件留存。
 */
class TenantTicketAttachmentServiceTest {
    @TempDir
    Path tempDir;

    /**
     * 验证工单附件上传时使用工单所属客户做权限范围。
     */
    @Test
    void shouldUploadTicketAttachmentWithinTicketCustomerScope() {
        CustomerMapper customerMapper = mock(CustomerMapper.class);
        TicketMapper ticketMapper = mock(TicketMapper.class);
        AttachmentMapper attachmentMapper = mock(AttachmentMapper.class);
        when(ticketMapper.selectOne(any(QueryWrapper.class))).thenReturn(new Ticket(601L, 88L, 501L,
                null, "问题截图", "bug", "high", "closed", 10L, null, "manual", 10L));
        when(customerMapper.selectOne(any(QueryWrapper.class))).thenReturn(new Customer(501L, 88L, "未来客户", 10L, null, "陈总"));
        when(attachmentMapper.insert(any(Attachment.class))).thenAnswer(invocation -> {
            Attachment attachment = invocation.getArgument(0);
            attachment.assignIdForTest(8002L);
            return 1;
        });
        TenantAttachmentService service = newService(attachmentMapper, customerMapper, ticketMapper);

        Map<String, Object> row = service.upload(88L, 10L, "member", "ticket", 601L,
                map("fileName", "关闭证明.png", "contentType", "image/png", "content", "ok"));

        assertEquals("ticket", row.get("objectType"));
        assertEquals(601L, row.get("objectId"));
        assertEquals(501L, row.get("customerId"));
    }

    private TenantAttachmentService newService(AttachmentMapper a, CustomerMapper c, TicketMapper t) {
        StorageProperties properties = new StorageProperties();
        properties.setRootPath(tempDir.toString());
        return new TenantAttachmentService(provider(a), provider(c), missingProvider(), provider(t), missingProvider(),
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
