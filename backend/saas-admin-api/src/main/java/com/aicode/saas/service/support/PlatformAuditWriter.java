package com.aicode.saas.service.support;

import com.aicode.saas.module.audit.mapper.AuditLogMapper;
import com.aicode.saas.module.audit.model.AuditLog;
import org.springframework.beans.factory.ObjectProvider;

/**
 * 平台审计写入组件，统一写入不绑定租户的运营侧关键动作审计。
 */
public class PlatformAuditWriter {
    private final ObjectProvider<AuditLogMapper> auditLogMapperProvider;

    /**
     * 注入审计 Mapper Provider，允许演示或单元测试场景缺少 Mapper 时跳过写入。
     */
    public PlatformAuditWriter(ObjectProvider<AuditLogMapper> auditLogMapperProvider) {
        this.auditLogMapperProvider = auditLogMapperProvider;
    }

    /**
     * 写入平台级审计日志；平台操作不绑定单一租户，但必须保留操作者、动作和脱敏详情。
     */
    public void write(Long actorUserId, String action, String detail) {
        AuditLogMapper auditLogMapper = auditLogMapperProvider.getIfAvailable();
        if (auditLogMapper == null) {
            return;
        }
        auditLogMapper.insert(new AuditLog(null, null, actorUserId, action,
                ConsoleAuditDetailSanitizer.sanitize(detail)));
    }

    /**
     * 写入平台高风险结构化审计，记录目标对象和风险等级，详情统一先脱敏再落库。
     */
    public void writeHighRisk(Long actorUserId, String action, String objectType, Long objectId, String detail) {
        AuditLogMapper auditLogMapper = auditLogMapperProvider.getIfAvailable();
        if (auditLogMapper == null) {
            return;
        }
        AuditLog auditLog = new AuditLog(null, null, actorUserId, action,
                ConsoleAuditDetailSanitizer.sanitize(detail));
        auditLog.markObject(objectType, objectId, "high");
        auditLogMapper.insert(auditLog);
    }
}
