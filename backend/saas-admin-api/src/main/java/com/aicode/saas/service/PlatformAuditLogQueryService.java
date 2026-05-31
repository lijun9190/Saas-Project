package com.aicode.saas.service;

import com.aicode.saas.module.audit.mapper.AuditLogMapper;
import com.aicode.saas.module.audit.model.AuditLog;
import com.aicode.saas.module.system.mapper.UserAccountMapper;
import com.aicode.saas.module.tenant.mapper.TenantMapper;
import com.aicode.saas.service.support.ConsoleDisplayNameResolver;
import com.aicode.saas.service.support.ConsoleAuditDetailSanitizer;
import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * 平台审计日志查询服务，负责将审计表记录转换为平台后台可读的审计读模型。
 */
@Service
public class PlatformAuditLogQueryService {
    private final ObjectProvider<AuditLogMapper> auditLogMapperProvider;
    private final ConsoleDisplayNameResolver displayNameResolver;

    /**
     * 注入审计日志查询所需 Mapper，Mapper 缺失时保留演示兜底数据兼容本地无库场景。
     */
    @Autowired
    public PlatformAuditLogQueryService(ObjectProvider<AuditLogMapper> auditLogMapperProvider,
                                        ConsoleDisplayNameResolver displayNameResolver) {
        this.auditLogMapperProvider = auditLogMapperProvider;
        this.displayNameResolver = displayNameResolver;
    }

    /**
     * 创建兼容旧控制台门面的查询服务，手动 new 时复用共享展示名称解析组件。
     */
    public PlatformAuditLogQueryService(ObjectProvider<TenantMapper> tenantMapperProvider,
                                        ObjectProvider<UserAccountMapper> userAccountMapperProvider,
                                        ObjectProvider<AuditLogMapper> auditLogMapperProvider) {
        this.auditLogMapperProvider = auditLogMapperProvider;
        this.displayNameResolver = new ConsoleDisplayNameResolver(tenantMapperProvider, userAccountMapperProvider);
    }

    /**
     * 查询审计日志列表，平台可按租户和动作追踪关键变更。
     */
    public List<Map<String, Object>> auditLogs() {
        return auditLogs(null, null, null, null, null, null, null);
    }

    /**
     * 按结构化条件查询平台审计，支持平台页按对象、操作者和时间范围定位高风险操作。
     */
    public List<Map<String, Object>> auditLogs(Long tenantId, String action, String objectType, Long objectId,
                                               Long actorUserId, String startDate, String endDate) {
        AuditLogMapper auditLogMapper = auditLogMapperProvider.getIfAvailable();
        if (auditLogMapper != null) {
            List<AuditLog> persistedLogs = auditLogMapper.selectList(auditLogQuery(tenantId, action, objectType,
                    objectId, actorUserId, startDate, endDate));
            if (persistedLogs != null && !persistedLogs.isEmpty()) {
                List<Map<String, Object>> rows = new ArrayList<>();
                for (AuditLog auditLog : persistedLogs) {
                    rows.add(auditLogRow(auditLog));
                }
                return rows;
            }
        }
        return demoAuditLogs();
    }

    /**
     * 构造审计筛选条件，所有可选条件都由服务端白名单字段拼装，避免前端传入自由 SQL。
     */
    private QueryWrapper<AuditLog> auditLogQuery(Long tenantId, String action, String objectType, Long objectId,
                                                 Long actorUserId, String startDate, String endDate) {
        QueryWrapper<AuditLog> query = new QueryWrapper<AuditLog>();
        if (tenantId != null) {
            query.eq("tenant_id", tenantId);
        }
        if (notBlank(action)) {
            query.eq("action", action.trim());
        }
        if (notBlank(objectType)) {
            query.eq("object_type", objectType.trim());
        }
        if (objectId != null) {
            query.eq("object_id", objectId);
        }
        if (actorUserId != null) {
            query.eq("actor_user_id", actorUserId);
        }
        if (notBlank(startDate)) {
            query.ge("created_at", startDate.trim() + " 00:00:00");
        }
        if (notBlank(endDate)) {
            query.le("created_at", endDate.trim() + " 23:59:59");
        }
        return query.orderByDesc("created_at").last("limit 50");
    }

    /**
     * 将真实审计日志转换为平台后台展示字段，并用租户和用户表补齐可读名称。
     */
    private Map<String, Object> auditLogRow(AuditLog auditLog) {
        return row(
                "id", auditLog.getId(),
                "tenantId", auditLog.getTenantId(),
                "tenantName", displayNameResolver.tenantName(auditLog.getTenantId()),
                "actorUserId", auditLog.getActorUserId(),
                "actor", displayNameResolver.actorName(auditLog.getActorUserId()),
                "action", auditLog.getAction(),
                "objectType", auditLog.getObjectType(),
                "objectId", auditLog.getObjectId(),
                "riskLevel", auditLog.getRiskLevel(),
                "detail", ConsoleAuditDetailSanitizer.sanitize(auditLog.getDetail())
        );
    }

    private boolean notBlank(String value) {
        return value != null && !value.trim().isEmpty();
    }

    /**
     * 生成审计日志演示兜底数据，数据库未初始化时仍可保持平台页面可用。
     */
    private List<Map<String, Object>> demoAuditLogs() {
        List<Map<String, Object>> rows = new ArrayList<>();
        rows.add(row("tenantName", "星河科技", "actor", "林一", "action", "tenant.created", "detail", "创建企业空间"));
        rows.add(row("tenantName", "北辰咨询", "actor", "平台管理员", "action", "subscription.manual_adjusted", "detail", "手动开通专业版"));
        return rows;
    }

    /**
     * 构造保持插入顺序的展示行，便于导出或测试稳定读取字段。
     */
    private Map<String, Object> row(Object... keyValues) {
        Map<String, Object> row = new LinkedHashMap<>();
        if (keyValues == null) {
            return row;
        }
        for (int i = 0; i + 1 < keyValues.length; i += 2) {
            row.put(String.valueOf(keyValues[i]), keyValues[i + 1]);
        }
        return row;
    }
}
