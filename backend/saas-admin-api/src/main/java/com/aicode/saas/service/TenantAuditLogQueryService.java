package com.aicode.saas.service;

import com.aicode.saas.module.audit.mapper.AuditLogMapper;
import com.aicode.saas.module.audit.model.AuditLog;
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
 * 租户审计日志查询服务，按当前租户边界读取结构化审计并脱敏展示详情。
 */
@Service
public class TenantAuditLogQueryService {
    private final ObjectProvider<AuditLogMapper> auditLogMapperProvider;

    /**
     * 注入审计 Mapper，租户审计页必须从服务端租户上下文收敛查询范围。
     */
    @Autowired
    public TenantAuditLogQueryService(ObjectProvider<AuditLogMapper> auditLogMapperProvider) {
        this.auditLogMapperProvider = auditLogMapperProvider;
    }

    /**
     * 查询当前租户审计日志，支持对象、操作者和时间范围筛选。
     */
    public List<Map<String, Object>> auditLogs(Long tenantId, String action, String objectType, Long objectId,
                                               Long actorUserId, String startDate, String endDate) {
        AuditLogMapper auditLogMapper = auditLogMapperProvider.getIfAvailable();
        if (auditLogMapper == null) {
            return new ArrayList<>();
        }
        List<AuditLog> logs = auditLogMapper.selectList(auditLogQuery(tenantId, action, objectType, objectId,
                actorUserId, startDate, endDate));
        List<Map<String, Object>> rows = new ArrayList<>();
        if (logs == null) {
            return rows;
        }
        for (AuditLog log : logs) {
            if (log != null && tenantId.equals(log.getTenantId())) {
                rows.add(row(
                        "id", log.getId(),
                        "tenantId", log.getTenantId(),
                        "actorUserId", log.getActorUserId(),
                        "action", log.getAction(),
                        "objectType", log.getObjectType(),
                        "objectId", log.getObjectId(),
                        "riskLevel", log.getRiskLevel(),
                        "detail", ConsoleAuditDetailSanitizer.sanitize(log.getDetail()),
                        "createdAt", log.getCreatedAt()
                ));
            }
        }
        return rows;
    }

    /**
     * 构造租户审计查询条件，tenant_id 始终由服务端参数绑定，防止跨租户读取。
     */
    private QueryWrapper<AuditLog> auditLogQuery(Long tenantId, String action, String objectType, Long objectId,
                                                 Long actorUserId, String startDate, String endDate) {
        QueryWrapper<AuditLog> query = new QueryWrapper<AuditLog>().eq("tenant_id", tenantId);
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

    private boolean notBlank(String value) {
        return value != null && !value.trim().isEmpty();
    }

    private Map<String, Object> row(Object... values) {
        Map<String, Object> data = new LinkedHashMap<>();
        for (int i = 0; i < values.length; i += 2) {
            data.put(String.valueOf(values[i]), values[i + 1]);
        }
        return data;
    }
}
