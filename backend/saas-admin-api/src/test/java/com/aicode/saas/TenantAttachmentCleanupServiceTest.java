package com.aicode.saas;

import com.aicode.saas.module.crm.mapper.AttachmentMapper;
import com.aicode.saas.module.crm.model.Attachment;
import com.aicode.saas.service.TenantAttachmentCleanupService;
import com.aicode.saas.service.TenantFileStorageService;
import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import org.junit.jupiter.api.Test;

import java.time.LocalDateTime;
import java.util.Arrays;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * 租户附件清理服务测试，验证只清理超过保留期的软删除物理文件。
 */
class TenantAttachmentCleanupServiceTest {

    /**
     * 验证清理服务只删除已软删除且超过保留期的文件。
     */
    @Test
    void shouldCleanOnlyExpiredSoftDeletedAttachments() {
        AttachmentMapper attachmentMapper = mock(AttachmentMapper.class);
        TenantFileStorageService storageService = mock(TenantFileStorageService.class);
        Attachment expired = new Attachment(7001L, 88L, "customer", 501L, 501L,
                "合同.pdf", "application/pdf", 5L, "tenant/88/customer/501/a.pdf", 10L);
        expired.markDeletedForTest(LocalDateTime.now().minusDays(40));
        Attachment recent = new Attachment(7002L, 88L, "customer", 501L, 501L,
                "近期待删.pdf", "application/pdf", 5L, "tenant/88/customer/501/b.pdf", 10L);
        recent.markDeletedForTest(LocalDateTime.now().minusDays(2));
        when(attachmentMapper.selectList(any(QueryWrapper.class))).thenReturn(Arrays.asList(expired, recent));
        TenantAttachmentCleanupService service = new TenantAttachmentCleanupService(provider(attachmentMapper), storageService);

        Map<String, Object> result = service.cleanupExpiredDeletedFiles(88L, 30, LocalDateTime.now());

        assertEquals(1, result.get("cleanedCount"));
        verify(storageService).delete("tenant/88/customer/501/a.pdf");
        verify(storageService, never()).delete("tenant/88/customer/501/b.pdf");
    }

    @SuppressWarnings("unchecked")
    private <T> org.springframework.beans.factory.ObjectProvider<T> provider(T value) {
        org.springframework.beans.factory.ObjectProvider<T> provider = mock(org.springframework.beans.factory.ObjectProvider.class);
        when(provider.getIfAvailable()).thenReturn(value);
        return provider;
    }
}
