package com.aicode.saas.service;

import com.aicode.saas.module.crm.mapper.AttachmentMapper;
import com.aicode.saas.module.crm.model.Attachment;
import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * 租户附件容量服务，基于未删除附件元数据统计容量占用。
 */
@Service
public class TenantAttachmentQuotaService {
    private final ObjectProvider<AttachmentMapper> attachmentMapperProvider;
    private final StorageProperties storageProperties;
    private TenantBusinessRuleConfigService tenantBusinessRuleConfigService;
    private ObjectProvider<CommercialLimitGuardService> commercialLimitGuardServiceProvider;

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
     * 注入正式商用限额守卫，附件上传入口需要按套餐附件容量执行结构化拦截。
     */
    @Autowired(required = false)
    public void setCommercialLimitGuardServiceProvider(ObjectProvider<CommercialLimitGuardService> commercialLimitGuardServiceProvider) {
        this.commercialLimitGuardServiceProvider = commercialLimitGuardServiceProvider;
    }

    /**
     * 校验租户剩余容量是否足够保存本次上传文件。
     */
    public void assertTenantQuotaAvailable(Long tenantId, long uploadSize) {
        if (uploadSize > singleFileLimitBytes(tenantId)) {
            throw new IllegalArgumentException("单文件大小超过租户规则限制");
        }
        assertCommercialAttachmentQuotaAvailable(tenantId, uploadSize);
        if (usedBytes(tenantId) + uploadSize > storageProperties.getTenantQuotaBytes()) {
            throw new IllegalArgumentException("租户附件容量已超限");
        }
    }

    /**
     * 按套餐附件容量口径校验本次上传，容量权益统一使用 MB 向上取整。
     */
    private void assertCommercialAttachmentQuotaAvailable(Long tenantId, long uploadSize) {
        CommercialLimitGuardService limitGuardService = commercialLimitGuardServiceProvider == null
                ? null : commercialLimitGuardServiceProvider.getIfAvailable();
        if (limitGuardService != null) {
            limitGuardService.assertQuotaAvailable(tenantId, "attachment.upload", bytesToMb(uploadSize));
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

    /**
     * 生成附件容量摘要，供正式商用用量口径和租户侧展示复用。
     */
    public Map<String, Object> usageSummary(Long tenantId) {
        long usedBytes = usedBytes(tenantId);
        long limitBytes = storageProperties.getTenantQuotaBytes();
        Map<String, Object> summary = new LinkedHashMap<>();
        summary.put("tenantId", tenantId);
        summary.put("usedBytes", usedBytes);
        summary.put("limitBytes", limitBytes);
        summary.put("remainingBytes", Math.max(limitBytes - usedBytes, 0L));
        summary.put("usedMb", bytesToMb(usedBytes));
        summary.put("limitMb", bytesToMb(limitBytes));
        summary.put("usageSource", "crm_attachment.file_size");
        return summary;
    }

    /**
     * 将字节数向上取整为 MB，容量展示和套餐限额都使用相同换算方式。
     */
    private long bytesToMb(long bytes) {
        long mb = 1024L * 1024L;
        return bytes <= 0L ? 0L : (bytes + mb - 1L) / mb;
    }

    private AttachmentMapper requireAttachmentMapper() {
        AttachmentMapper mapper = attachmentMapperProvider == null ? null : attachmentMapperProvider.getIfAvailable();
        if (mapper == null) {
            throw new IllegalStateException("附件组件不可用");
        }
        return mapper;
    }
}
