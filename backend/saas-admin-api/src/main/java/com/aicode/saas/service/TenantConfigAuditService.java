package com.aicode.saas.service;

import com.aicode.saas.module.audit.mapper.AuditLogMapper;
import com.aicode.saas.module.audit.model.AuditLog;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;

/**
 * 租户配置审计服务，负责记录配置中心变更并统一脱敏敏感配置内容。
 */
@Service
public class TenantConfigAuditService {
    private final ObjectProvider<AuditLogMapper> auditLogMapperProvider;

    /**
     * 注入审计 Mapper，配置审计可在无数据库单测场景下保持静默兼容。
     */
    @Autowired
    public TenantConfigAuditService(ObjectProvider<AuditLogMapper> auditLogMapperProvider) {
        this.auditLogMapperProvider = auditLogMapperProvider;
    }

    /**
     * 写入配置变更审计，敏感键和值统一替换为脱敏占位，避免凭据进入日志。
     */
    public void writeConfigAudit(Long tenantId, Long actorUserId, String action, String category,
                                 String configKey, Object beforeValue, Object afterValue,
                                 String source, String impactScope) {
        AuditLogMapper mapper = auditLogMapperProvider == null ? null : auditLogMapperProvider.getIfAvailable();
        if (mapper == null) {
            return;
        }
        boolean sensitive = isSensitive(configKey) || isSensitive(beforeValue) || isSensitive(afterValue);
        String safeKey = sensitive ? "[REDACTED]" : safeText(configKey);
        String beforeText = sensitive ? "[REDACTED]" : safeText(beforeValue);
        String afterText = sensitive ? "[REDACTED]" : safeText(afterValue);
        AuditLog log = new AuditLog(null, tenantId, actorUserId, action,
                "配置分类=" + safeText(category)
                        + ", 配置键=" + safeKey
                        + ", 原值=" + beforeText
                        + ", 新值=" + afterText
                        + ", 来源=" + safeText(source)
                        + ", 影响范围=" + safeText(impactScope));
        log.markObject("tenant_config", null, "high");
        mapper.insert(log);
    }

    /**
     * 判断配置键或值是否疑似包含敏感凭据，匹配后不再输出原文。
     */
    private boolean isSensitive(Object value) {
        if (value == null) {
            return false;
        }
        String text = String.valueOf(value).toLowerCase();
        return text.contains("password")
                || text.contains("secret")
                || text.contains("token")
                || text.contains("key")
                || text.contains("credential")
                || text.contains("密钥")
                || text.contains("密码")
                || text.contains("凭据");
    }

    /**
     * 规范化审计文本，避免空值和过长文本污染审计列表。
     */
    private String safeText(Object value) {
        if (value == null) {
            return "-";
        }
        String text = String.valueOf(value).trim();
        if (text.isEmpty()) {
            return "-";
        }
        return text.length() > 120 ? text.substring(0, 120) + "..." : text;
    }
}
