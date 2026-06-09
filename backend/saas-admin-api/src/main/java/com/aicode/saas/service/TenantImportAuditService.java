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
     * 记录导入上传审计，只保存脱敏文件名和对象类型，不记录本地路径或存储键。
     */
    public void recordImportUpload(Long tenantId, Long actorUserId, Long jobId,
                                   String objectType, String fileName) {
        AuditLog log = new AuditLog(null, tenantId, actorUserId, "import.uploaded",
                "上传导入文件，对象=" + safeObjectType(objectType) + "，文件=" + safeFileName(fileName));
        log.markObject("import_job", jobId, "normal");
        requireAuditLogMapper().insert(log);
    }

    /**
     * 记录导入预检审计，只保留预检状态，不写入行级错误明细。
     */
    public void recordImportPreview(Long tenantId, Long actorUserId, Long jobId,
                                    String objectType, String status) {
        AuditLog log = new AuditLog(null, tenantId, actorUserId, "import.preview.completed",
                "完成导入预检，对象=" + safeObjectType(objectType) + "，状态=" + safeStatus(status));
        log.markObject("import_job", jobId, "normal");
        requireAuditLogMapper().insert(log);
    }

    /**
     * 记录正式导入审计，只保留导入状态，不写入客户明细或错误详情。
     */
    public void recordImportExecute(Long tenantId, Long actorUserId, Long jobId,
                                    String objectType, String status) {
        AuditLog log = new AuditLog(null, tenantId, actorUserId, "import.execute.completed",
                "完成正式导入，对象=" + safeObjectType(objectType) + "，状态=" + safeStatus(status));
        log.markObject("import_job", jobId, "normal");
        requireAuditLogMapper().insert(log);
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
     * 记录导入批次回滚审计，回滚属于高风险撤销动作，需要标记已回滚和被阻止数量。
     */
    public void recordImportRollback(Long tenantId, Long actorUserId, Long jobId,
                                     int rolledBackCount, int blockedCount) {
        AuditLog log = new AuditLog(null, tenantId, actorUserId, "import.rollback.executed",
                "执行导入批次回滚，已回滚=" + Math.max(rolledBackCount, 0)
                        + "，阻止=" + Math.max(blockedCount, 0));
        log.markObject("import_job", jobId, "high");
        requireAuditLogMapper().insert(log);
    }

    /**
     * 记录导入回滚逐对象删除审计，只写内部对象编码和记录编号，不携带行级原始数据。
     */
    public void recordImportRollbackObjectDeleted(Long tenantId, Long actorUserId, Long jobId,
                                                  String objectType, Long objectId) {
        String safeType = safeObjectType(objectType);
        AuditLog log = new AuditLog(null, tenantId, actorUserId, "import.rollback.object_deleted",
                "回滚删除导入对象，任务=" + jobId + "，对象=" + safeType + "，记录=" + objectId);
        log.markObject(safeType, objectId, "high");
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
        if (!text.matches("[A-Za-z0-9_.-]+")) {
            return "unknown";
        }
        return text.length() > 64 ? text.substring(0, 64) : text;
    }

    /**
     * 清理文件名，只保留客户端文件名末段，避免审计出现本机绝对路径。
     */
    private String safeFileName(String fileName) {
        if (fileName == null || fileName.trim().isEmpty()) {
            return "unknown";
        }
        String text = fileName.trim().replace('\u0000', ' ');
        int slashIndex = Math.max(text.lastIndexOf('/'), text.lastIndexOf('\\'));
        if (slashIndex >= 0 && slashIndex + 1 < text.length()) {
            text = text.substring(slashIndex + 1);
        }
        text = text.replace("..", "").trim();
        if (text.isEmpty()) {
            return "unknown";
        }
        return text.length() > 128 ? text.substring(text.length() - 128) : text;
    }

    /**
     * 清理状态文本，避免异常状态字符串污染审计详情。
     */
    private String safeStatus(String status) {
        if (status == null || status.trim().isEmpty()) {
            return "unknown";
        }
        String text = status.trim();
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
