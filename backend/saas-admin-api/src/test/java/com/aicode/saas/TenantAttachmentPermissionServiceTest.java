package com.aicode.saas;

import com.aicode.saas.module.crm.mapper.AttachmentMapper;
import com.aicode.saas.module.crm.mapper.CustomerMapper;
import com.aicode.saas.module.crm.model.Attachment;
import com.aicode.saas.module.crm.model.Customer;
import com.aicode.saas.service.TenantAttachmentService;
import com.aicode.saas.service.TenantDataScopeService;
import com.aicode.saas.service.TenantFileStorageService;
import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import com.baomidou.mybatisplus.core.conditions.update.UpdateWrapper;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.ObjectProvider;

import java.nio.charset.StandardCharsets;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * 租户附件下载鉴权测试，验证下载前必须完成对象范围校验。
 */
class TenantAttachmentPermissionServiceTest {

    /**
     * 验证有权用户下载附件时只使用服务端保存的 storageKey 读取文件。
     */
    @Test
    void shouldDownloadAttachmentAfterObjectScopeCheck() {
        CustomerMapper customerMapper = mock(CustomerMapper.class);
        AttachmentMapper attachmentMapper = mock(AttachmentMapper.class);
        TenantFileStorageService storageService = mock(TenantFileStorageService.class);
        when(customerMapper.selectOne(any(QueryWrapper.class)))
                .thenReturn(new Customer(501L, 88L, "未来客户", 10L, null, "陈总"));
        when(attachmentMapper.selectOne(any(QueryWrapper.class))).thenReturn(new Attachment(7001L, 88L,
                "customer", 501L, 501L, "合同.pdf", "application/pdf", 5L,
                "tenant/88/customer/501/2026/06/a-合同.pdf", 10L));
        when(storageService.read("tenant/88/customer/501/2026/06/a-合同.pdf"))
                .thenReturn(new TenantFileStorageService.StoredFileContent("hello".getBytes(StandardCharsets.UTF_8), null));
        TenantAttachmentService service = newService(attachmentMapper, customerMapper, storageService);

        Map<String, Object> row = service.download(88L, 10L, "member", "customer", 501L, 7001L);

        assertEquals("合同.pdf", row.get("fileName"));
        assertArrayEquals("hello".getBytes(StandardCharsets.UTF_8), (byte[]) row.get("bytes"));
        verify(storageService).read("tenant/88/customer/501/2026/06/a-合同.pdf");
    }

    /**
     * 验证普通成员越权下载时不会读取物理文件。
     */
    @Test
    void shouldRejectUnauthorizedDownloadBeforeReadingFile() {
        CustomerMapper customerMapper = mock(CustomerMapper.class);
        AttachmentMapper attachmentMapper = mock(AttachmentMapper.class);
        TenantFileStorageService storageService = mock(TenantFileStorageService.class);
        when(customerMapper.selectOne(any(QueryWrapper.class))).thenReturn(null);
        TenantAttachmentService service = newService(attachmentMapper, customerMapper, storageService);

        IllegalArgumentException exception = assertThrows(IllegalArgumentException.class,
                () -> service.download(88L, 10L, "member", "customer", 501L, 7001L));

        assertEquals("客户不存在或不属于当前企业", exception.getMessage());
        verify(storageService, never()).read(any());
    }

    /**
     * 验证已软删除附件下载返回稳定业务错误。
     */
    @Test
    void shouldRejectDeletedAttachmentDownloadWithStableMessage() {
        CustomerMapper customerMapper = mock(CustomerMapper.class);
        AttachmentMapper attachmentMapper = mock(AttachmentMapper.class);
        TenantFileStorageService storageService = mock(TenantFileStorageService.class);
        when(customerMapper.selectOne(any(QueryWrapper.class)))
                .thenReturn(new Customer(501L, 88L, "未来客户", 10L, null, "陈总"));
        when(attachmentMapper.selectOne(any(QueryWrapper.class))).thenReturn(null);
        TenantAttachmentService service = newService(attachmentMapper, customerMapper, storageService);

        IllegalArgumentException exception = assertThrows(IllegalArgumentException.class,
                () -> service.download(88L, 10L, "member", "customer", 501L, 7001L));

        assertEquals("附件不存在或不属于当前对象", exception.getMessage());
        verify(storageService, never()).read(any());
    }

    /**
     * 验证协作人可下载被共享客户资料，附件服务不再只依赖负责人字段判断。
     */
    @Test
    void shouldAllowSharedCustomerAttachmentDownload() {
        CustomerMapper customerMapper = mock(CustomerMapper.class);
        AttachmentMapper attachmentMapper = mock(AttachmentMapper.class);
        TenantFileStorageService storageService = mock(TenantFileStorageService.class);
        TenantDataScopeService dataScopeService = mock(TenantDataScopeService.class);
        when(customerMapper.selectOne(any(QueryWrapper.class)))
                .thenReturn(new Customer(501L, 88L, "未来客户", 30L, null, "陈总"));
        when(dataScopeService.canReadObject(88L, 10L, "member", "customer", 501L, 30L)).thenReturn(true);
        when(attachmentMapper.selectOne(any(QueryWrapper.class))).thenReturn(new Attachment(7001L, 88L,
                "customer", 501L, 501L, "合同.pdf", "application/pdf", 5L,
                "tenant/88/customer/501/2026/06/a-合同.pdf", 30L));
        when(storageService.read("tenant/88/customer/501/2026/06/a-合同.pdf"))
                .thenReturn(new TenantFileStorageService.StoredFileContent("hello".getBytes(StandardCharsets.UTF_8), null));
        TenantAttachmentService service = newService(attachmentMapper, customerMapper, storageService);
        service.setTenantDataScopeServiceProvider(provider(dataScopeService));

        Map<String, Object> row = service.download(88L, 10L, "member", "customer", 501L, 7001L);

        assertEquals("合同.pdf", row.get("fileName"));
        verify(storageService).read("tenant/88/customer/501/2026/06/a-合同.pdf");
    }

    /**
     * 验证具备入口权限的管理员仍可在合法对象范围内软删除附件。
     */
    @Test
    void shouldAllowAdminToDeleteAttachmentWithinObjectScope() {
        CustomerMapper customerMapper = mock(CustomerMapper.class);
        AttachmentMapper attachmentMapper = mock(AttachmentMapper.class);
        when(customerMapper.selectOne(any(QueryWrapper.class)))
                .thenReturn(new Customer(501L, 88L, "未来客户", 30L, null, "陈总"));
        when(attachmentMapper.selectOne(any(QueryWrapper.class))).thenReturn(new Attachment(7001L, 88L,
                "customer", 501L, 501L, "合同.pdf", "application/pdf", 5L,
                "tenant/88/customer/501/2026/06/a-合同.pdf", 30L));
        when(attachmentMapper.update(any(), any(UpdateWrapper.class))).thenReturn(1);
        TenantAttachmentService service = newService(attachmentMapper, customerMapper,
                mock(TenantFileStorageService.class));

        Map<String, Object> row = service.delete(88L, 10L, "tenant_admin", "customer", 501L, 7001L);

        assertEquals(true, row.get("deleted"));
        verify(attachmentMapper).update(any(), any(UpdateWrapper.class));
    }

    /**
     * 验证即使入口具备专用删除权限，跨对象数据范围也必须在服务层拒绝。
     */
    @Test
    void shouldRejectAttachmentDeleteOutsideObjectDataScope() {
        CustomerMapper customerMapper = mock(CustomerMapper.class);
        AttachmentMapper attachmentMapper = mock(AttachmentMapper.class);
        TenantDataScopeService dataScopeService = mock(TenantDataScopeService.class);
        when(customerMapper.selectOne(any(QueryWrapper.class)))
                .thenReturn(new Customer(501L, 88L, "未来客户", 30L, null, "陈总"));
        when(dataScopeService.canReadObject(88L, 10L, "member", "customer", 501L, 30L)).thenReturn(false);
        TenantAttachmentService service = newService(attachmentMapper, customerMapper,
                mock(TenantFileStorageService.class));
        service.setTenantDataScopeServiceProvider(provider(dataScopeService));

        IllegalArgumentException exception = assertThrows(IllegalArgumentException.class,
                () -> service.delete(88L, 10L, "member", "customer", 501L, 7001L));

        assertEquals("客户不存在或不属于当前企业", exception.getMessage());
        verify(attachmentMapper, never()).update(any(), any(UpdateWrapper.class));
    }

    private TenantAttachmentService newService(AttachmentMapper attachmentMapper, CustomerMapper customerMapper,
                                               TenantFileStorageService storageService) {
        return new TenantAttachmentService(provider(attachmentMapper), provider(customerMapper),
                missingProvider(), missingProvider(), missingProvider(), storageService);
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
}
