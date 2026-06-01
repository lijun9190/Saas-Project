package com.aicode.saas;

import com.aicode.saas.module.audit.mapper.AuditLogMapper;
import com.aicode.saas.module.audit.model.AuditLog;
import com.aicode.saas.module.crm.mapper.AttachmentMapper;
import com.aicode.saas.module.crm.mapper.CustomerMapper;
import com.aicode.saas.module.crm.model.Attachment;
import com.aicode.saas.module.crm.model.Customer;
import com.aicode.saas.service.LocalFileStorageService;
import com.aicode.saas.service.StorageProperties;
import com.aicode.saas.service.TenantAttachmentService;
import com.aicode.saas.service.TenantFileStorageService;
import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.mockito.ArgumentCaptor;
import org.springframework.beans.factory.ObjectProvider;

import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * 租户附件审计测试，验证上传、下载、删除和失败下载均会记录安全审计。
 */
class TenantAttachmentAuditServiceTest {
    @TempDir
    Path tempDir;

    /**
     * 验证上传审计不记录 storageKey 或本地绝对路径。
     */
    @Test
    void shouldAuditUploadWithoutStoragePath() {
        CustomerMapper customerMapper = mock(CustomerMapper.class);
        AttachmentMapper attachmentMapper = mock(AttachmentMapper.class);
        AuditLogMapper auditLogMapper = mock(AuditLogMapper.class);
        when(customerMapper.selectOne(any(QueryWrapper.class)))
                .thenReturn(new Customer(501L, 88L, "未来客户", 10L, null, "陈总"));
        when(attachmentMapper.insert(any(Attachment.class))).thenAnswer(invocation -> {
            Attachment attachment = invocation.getArgument(0);
            attachment.assignIdForTest(7001L);
            return 1;
        });
        TenantAttachmentService service = newService(attachmentMapper, customerMapper, auditLogMapper,
                new LocalFileStorageService(properties()));

        service.upload(88L, 10L, "member", "customer", 501L,
                map("fileName", "合同.pdf", "contentType", "application/pdf", "content", "hello"));

        ArgumentCaptor<AuditLog> captor = ArgumentCaptor.forClass(AuditLog.class);
        verify(auditLogMapper).insert(captor.capture());
        assertEquals("attachment.uploaded", captor.getValue().getAction());
        assertEquals("customer", captor.getValue().getObjectType());
        assertEquals(501L, captor.getValue().getObjectId());
        assertFalse(captor.getValue().getDetail().contains("storageKey"));
        assertFalse(captor.getValue().getDetail().contains(tempDir.toString()));
    }

    /**
     * 验证下载成功会记录普通风险审计。
     */
    @Test
    void shouldAuditSuccessfulDownload() {
        CustomerMapper customerMapper = mock(CustomerMapper.class);
        AttachmentMapper attachmentMapper = mock(AttachmentMapper.class);
        AuditLogMapper auditLogMapper = mock(AuditLogMapper.class);
        TenantFileStorageService storageService = mock(TenantFileStorageService.class);
        when(customerMapper.selectOne(any(QueryWrapper.class)))
                .thenReturn(new Customer(501L, 88L, "未来客户", 10L, null, "陈总"));
        when(attachmentMapper.selectOne(any(QueryWrapper.class))).thenReturn(new Attachment(7001L, 88L,
                "customer", 501L, 501L, "合同.pdf", "application/pdf", 5L,
                "tenant/88/customer/501/2026/06/a-合同.pdf", 10L));
        when(storageService.read(any())).thenReturn(new TenantFileStorageService.StoredFileContent(
                "hello".getBytes(StandardCharsets.UTF_8), null));
        TenantAttachmentService service = newService(attachmentMapper, customerMapper, auditLogMapper, storageService);

        service.download(88L, 10L, "member", "customer", 501L, 7001L);

        ArgumentCaptor<AuditLog> captor = ArgumentCaptor.forClass(AuditLog.class);
        verify(auditLogMapper).insert(captor.capture());
        assertEquals("attachment.downloaded", captor.getValue().getAction());
        assertEquals("normal", captor.getValue().getRiskLevel());
    }

    /**
     * 验证下载失败会按高风险审计记录。
     */
    @Test
    void shouldAuditFailedDownloadAsHighRisk() {
        CustomerMapper customerMapper = mock(CustomerMapper.class);
        AttachmentMapper attachmentMapper = mock(AttachmentMapper.class);
        AuditLogMapper auditLogMapper = mock(AuditLogMapper.class);
        TenantFileStorageService storageService = mock(TenantFileStorageService.class);
        when(customerMapper.selectOne(any(QueryWrapper.class)))
                .thenReturn(new Customer(501L, 88L, "未来客户", 10L, null, "陈总"));
        when(attachmentMapper.selectOne(any(QueryWrapper.class))).thenReturn(new Attachment(7001L, 88L,
                "customer", 501L, 501L, "合同.pdf", "application/pdf", 5L,
                "tenant/88/customer/501/2026/06/a-合同.pdf", 10L));
        when(storageService.read(any())).thenThrow(new IllegalArgumentException("文件不存在"));
        TenantAttachmentService service = newService(attachmentMapper, customerMapper, auditLogMapper, storageService);

        org.junit.jupiter.api.Assertions.assertThrows(IllegalArgumentException.class,
                () -> service.download(88L, 10L, "member", "customer", 501L, 7001L));

        ArgumentCaptor<AuditLog> captor = ArgumentCaptor.forClass(AuditLog.class);
        verify(auditLogMapper).insert(captor.capture());
        assertEquals("attachment.download_failed", captor.getValue().getAction());
        assertEquals("high", captor.getValue().getRiskLevel());
    }

    /**
     * 验证业务删除只软删除元数据并写入删除审计。
     */
    @Test
    void shouldAuditSoftDelete() {
        CustomerMapper customerMapper = mock(CustomerMapper.class);
        AttachmentMapper attachmentMapper = mock(AttachmentMapper.class);
        AuditLogMapper auditLogMapper = mock(AuditLogMapper.class);
        TenantFileStorageService storageService = mock(TenantFileStorageService.class);
        when(customerMapper.selectOne(any(QueryWrapper.class)))
                .thenReturn(new Customer(501L, 88L, "未来客户", 10L, null, "陈总"));
        when(attachmentMapper.selectOne(any(QueryWrapper.class))).thenReturn(new Attachment(7001L, 88L,
                "customer", 501L, 501L, "合同.pdf", "application/pdf", 5L,
                "tenant/88/customer/501/2026/06/a-合同.pdf", 10L));
        when(attachmentMapper.update(any(), any())).thenReturn(1);
        TenantAttachmentService service = newService(attachmentMapper, customerMapper, auditLogMapper, storageService);

        service.delete(88L, 10L, "member", "customer", 501L, 7001L);

        ArgumentCaptor<AuditLog> captor = ArgumentCaptor.forClass(AuditLog.class);
        verify(auditLogMapper).insert(captor.capture());
        assertEquals("attachment.deleted", captor.getValue().getAction());
        assertEquals("normal", captor.getValue().getRiskLevel());
        assertFalse(captor.getValue().getDetail().contains("tenant/88/customer"));
    }

    private TenantAttachmentService newService(AttachmentMapper attachmentMapper, CustomerMapper customerMapper,
                                               AuditLogMapper auditLogMapper, TenantFileStorageService storageService) {
        return new TenantAttachmentService(provider(attachmentMapper), provider(customerMapper), missingProvider(),
                missingProvider(), missingProvider(), storageService, provider(auditLogMapper), missingProvider());
    }

    private StorageProperties properties() {
        StorageProperties properties = new StorageProperties();
        properties.setRootPath(tempDir.toString());
        return properties;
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
