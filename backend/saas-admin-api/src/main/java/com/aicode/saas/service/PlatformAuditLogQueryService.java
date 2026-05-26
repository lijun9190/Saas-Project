package com.aicode.saas.service;

import com.aicode.saas.module.audit.mapper.AuditLogMapper;
import com.aicode.saas.module.audit.model.AuditLog;
import com.aicode.saas.module.system.mapper.UserAccountMapper;
import com.aicode.saas.module.system.model.UserAccount;
import com.aicode.saas.module.tenant.mapper.TenantMapper;
import com.aicode.saas.module.tenant.model.Tenant;
import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.stereotype.Service;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * 平台审计日志查询服务，负责读取审计日志并补齐租户和操作者可读名称。
 */
@Service
public class PlatformAuditLogQueryService {
    private final ObjectProvider<TenantMapper> tenantMapperProvider;
    private final ObjectProvider<UserAccountMapper> userAccountMapperProvider;
    private final ObjectProvider<AuditLogMapper> auditLogMapperProvider;

    /**
     * 注入平台审计日志查询所需 Mapper Provider，兼容 Mapper 缺失时的演示兜底。
     */
    public PlatformAuditLogQueryService(ObjectProvider<TenantMapper> tenantMapperProvider,
                                        ObjectProvider<UserAccountMapper> userAccountMapperProvider,
                                        ObjectProvider<AuditLogMapper> auditLogMapperProvider) {
        this.tenantMapperProvider = tenantMapperProvider;
        this.userAccountMapperProvider = userAccountMapperProvider;
        this.auditLogMapperProvider = auditLogMapperProvider;
    }

    /**
     * 查询平台审计日志列表，优先读取真实 audit_log 表，无数据时返回演示兜底数据。
     */
    public List<Map<String, Object>> auditLogs() {
        AuditLogMapper auditLogMapper = auditLogMapperProvider.getIfAvailable();
        if (auditLogMapper != null) {
            List<AuditLog> persistedLogs = auditLogMapper.selectList(new QueryWrapper<AuditLog>()
                    .orderByDesc("created_at")
                    .last("limit 50"));
            if (persistedLogs != null && !persistedLogs.isEmpty()) {
                List<Map<String, Object>> rows = new ArrayList<>();
                for (AuditLog auditLog : persistedLogs) {
                    rows.add(auditLogRow(auditLog));
                }
                return rows;
            }
        }
        List<Map<String, Object>> rows = new ArrayList<>();
        rows.add(row("tenantName", "星河科技", "actor", "林一", "action", "tenant.created", "detail", "创建企业空间"));
        rows.add(row("tenantName", "北辰咨询", "actor", "平台管理员", "action", "subscription.manual_adjusted", "detail", "手动开通专业版"));
        return rows;
    }

    /**
     * 将真实审计日志转换为平台后台展示字段，并用租户和用户表补齐可读名称。
     */
    private Map<String, Object> auditLogRow(AuditLog auditLog) {
        return row(
                "id", auditLog.getId(),
                "tenantId", auditLog.getTenantId(),
                "tenantName", tenantName(auditLog.getTenantId()),
                "actorUserId", auditLog.getActorUserId(),
                "actor", actorName(auditLog.getActorUserId()),
                "action", auditLog.getAction(),
                "detail", auditLog.getDetail()
        );
    }

    /**
     * 查询租户名称，真实记录缺失时保留 ID 文案方便平台排查脏数据。
     */
    private String tenantName(Long tenantId) {
        TenantMapper tenantMapper = tenantMapperProvider.getIfAvailable();
        if (tenantMapper == null || tenantId == null) {
            return "租户-" + tenantId;
        }
        Tenant tenant = tenantMapper.selectById(tenantId);
        return tenant == null ? "租户-" + tenantId : tenant.getName();
    }

    /**
     * 查询操作者姓名，避免平台页面展示密码摘要或其他敏感账号字段。
     */
    private String actorName(Long userId) {
        UserAccount account = loadUserAccount(userId);
        return account == null ? "用户-" + userId : account.getName();
    }

    /**
     * 查询用户账号基础信息，调用方只使用姓名等非敏感展示字段。
     */
    private UserAccount loadUserAccount(Long userId) {
        UserAccountMapper userAccountMapper = userAccountMapperProvider.getIfAvailable();
        if (userAccountMapper == null || userId == null) {
            return null;
        }
        return userAccountMapper.selectById(userId);
    }

    /**
     * 生成稳定顺序的 Map，便于接口响应和测试断言保持一致。
     */
    private Map<String, Object> row(Object... values) {
        Map<String, Object> data = new LinkedHashMap<>();
        for (int i = 0; i + 1 < values.length; i += 2) {
            data.put(String.valueOf(values[i]), values[i + 1]);
        }
        return data;
    }
}
