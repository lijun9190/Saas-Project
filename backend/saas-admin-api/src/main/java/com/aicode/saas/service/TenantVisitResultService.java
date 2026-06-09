package com.aicode.saas.service;

import com.aicode.saas.module.audit.mapper.AuditLogMapper;
import com.aicode.saas.module.audit.model.AuditLog;
import com.aicode.saas.module.crm.mapper.FollowTaskMapper;
import com.aicode.saas.module.crm.mapper.VisitPlanMapper;
import com.aicode.saas.module.crm.mapper.VisitResultMapper;
import com.aicode.saas.module.crm.model.FollowTask;
import com.aicode.saas.module.crm.model.VisitPlan;
import com.aicode.saas.module.crm.model.VisitResult;
import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;

import java.time.LocalDateTime;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * 租户拜访结果服务，负责完成拜访、沉淀客户反馈并可生成下一步跟进任务。
 */
@Service
public class TenantVisitResultService {
    private final ObjectProvider<VisitPlanMapper> visitPlanMapperProvider;
    private final ObjectProvider<VisitResultMapper> visitResultMapperProvider;
    private final ObjectProvider<FollowTaskMapper> followTaskMapperProvider;
    private final ObjectProvider<AuditLogMapper> auditLogMapperProvider;
    private TenantActivitySyncService tenantActivitySyncService;

    /**
     * 注入拜访结果依赖，结果写入前必须确认计划属于当前租户和当前负责人范围。
     */
    @Autowired
    public TenantVisitResultService(ObjectProvider<VisitPlanMapper> visitPlanMapperProvider,
                                    ObjectProvider<VisitResultMapper> visitResultMapperProvider,
                                    ObjectProvider<FollowTaskMapper> followTaskMapperProvider,
                                    ObjectProvider<AuditLogMapper> auditLogMapperProvider) {
        this.visitPlanMapperProvider = visitPlanMapperProvider;
        this.visitResultMapperProvider = visitResultMapperProvider;
        this.followTaskMapperProvider = followTaskMapperProvider;
        this.auditLogMapperProvider = auditLogMapperProvider;
    }

    /**
     * 注入统一活动同步服务，拜访结果和后续任务写入后进入活动时间线。
     */
    @Autowired(required = false)
    public void setTenantActivitySyncService(TenantActivitySyncService tenantActivitySyncService) {
        this.tenantActivitySyncService = tenantActivitySyncService;
    }

    /**
     * 完成拜访并按需生成后续跟进任务。
     */
    public Map<String, Object> completeVisit(Long tenantId, Long actorUserId, String roleCode, Map<String, Object> body) {
        Long visitPlanId = longValue(body.get("visitPlanId"), "拜访计划ID不能为空");
        VisitPlan plan = requireVisitPlanMapper().selectOne(new QueryWrapper<VisitPlan>()
                .eq("tenant_id", tenantId).eq("id", visitPlanId));
        if (plan == null || ("member".equals(roleCode) && !actorUserId.equals(plan.getOwnerUserId()))) {
            throw new IllegalArgumentException("拜访计划不存在或不属于当前企业");
        }
        VisitResult result = new VisitResult(null, tenantId, visitPlanId, plan.getCustomerId(), plan.getOwnerUserId(),
                stringValue(body.get("resultSummary"), "拜访结果不能为空"),
                stringValue(body.get("customerFeedback"), "客户反馈不能为空"),
                stringValue(body.get("nextAction"), "下一步动作不能为空"),
                optionalDateTime(body.get("nextFollowAt")), actorUserId);
        requireVisitResultMapper().insert(result);
        syncVisitResult(result);
        if (Boolean.TRUE.equals(body.get("createFollowTask")) && result.getNextFollowAt() != null) {
            FollowTask followTask = new FollowTask(null, tenantId, plan.getOwnerUserId(), "customer",
                    plan.getCustomerId(), "拜访后跟进：" + result.getNextAction(),
                    result.getCustomerFeedback(), result.getNextFollowAt());
            requireFollowTaskMapper().insert(followTask);
            syncFollowTask(followTask, actorUserId);
        }
        writeAudit(tenantId, actorUserId, "visit_result.created", "完成拜访计划 " + visitPlanId);
        return row("id", result.getId(), "tenantId", tenantId, "visitPlanId", visitPlanId,
                "customerId", result.getCustomerId(), "resultSummary", result.getResultSummary(),
                "customerFeedback", result.getCustomerFeedback(), "nextAction", result.getNextAction(),
                "nextFollowAt", result.getNextFollowAt());
    }

    private VisitPlanMapper requireVisitPlanMapper() {
        VisitPlanMapper mapper = visitPlanMapperProvider == null ? null : visitPlanMapperProvider.getIfAvailable();
        if (mapper == null) {
            throw new IllegalStateException("拜访计划组件不可用");
        }
        return mapper;
    }

    /**
     * 同步拜访结果活动，组件缺失时保持拜访结果主流程兼容。
     */
    private void syncVisitResult(VisitResult result) {
        if (tenantActivitySyncService != null) {
            tenantActivitySyncService.syncVisitResult(result);
        }
    }

    /**
     * 同步拜访结果派生的后续任务活动，未创建任务时不写活动。
     */
    private void syncFollowTask(FollowTask followTask, Long actorUserId) {
        if (tenantActivitySyncService != null && followTask != null) {
            tenantActivitySyncService.syncFollowTask(followTask, actorUserId);
        }
    }

    private VisitResultMapper requireVisitResultMapper() {
        VisitResultMapper mapper = visitResultMapperProvider == null ? null : visitResultMapperProvider.getIfAvailable();
        if (mapper == null) {
            throw new IllegalStateException("拜访结果组件不可用");
        }
        return mapper;
    }

    private FollowTaskMapper requireFollowTaskMapper() {
        FollowTaskMapper mapper = followTaskMapperProvider == null ? null : followTaskMapperProvider.getIfAvailable();
        if (mapper == null) {
            throw new IllegalStateException("跟进任务组件不可用");
        }
        return mapper;
    }

    private void writeAudit(Long tenantId, Long actorUserId, String action, String detail) {
        AuditLogMapper mapper = auditLogMapperProvider == null ? null : auditLogMapperProvider.getIfAvailable();
        if (mapper != null) {
            mapper.insert(new AuditLog(null, tenantId, actorUserId, action, detail));
        }
    }

    private Long longValue(Object value, String message) {
        if (value == null || String.valueOf(value).trim().isEmpty()) {
            throw new IllegalArgumentException(message);
        }
        return Long.valueOf(String.valueOf(value).trim());
    }

    private LocalDateTime optionalDateTime(Object value) {
        return value == null || String.valueOf(value).trim().isEmpty() ? null : LocalDateTime.parse(String.valueOf(value).trim());
    }

    private String stringValue(Object value, String message) {
        if (value == null || String.valueOf(value).trim().isEmpty()) {
            throw new IllegalArgumentException(message);
        }
        return String.valueOf(value).trim();
    }

    private Map<String, Object> row(Object... values) {
        Map<String, Object> data = new LinkedHashMap<>();
        for (int i = 0; i < values.length; i += 2) {
            data.put(String.valueOf(values[i]), values[i + 1]);
        }
        return data;
    }
}
