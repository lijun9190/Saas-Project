package com.aicode.saas.service;

import com.aicode.saas.module.audit.mapper.AuditLogMapper;
import com.aicode.saas.module.audit.model.AuditLog;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;

/**
 * 租户导入审计服务，集中记录错误报告下载、重试和后续回滚等导入治理动作。
 */
@Service
public class TenantImportAuditService {
    private final ObjectProvider<AuditLogMapper> auditLogMapperProvider;

    /**
     * 注入审计 Mapper，导入治理动作必须独立留痕便于准商业上线追溯。
     */
    @Autowired
    public TenantImportAuditService(ObjectProvider<AuditLogMapper> auditLogMapperProvider) {
        this.auditLogMapperProvider = auditLogMapperProvider;
    }

    /**
     * 记录错误报告下载审计，只保留错误数量，不写入行级敏感错误详情。
     */
    public void recordErrorReportDownload(Long tenantId, Long actorUserId, Long jobId,
                                          String objectType, int errorRows) {
        AuditLog log = new AuditLog(null, tenantId, actorUserId, "import.error_report.downloaded",
                "下载导入错误报告，对象=" + safeObjectType(objectType) + "，错误行=" + Math.max(errorRows, 0));
        log.markObject("import_job", jobId, "normal");
        requireAuditLogMapper().insert(log);
    }

    /**
     * 记录导入重试审计，保留源任务和新任务编号的链路关系。
     */
    public void recordImportRetry(Long tenantId, Long actorUserId, Long sourceJobId,
                                  Long retryJobId, String objectType) {
        AuditLog log = new AuditLog(null, tenantId, actorUserId, "import.retry.created",
                "基于失败导入任务 " + sourceJobId + " 创建重试任务 " + retryJobId
                        + "，对象=" + safeObjectType(objectType));
        log.markObject("import_job", retryJobId, "normal");
        requireAuditLogMapper().insert(log);
    }

    /**
     * 清理对象类型显示文本，避免空值或超长文本污染审计详情。
     */
    private String safeObjectType(String objectType) {
        if (objectType == null || objectType.trim().isEmpty()) {
            return "unknown";
        }
        String text = objectType.trim();
        return text.length() > 64 ? text.substring(0, 64) : text;
    }

    /**
     * 获取审计 Mapper，缺失时返回明确错误避免导入治理动作静默无审计。
     */
    private AuditLogMapper requireAuditLogMapper() {
        AuditLogMapper mapper = auditLogMapperProvider == null ? null : auditLogMapperProvider.getIfAvailable();
        if (mapper == null) {
            throw new IllegalStateException("导入审计组件不可用");
        }
        return mapper;
    }
}
