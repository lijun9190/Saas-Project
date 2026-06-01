package com.aicode.saas.service;

import com.aicode.saas.module.audit.mapper.AuditLogMapper;
import com.aicode.saas.module.audit.model.AuditLog;
import com.aicode.saas.module.tenant.mapper.TenantMapper;
import com.aicode.saas.module.tenant.model.Tenant;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * 平台订阅到期命令服务，负责提醒记录和过期订阅降级等平台运营动作。
 */
@Service
public class PlatformSubscriptionExpiryCommandService {
    private final ObjectProvider<TenantMapper> tenantMapperProvider;
    private final ObjectProvider<AuditLogMapper> auditLogMapperProvider;
    private final ObjectProvider<PlanEntitlementService> planEntitlementServiceProvider;
    private final SubscriptionExpiryJobMonitor subscriptionExpiryJobMonitor;

    /**
     * 注入订阅到期运营动作所需依赖，降级操作复用套餐权益服务保证规则一致。
     */
    @Autowired
    public PlatformSubscriptionExpiryCommandService(ObjectProvider<TenantMapper> tenantMapperProvider,
                                                    ObjectProvider<AuditLogMapper> auditLogMapperProvider,
                                                    ObjectProvider<PlanEntitlementService> planEntitlementServiceProvider,
                                                    ObjectProvider<SubscriptionExpiryJobMonitor> jobMonitorProvider) {
        this(tenantMapperProvider, auditLogMapperProvider, planEntitlementServiceProvider,
                jobMonitorProvider == null ? null : jobMonitorProvider.getIfAvailable());
    }

    /**
     * 创建兼容旧控制台门面的命令服务，可显式传入旧门面字段中的调度观测组件。
     */
    public PlatformSubscriptionExpiryCommandService(ObjectProvider<TenantMapper> tenantMapperProvider,
                                                    ObjectProvider<AuditLogMapper> auditLogMapperProvider,
                                                    ObjectProvider<PlanEntitlementService> planEntitlementServiceProvider,
                                                    SubscriptionExpiryJobMonitor subscriptionExpiryJobMonitor) {
        this.tenantMapperProvider = tenantMapperProvider;
        this.auditLogMapperProvider = auditLogMapperProvider;
        this.planEntitlementServiceProvider = planEntitlementServiceProvider;
        this.subscriptionExpiryJobMonitor = subscriptionExpiryJobMonitor;
    }

    /**
     * 触发订阅到期自动降级批处理，入口不接收租户编号，统一由服务端扫描过期订阅。
     */
    public Map<String, Object> downgradeExpiredSubscriptionsForPlatform(Long actorUserId) {
        PlanEntitlementService entitlementService = planEntitlementServiceProvider.getIfAvailable();
        if (entitlementService == null) {
            throw new IllegalStateException("套餐权益服务不可用");
        }
        PlanEntitlementService.SubscriptionDowngradeSummary summary;
        if (subscriptionExpiryJobMonitor == null) {
            summary = entitlementService.downgradeExpiredSubscriptionsWithSummary();
        } else {
            // 平台手动触发也复用调度观测组件，确保执行失败时至少留下最近一次脱敏失败快照。
            summary = subscriptionExpiryJobMonitor.observeDowngradeRun(
                    entitlementService::downgradeExpiredSubscriptionsWithSummary);
        }
        // 平台触发日志只记录批处理统计，不输出订阅明细、支付流水、Token 或其他敏感信息。
        writePlatformAuditLog(actorUserId, "subscription.expired_downgrade_triggered",
                "平台触发订阅到期降级，候选=" + summary.getCandidateCount()
                        + "，处理=" + summary.getProcessedCount()
                        + "，降级=" + summary.getDowngradedCount()
                        + "，修复=" + summary.getRepairedCount()
                        + "，跳过=" + summary.getSkippedCount());
        return row(
                "candidateCount", summary.getCandidateCount(),
                "processedCount", summary.getProcessedCount(),
                "downgradedCount", summary.getDowngradedCount(),
                "repairedCount", summary.getRepairedCount(),
                "skippedCount", summary.getSkippedCount()
        );
    }

    /**
     * 记录平台订阅到期提醒动作，仅写入平台审计日志，不触发短信、邮件或其他外部通知。
     */
    public Map<String, Object> recordSubscriptionExpiryReminder(Long actorUserId, Long tenantId, Map<String, Object> body) {
        Tenant tenant = requireTenantForPlatformAction(tenantId);
        String remindChannel = normalizeSubscriptionReminderChannel(body.get("remindChannel"));
        String note = stringValue(body.get("note"), "提醒备注不能为空");
        // 审计摘要只记录运营动作本身，提醒渠道和备注不得包含支付凭证、Token 或密钥。
        writePlatformAuditLog(actorUserId, "subscription.expiry_reminded",
                "订阅到期提醒 tenantId=" + tenant.getId()
                        + "，tenantName=" + tenant.getName()
                        + "，channel=" + remindChannel
                        + "，note=" + note);
        return row(
                "tenantId", tenant.getId(),
                "tenantName", tenant.getName(),
                "remindChannel", remindChannel,
                "note", note
        );
    }

    /**
     * 批量记录平台订阅到期提醒，每个目标租户都先校验存在再写独立审计。
     */
    public Map<String, Object> recordSubscriptionExpiryBatchReminder(Long actorUserId, Map<String, Object> body) {
        List<Long> tenantIds = normalizeSubscriptionReminderTenantIds(body.get("tenantIds"));
        String remindChannel = normalizeSubscriptionReminderChannel(body.get("remindChannel"));
        String note = stringValue(body.get("note"), "提醒备注不能为空");
        List<Long> recordedTenantIds = new ArrayList<>();
        for (Long tenantId : tenantIds) {
            Tenant tenant = requireTenantForPlatformAction(tenantId);
            // 批量提醒仍逐租户审计，便于后续按企业追踪续费运营动作。
            writePlatformAuditLog(actorUserId, "subscription.expiry_reminded",
                    "订阅到期批量提醒 tenantId=" + tenant.getId()
                            + "，tenantName=" + tenant.getName()
                            + "，channel=" + remindChannel
                            + "，note=" + note);
            recordedTenantIds.add(tenant.getId());
        }
        return row(
                "tenantIds", recordedTenantIds,
                "count", recordedTenantIds.size(),
                "remindChannel", remindChannel,
                "note", note
        );
    }

    /**
     * 规范化提醒方式，提醒记录只表达运营动作，不实际调用外部通知渠道。
     */
    private String normalizeSubscriptionReminderChannel(Object value) {
        String channel = optionalString(value);
        if (channel == null) {
            return "manual";
        }
        if ("manual".equals(channel) || "phone".equals(channel)
                || "wechat".equals(channel) || "email".equals(channel)) {
            return channel;
        }
        throw new IllegalArgumentException("提醒方式无效");
    }

    /**
     * 规范化批量提醒租户编号，过滤重复编号并拒绝空列表，避免平台误提交空处置记录。
     */
    private List<Long> normalizeSubscriptionReminderTenantIds(Object value) {
        if (!(value instanceof List)) {
            throw new IllegalArgumentException("提醒租户不能为空");
        }
        Set<Long> tenantIds = new LinkedHashSet<>();
        for (Object item : (List<?>) value) {
            Long tenantId = longValue(item, "提醒租户不能为空");
            tenantIds.add(tenantId);
        }
        if (tenantIds.isEmpty()) {
            throw new IllegalArgumentException("提醒租户不能为空");
        }
        return new ArrayList<>(tenantIds);
    }

    /**
     * 平台操作指定租户前先确认租户存在，避免对脏编号写入误导性审计。
     */
    private Tenant requireTenantForPlatformAction(Long tenantId) {
        TenantMapper tenantMapper = requireTenantMapper();
        Tenant tenant = tenantMapper.selectById(tenantId);
        if (tenant == null) {
            throw new IllegalArgumentException("企业不存在");
        }
        return tenant;
    }

    /**
     * 获取租户 Mapper，订阅提醒必须基于真实租户编号写入。
     */
    private TenantMapper requireTenantMapper() {
        TenantMapper tenantMapper = tenantMapperProvider.getIfAvailable();
        if (tenantMapper == null) {
            throw new IllegalStateException("租户查询组件不可用");
        }
        return tenantMapper;
    }

    /**
     * 写入平台级审计日志，Mapper 不可用时跳过以兼容无数据库演示和单元测试。
     */
    private void writePlatformAuditLog(Long actorUserId, String action, String detail) {
        AuditLogMapper auditLogMapper = auditLogMapperProvider.getIfAvailable();
        if (auditLogMapper != null) {
            auditLogMapper.insert(new AuditLog(null, null, actorUserId, action, detail));
        }
    }

    /**
     * 读取必填文本参数并做基础清洗，避免空提醒备注写入审计。
     */
    private String stringValue(Object value, String message) {
        if (value == null || String.valueOf(value).trim().isEmpty()) {
            throw new IllegalArgumentException(message);
        }
        return String.valueOf(value).trim();
    }

    /**
     * 读取可选文本参数，空白值统一转换为 null，便于默认提醒渠道处理。
     */
    private String optionalString(Object value) {
        if (value == null || String.valueOf(value).trim().isEmpty()) {
            return null;
        }
        return String.valueOf(value).trim();
    }

    /**
     * 读取必填数字参数，兼容 JSON 数字和字符串数字。
     */
    private Long longValue(Object value, String message) {
        if (value == null || String.valueOf(value).trim().isEmpty()) {
            throw new IllegalArgumentException(message);
        }
        try {
            return Long.valueOf(String.valueOf(value).trim());
        } catch (NumberFormatException ex) {
            throw new IllegalArgumentException(message);
        }
    }

    /**
     * 构造保持插入顺序的展示行，便于前端和测试稳定读取字段。
     */
    private Map<String, Object> row(Object... values) {
        Map<String, Object> data = new LinkedHashMap<>();
        for (int i = 0; i + 1 < values.length; i += 2) {
            data.put(String.valueOf(values[i]), values[i + 1]);
        }
        return data;
    }
}
