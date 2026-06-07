package com.aicode.saas.service;

import com.aicode.saas.module.audit.mapper.AuditLogMapper;
import com.aicode.saas.module.audit.model.AuditLog;
import com.aicode.saas.module.tenant.mapper.TenantMapper;
import com.aicode.saas.module.tenant.model.Tenant;
import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * 平台租户生命周期服务，管理试用、正式、暂停、到期提醒和归档等内部运营状态。
 */
@Service
public class PlatformTenantLifecycleService {
    private static final List<String> LIFECYCLE_STATUSES = Arrays.asList(
            "trial",
            "formal",
            "suspended",
            "expiry_reminder",
            "archived"
    );

    private final ObjectProvider<TenantMapper> tenantMapperProvider;
    private final ObjectProvider<AuditLogMapper> auditLogMapperProvider;
    private final RbacPermissionService rbacPermissionService;

    /**
     * 注入生命周期服务依赖，第一版通过审计日志保存内部运营状态，不修改租户主表或交付状态表。
     */
    @Autowired
    public PlatformTenantLifecycleService(ObjectProvider<TenantMapper> tenantMapperProvider,
                                          ObjectProvider<AuditLogMapper> auditLogMapperProvider,
                                          RbacPermissionService rbacPermissionService) {
        this.tenantMapperProvider = tenantMapperProvider;
        this.auditLogMapperProvider = auditLogMapperProvider;
        this.rbacPermissionService = rbacPermissionService;
    }

    /**
     * 变更租户内部生命周期状态，仅写入平台审计记录，不触发支付、合同、发票或外部通知。
     */
    public Map<String, Object> changeLifecycleStatus(Long actorUserId, String actorRoleScope, String actorRoleCode,
                                                     Long tenantId, Map<String, Object> body) {
        requirePlatformTenantManagePermission(actorRoleScope, actorRoleCode);
        Tenant tenant = requireTenant(tenantId);
        String lifecycleStatus = normalizeLifecycleStatus(firstPresent(body, "lifecycleStatus", "status"));
        String reason = stringValue(firstPresent(body, "reason", "statusReason"), "生命周期状态变更原因不能为空");
        AuditLogMapper auditLogMapper = requireAuditLogMapper();
        String previousStatus = latestLifecycleStatus(auditLogMapper, tenant.getId());
        AuditLog audit = lifecycleAudit(actorUserId, tenant.getId(), previousStatus, lifecycleStatus, reason);
        auditLogMapper.insert(audit);
        return lifecycleRow(tenant.getId(), previousStatus, lifecycleStatus, reason, actorUserId,
                audit.getCreatedAt());
    }

    /**
     * 查询租户生命周期流转历史，只返回状态、原因、操作者和时间等平台运营字段。
     */
    public List<Map<String, Object>> lifecycleStatusHistory(String actorRoleScope, String actorRoleCode,
                                                            Long tenantId) {
        requirePlatformTenantManagePermission(actorRoleScope, actorRoleCode);
        Tenant tenant = requireTenant(tenantId);
        List<AuditLog> audits = requireAuditLogMapper().selectList(new QueryWrapper<AuditLog>()
                .eq("tenant_id", tenant.getId())
                .eq("action", "tenant.lifecycle_status_changed")
                .orderByDesc("created_at")
                .last("limit 200"));
        List<Map<String, Object>> rows = new ArrayList<>();
        if (audits == null) {
            return rows;
        }
        for (AuditLog audit : audits) {
            rows.add(lifecycleHistoryRow(tenant.getId(), audit));
        }
        return rows;
    }

    /**
     * 构造生命周期审计记录，详情限定为内部状态字段和原因，不拼接租户名称或交付阶段。
     */
    private AuditLog lifecycleAudit(Long actorUserId, Long tenantId, String previousStatus,
                                    String lifecycleStatus, String reason) {
        String fromStatus = previousStatus == null ? "unassigned" : previousStatus;
        String detail = "statusDomain=tenant_lifecycle"
                + "，tenantId=" + tenantId
                + "，fromStatus=" + fromStatus
                + "，toStatus=" + lifecycleStatus
                + "，reason=" + reason
                + "，internalOnly=true"
                + "，noExternalCommercialAction=true";
        AuditLog audit = new AuditLog(null, tenantId, actorUserId, "tenant.lifecycle_status_changed", detail);
        audit.markObject("tenant_lifecycle", tenantId, highRiskLifecycle(lifecycleStatus) ? "high" : "normal");
        return audit;
    }

    /**
     * 构造生命周期变更响应，显式使用 lifecycle 字段避免与交付状态字段混淆。
     */
    private Map<String, Object> lifecycleRow(Long tenantId, String previousStatus, String lifecycleStatus,
                                             String reason, Long actorUserId, LocalDateTime changedAt) {
        return row(
                "tenantId", tenantId,
                "statusDomain", "tenant_lifecycle",
                "previousLifecycleStatus", previousStatus,
                "lifecycleStatus", lifecycleStatus,
                "reason", reason,
                "changedByUserId", actorUserId,
                "changedAt", changedAt
        );
    }

    /**
     * 将审计记录解析为生命周期历史行，返回字段限制在平台运营流转信息内。
     */
    private Map<String, Object> lifecycleHistoryRow(Long tenantId, AuditLog audit) {
        return row(
                "tenantId", tenantId,
                "fromStatus", detailValue(audit.getDetail(), "fromStatus"),
                "toStatus", detailValue(audit.getDetail(), "toStatus"),
                "reason", detailValue(audit.getDetail(), "reason"),
                "changedByUserId", audit.getActorUserId(),
                "changedAt", audit.getCreatedAt()
        );
    }

    /**
     * 读取最近一次生命周期状态，缺失时返回空值表示尚未设置。
     */
    private String latestLifecycleStatus(AuditLogMapper auditLogMapper, Long tenantId) {
        AuditLog latest = auditLogMapper.selectOne(new QueryWrapper<AuditLog>()
                .eq("tenant_id", tenantId)
                .eq("action", "tenant.lifecycle_status_changed")
                .orderByDesc("created_at")
                .last("limit 1"));
        return latest == null ? null : detailValue(latest.getDetail(), "toStatus");
    }

    /**
     * 判断暂停和归档是否属于高风险内部生命周期状态。
     */
    private boolean highRiskLifecycle(String lifecycleStatus) {
        return "suspended".equals(lifecycleStatus) || "archived".equals(lifecycleStatus);
    }

    /**
     * 校验调用者必须来自平台后台，并具备平台租户管理权限。
     */
    private void requirePlatformTenantManagePermission(String actorRoleScope, String actorRoleCode) {
        if (!"platform".equals(optionalString(actorRoleScope))) {
            throw new AccessDeniedException("当前角色无权访问平台租户生命周期状态");
        }
        if (rbacPermissionService == null) {
            throw new IllegalStateException("权限服务不可用");
        }
        rbacPermissionService.requirePermission("platform", optionalString(actorRoleCode), "platform.tenant.manage");
    }

    /**
     * 查询并校验目标租户存在，生命周期状态必须绑定真实租户。
     */
    private Tenant requireTenant(Long tenantId) {
        if (tenantId == null) {
            throw new IllegalArgumentException("租户ID不能为空");
        }
        Tenant tenant = requireTenantMapper().selectById(tenantId);
        if (tenant == null) {
            throw new IllegalArgumentException("企业不存在");
        }
        return tenant;
    }

    /**
     * 标准化生命周期状态，production 等交付阶段不允许混入生命周期字段。
     */
    private String normalizeLifecycleStatus(Object value) {
        String status = stringValue(value, "生命周期状态不能为空");
        if (LIFECYCLE_STATUSES.contains(status)) {
            return status;
        }
        throw new IllegalArgumentException("生命周期状态不支持");
    }

    /**
     * 按字段顺序读取第一个存在的请求值，用于兼容 lifecycleStatus 和 status。
     */
    private Object firstPresent(Map<String, Object> body, String... keys) {
        if (body == null || keys == null) {
            return null;
        }
        for (String key : keys) {
            if (body.containsKey(key)) {
                return body.get(key);
            }
        }
        return null;
    }

    /**
     * 读取必填字符串参数，并去除首尾空白。
     */
    private String stringValue(Object value, String message) {
        String text = optionalString(value);
        if (text == null) {
            throw new IllegalArgumentException(message);
        }
        return text;
    }

    /**
     * 读取可选字符串参数，空字符串统一视为未传。
     */
    private String optionalString(Object value) {
        if (value == null) {
            return null;
        }
        String text = String.valueOf(value).trim();
        return text.isEmpty() ? null : text;
    }

    /**
     * 从结构化审计详情中读取指定键的值。
     */
    private String detailValue(String detail, String key) {
        if (detail == null || key == null) {
            return null;
        }
        String marker = key + "=";
        int start = detail.indexOf(marker);
        if (start < 0) {
            return null;
        }
        int valueStart = start + marker.length();
        int valueEnd = detail.indexOf('，', valueStart);
        if (valueEnd < 0) {
            valueEnd = detail.length();
        }
        return detail.substring(valueStart, valueEnd).trim();
    }

    private TenantMapper requireTenantMapper() {
        TenantMapper mapper = tenantMapperProvider == null ? null : tenantMapperProvider.getIfAvailable();
        if (mapper == null) {
            throw new IllegalStateException("租户组件不可用");
        }
        return mapper;
    }

    private AuditLogMapper requireAuditLogMapper() {
        AuditLogMapper mapper = auditLogMapperProvider == null ? null : auditLogMapperProvider.getIfAvailable();
        if (mapper == null) {
            throw new IllegalStateException("平台审计组件不可用");
        }
        return mapper;
    }

    /**
     * 构造保持插入顺序的返回行，便于前端和测试稳定读取字段。
     */
    private Map<String, Object> row(Object... values) {
        Map<String, Object> data = new LinkedHashMap<>();
        for (int i = 0; i < values.length; i += 2) {
            data.put(String.valueOf(values[i]), values[i + 1]);
        }
        return data;
    }
}
