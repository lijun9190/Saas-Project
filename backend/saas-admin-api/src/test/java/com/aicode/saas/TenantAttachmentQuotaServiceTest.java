package com.aicode.saas;

import com.aicode.saas.module.crm.mapper.AttachmentMapper;
import com.aicode.saas.module.crm.model.Attachment;
import com.aicode.saas.service.StorageProperties;
import com.aicode.saas.service.TenantAttachmentQuotaService;
import com.aicode.saas.service.TenantBusinessRuleConfigService;
import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import org.junit.jupiter.api.Test;

import java.util.Arrays;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

/**
 * 租户附件容量服务测试，验证容量统计只基于未删除附件元数据。
 */
class TenantAttachmentQuotaServiceTest {

    /**
     * 验证租户容量按未删除附件元数据汇总，超限上传会被拒绝。
     */
    @Test
    void shouldRejectUploadWhenTenantQuotaExceededByMetadataUsage() {
        AttachmentMapper attachmentMapper = mock(AttachmentMapper.class);
        StorageProperties properties = new StorageProperties();
        properties.setTenantQuotaBytes(10L);
        when(attachmentMapper.selectList(any(QueryWrapper.class))).thenReturn(Arrays.asList(
                new Attachment(7001L, 88L, "customer", 501L, 501L,
                        "a.pdf", "application/pdf", 6L, "tenant/88/customer/501/a.pdf", 10L),
                new Attachment(7002L, 88L, "customer", 501L, 501L,
                        "b.pdf", "application/pdf", 3L, "tenant/88/customer/501/b.pdf", 10L)
        ));
        TenantAttachmentQuotaService service = new TenantAttachmentQuotaService(provider(attachmentMapper), properties);

        IllegalArgumentException exception = assertThrows(IllegalArgumentException.class,
                () -> service.assertTenantQuotaAvailable(88L, 2L));

        assertEquals("租户附件容量已超限", exception.getMessage());
    }

    /**
     * 验证单文件大小限制来自租户业务规则，超出限制时不再继续计算容量占用。
     */
    @Test
    void shouldRejectUploadWhenSingleFileExceedsTenantBusinessRule() {
        AttachmentMapper attachmentMapper = mock(AttachmentMapper.class);
        StorageProperties properties = new StorageProperties();
        TenantBusinessRuleConfigService ruleConfigService = mock(TenantBusinessRuleConfigService.class);
        when(ruleConfigService.intValue(88L, "single_file_limit_mb")).thenReturn(1);
        TenantAttachmentQuotaService service = new TenantAttachmentQuotaService(provider(attachmentMapper), properties);
        service.setTenantBusinessRuleConfigService(ruleConfigService);

        IllegalArgumentException exception = assertThrows(IllegalArgumentException.class,
                () -> service.assertTenantQuotaAvailable(88L, 2L * 1024L * 1024L));

        assertEquals("单文件大小超过租户规则限制", exception.getMessage());
    }

    /**
     * 验证附件容量摘要只使用附件元数据，返回字节和 MB 两种口径供套餐用量统一展示。
     */
    @Test
    void shouldBuildAttachmentUsageSummaryFromMetadataOnly() {
        AttachmentMapper attachmentMapper = mock(AttachmentMapper.class);
        StorageProperties properties = new StorageProperties();
        properties.setTenantQuotaBytes(10L * 1024L * 1024L);
        Attachment deleted = new Attachment(7003L, 88L, "customer", 501L, 501L,
                "deleted.pdf", "application/pdf", 5L * 1024L * 1024L,
                "tenant/88/customer/501/deleted.pdf", 10L);
        deleted.markDeletedForTest(java.time.LocalDateTime.now());
        when(attachmentMapper.selectList(any(QueryWrapper.class))).thenReturn(Arrays.asList(
                new Attachment(7001L, 88L, "customer", 501L, 501L,
                        "a.pdf", "application/pdf", 1024L * 1024L,
                        "tenant/88/customer/501/a.pdf", 10L),
                new Attachment(7002L, 99L, "customer", 501L, 501L,
                        "other.pdf", "application/pdf", 9L * 1024L * 1024L,
                        "tenant/99/customer/501/other.pdf", 10L),
                deleted
        ));
        TenantAttachmentQuotaService service = new TenantAttachmentQuotaService(provider(attachmentMapper), properties);

        Map<String, Object> summary = service.usageSummary(88L);

        assertEquals(88L, summary.get("tenantId"));
        assertEquals(1024L * 1024L, summary.get("usedBytes"));
        assertEquals(10L * 1024L * 1024L, summary.get("limitBytes"));
        assertEquals(1L, summary.get("usedMb"));
        assertEquals(10L, summary.get("limitMb"));
        assertEquals("crm_attachment.file_size", summary.get("usageSource"));
    }

    @SuppressWarnings("unchecked")
    private <T> org.springframework.beans.factory.ObjectProvider<T> provider(T value) {
        org.springframework.beans.factory.ObjectProvider<T> provider = mock(org.springframework.beans.factory.ObjectProvider.class);
        when(provider.getIfAvailable()).thenReturn(value);
        return provider;
    }
}
