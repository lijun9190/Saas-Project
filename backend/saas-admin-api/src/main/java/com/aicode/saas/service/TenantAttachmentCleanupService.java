package com.aicode.saas.service;

import com.aicode.saas.module.crm.mapper.AttachmentMapper;
import com.aicode.saas.module.crm.model.Attachment;
import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;

import java.time.LocalDateTime;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * 租户附件清理服务，负责在保留期后受控删除已软删除附件的物理文件。
 */
@Service
public class TenantAttachmentCleanupService {
    private final ObjectProvider<AttachmentMapper> attachmentMapperProvider;
    private final TenantFileStorageService fileStorageService;

    /**
     * 注入附件元数据和存储服务，物理删除仍通过存储抽象执行路径边界校验。
     */
    @Autowired
    public TenantAttachmentCleanupService(ObjectProvider<AttachmentMapper> attachmentMapperProvider,
                                          TenantFileStorageService fileStorageService) {
        this.attachmentMapperProvider = attachmentMapperProvider;
        this.fileStorageService = fileStorageService;
    }

    /**
     * 清理当前租户超过保留期的软删除附件，未过保留期的文件不触碰。
     */
    public Map<String, Object> cleanupExpiredDeletedFiles(Long tenantId, int retentionDays, LocalDateTime now) {
        LocalDateTime threshold = (now == null ? LocalDateTime.now() : now).minusDays(Math.max(0, retentionDays));
        List<Attachment> attachments = requireAttachmentMapper().selectList(new QueryWrapper<Attachment>()
                .eq("tenant_id", tenantId)
                .eq("deleted", true)
                .le("deleted_at", threshold));
        int cleanedCount = 0;
        if (attachments != null) {
            for (Attachment attachment : attachments) {
                if (shouldClean(attachment, tenantId, threshold)) {
                    fileStorageService.delete(attachment.getStorageKey());
                    cleanedCount++;
                }
            }
        }
        return row("tenantId", tenantId, "cleanedCount", cleanedCount);
    }

    /**
     * 二次确认附件属于当前租户且删除时间已超过保留期。
     */
    private boolean shouldClean(Attachment attachment, Long tenantId, LocalDateTime threshold) {
        return attachment != null
                && tenantId.equals(attachment.getTenantId())
                && Boolean.TRUE.equals(attachment.getDeleted())
                && attachment.getDeletedAt() != null
                && !attachment.getDeletedAt().isAfter(threshold);
    }

    private AttachmentMapper requireAttachmentMapper() {
        AttachmentMapper mapper = attachmentMapperProvider == null ? null : attachmentMapperProvider.getIfAvailable();
        if (mapper == null) {
            throw new IllegalStateException("附件组件不可用");
        }
        return mapper;
    }

    private Map<String, Object> row(Object... values) {
        Map<String, Object> data = new LinkedHashMap<>();
        for (int i = 0; i < values.length; i += 2) {
            data.put(String.valueOf(values[i]), values[i + 1]);
        }
        return data;
    }
}
