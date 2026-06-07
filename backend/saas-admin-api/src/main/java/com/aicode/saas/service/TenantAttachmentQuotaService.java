package com.aicode.saas.service;

import com.aicode.saas.module.crm.mapper.AttachmentMapper;
import com.aicode.saas.module.crm.model.Attachment;
import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;

import java.util.List;

/**
 * 租户附件容量服务，基于未删除附件元数据统计容量占用。
 */
@Service
public class TenantAttachmentQuotaService {
    private final ObjectProvider<AttachmentMapper> attachmentMapperProvider;
    private final StorageProperties storageProperties;
    private TenantBusinessRuleConfigService tenantBusinessRuleConfigService;

    /**
     * 注入附件元数据和存储配置，容量统计不读取真实文件内容。
     */
    @Autowired
    public TenantAttachmentQuotaService(ObjectProvider<AttachmentMapper> attachmentMapperProvider,
                                        StorageProperties storageProperties) {
        this.attachmentMapperProvider = attachmentMapperProvider;
        this.storageProperties = storageProperties;
    }

    /**
     * 注入租户业务规则服务，用于单文件大小限制的租户级覆盖。
     */
    @Autowired(required = false)
    public void setTenantBusinessRuleConfigService(TenantBusinessRuleConfigService tenantBusinessRuleConfigService) {
        this.tenantBusinessRuleConfigService = tenantBusinessRuleConfigService;
    }

    /**
     * 校验租户剩余容量是否足够保存本次上传文件。
     */
    public void assertTenantQuotaAvailable(Long tenantId, long uploadSize) {
        if (uploadSize > singleFileLimitBytes(tenantId)) {
            throw new IllegalArgumentException("单文件大小超过租户规则限制");
        }
        if (usedBytes(tenantId) + uploadSize > storageProperties.getTenantQuotaBytes()) {
            throw new IllegalArgumentException("租户附件容量已超限");
        }
    }

    /**
     * 读取单文件大小限制，规则服务缺失时沿用存储配置默认值。
     */
    private long singleFileLimitBytes(Long tenantId) {
        if (tenantBusinessRuleConfigService == null) {
            return storageProperties.getMaxFileSizeBytes();
        }
        return tenantBusinessRuleConfigService.intValue(tenantId, "single_file_limit_mb") * 1024L * 1024L;
    }

    /**
     * 统计当前租户未删除附件大小，避免扫描物理文件造成性能和路径风险。
     */
    public long usedBytes(Long tenantId) {
        List<Attachment> attachments = requireAttachmentMapper().selectList(new QueryWrapper<Attachment>()
                .eq("tenant_id", tenantId)
                .eq("deleted", false));
        long total = 0L;
        if (attachments != null) {
            for (Attachment attachment : attachments) {
                if (attachment != null && tenantId.equals(attachment.getTenantId())
                        && !Boolean.TRUE.equals(attachment.getDeleted())) {
                    total += attachment.getFileSize() == null ? 0L : attachment.getFileSize();
                }
            }
        }
        return total;
    }

    private AttachmentMapper requireAttachmentMapper() {
        AttachmentMapper mapper = attachmentMapperProvider == null ? null : attachmentMapperProvider.getIfAvailable();
        if (mapper == null) {
            throw new IllegalStateException("附件组件不可用");
        }
        return mapper;
    }
}
