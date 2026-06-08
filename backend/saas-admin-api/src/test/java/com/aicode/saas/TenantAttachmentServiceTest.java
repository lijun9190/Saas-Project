package com.aicode.saas;

import com.aicode.saas.module.crm.mapper.AttachmentMapper;
import com.aicode.saas.module.crm.mapper.CustomerMapper;
import com.aicode.saas.module.crm.model.Attachment;
import com.aicode.saas.module.crm.model.Customer;
import com.aicode.saas.service.LocalFileStorageService;
import com.aicode.saas.service.StorageProperties;
import com.aicode.saas.service.TenantAttachmentService;
import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.mockito.ArgumentCaptor;
import org.springframework.beans.factory.ObjectProvider;

import java.nio.file.Path;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * 租户通用附件服务测试，验证附件元数据统一口径和路径脱敏。
 */
class TenantAttachmentServiceTest {
    @TempDir
    Path tempDir;

    /**
     * 验证客户附件写入通用表，返回值不暴露 storageKey 或本地绝对路径。
     */
    @Test
    void shouldUploadCustomerAttachmentWithUnifiedMetadataWithoutLeakingStorageKey() {
        CustomerMapper customerMapper = mock(CustomerMapper.class);
        AttachmentMapper attachmentMapper = mock(AttachmentMapper.class);
        when(customerMapper.selectOne(any(QueryWrapper.class)))
                .thenReturn(new Customer(501L, 88L, "未来客户", 10L, null, "陈总"));
        when(attachmentMapper.insert(any(Attachment.class))).thenAnswer(invocation -> {
            Attachment attachment = invocation.getArgument(0);
            attachment.assignIdForTest(7001L);
            return 1;
        });
        TenantAttachmentService service = newService(customerMapper, attachmentMapper);

        Map<String, Object> row = service.upload(88L, 10L, "member", "customer", 501L,
                map("fileName", "合同.pdf", "contentType", "application/pdf", "content", "hello"));

        assertEquals(7001L, row.get("id"));
        assertEquals("customer", row.get("objectType"));
        assertEquals(501L, row.get("objectId"));
        assertEquals("合同.pdf", row.get("fileName"));
        assertFalse(row.containsKey("storageKey"));
        assertFalse(String.valueOf(row).contains(tempDir.toString()));
        ArgumentCaptor<Attachment> captor = ArgumentCaptor.forClass(Attachment.class);
        verify(attachmentMapper).insert(captor.capture());
        assertTrue(captor.getValue().getStorageKey().startsWith("tenant/88/customer/501/"));
    }

    /**
     * 验证浏览器文件选择上传传入的字节数组会按原始二进制长度保存。
     */
    @Test
    void shouldUploadBrowserSelectedAttachmentBytesWithoutStringifyingContent() {
        CustomerMapper customerMapper = mock(CustomerMapper.class);
        AttachmentMapper attachmentMapper = mock(AttachmentMapper.class);
        when(customerMapper.selectOne(any(QueryWrapper.class)))
                .thenReturn(new Customer(501L, 88L, "未来客户", 10L, null, "陈总"));
        when(attachmentMapper.insert(any(Attachment.class))).thenAnswer(invocation -> {
            Attachment attachment = invocation.getArgument(0);
            attachment.assignIdForTest(7002L);
            return 1;
        });
        TenantAttachmentService service = newService(customerMapper, attachmentMapper);

        Map<String, Object> row = service.upload(88L, 10L, "member", "customer", 501L,
                map("fileName", "凭证.png", "contentType", "image/png", "content", Arrays.asList(0, 255, 65, 128)));

        assertEquals(4L, row.get("fileSize"));
        ArgumentCaptor<Attachment> captor = ArgumentCaptor.forClass(Attachment.class);
        verify(attachmentMapper).insert(captor.capture());
        assertEquals(4L, captor.getValue().getFileSize());
    }

    /**
     * 验证附件上传元数据保存服务端识别出的安全 MIME，而不是前端声明的 MIME。
     */
    @Test
    void shouldPersistServerDetectedContentTypeWhenDeclaredContentTypeIsSpoofed() {
        CustomerMapper customerMapper = mock(CustomerMapper.class);
        AttachmentMapper attachmentMapper = mock(AttachmentMapper.class);
        when(customerMapper.selectOne(any(QueryWrapper.class)))
                .thenReturn(new Customer(501L, 88L, "未来客户", 10L, null, "陈总"));
        when(attachmentMapper.insert(any(Attachment.class))).thenAnswer(invocation -> {
            Attachment attachment = invocation.getArgument(0);
            attachment.assignIdForTest(7003L);
            return 1;
        });
        TenantAttachmentService service = newService(customerMapper, attachmentMapper);

        Map<String, Object> row = service.upload(88L, 10L, "member", "customer", 501L,
                map("fileName", "凭证.png", "contentType", "application/pdf",
                        "content", Arrays.asList(0x89, 0x50, 0x4E, 0x47, 0x0D, 0x0A, 0x1A, 0x0A)));

        assertEquals("image/png", row.get("contentType"));
        ArgumentCaptor<Attachment> captor = ArgumentCaptor.forClass(Attachment.class);
        verify(attachmentMapper).insert(captor.capture());
        assertEquals("image/png", captor.getValue().getContentType());
    }

    /**
     * 验证附件列表只返回未删除元数据，且列表响应不包含本地存储键。
     */
    @Test
    void shouldListActiveAttachmentsWithoutStorageKey() {
        CustomerMapper customerMapper = mock(CustomerMapper.class);
        AttachmentMapper attachmentMapper = mock(AttachmentMapper.class);
        when(customerMapper.selectOne(any(QueryWrapper.class)))
                .thenReturn(new Customer(501L, 88L, "未来客户", 10L, null, "陈总"));
        when(attachmentMapper.selectList(any(QueryWrapper.class))).thenReturn(Collections.singletonList(
                new Attachment(7001L, 88L, "customer", 501L, 501L, "合同.pdf",
                        "application/pdf", 5L, "tenant/88/customer/501/2026/06/a-合同.pdf", 10L)));
        TenantAttachmentService service = newService(customerMapper, attachmentMapper);

        List<Map<String, Object>> rows = service.attachments(88L, 10L, "member", "customer", 501L);

        assertEquals(1, rows.size());
        assertEquals("合同.pdf", rows.get(0).get("fileName"));
        assertFalse(rows.get(0).containsKey("storageKey"));
    }

    /**
     * 创建带本地存储 provider 的通用附件服务。
     */
    private TenantAttachmentService newService(CustomerMapper customerMapper, AttachmentMapper attachmentMapper) {
        StorageProperties properties = new StorageProperties();
        properties.setRootPath(tempDir.toString());
        return new TenantAttachmentService(provider(attachmentMapper), provider(customerMapper), missingProvider(),
                missingProvider(), missingProvider(), new LocalFileStorageService(properties));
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
