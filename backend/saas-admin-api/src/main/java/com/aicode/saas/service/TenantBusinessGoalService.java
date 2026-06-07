package com.aicode.saas.service;

import com.aicode.saas.module.audit.mapper.AuditLogMapper;
import com.aicode.saas.module.audit.model.AuditLog;
import com.aicode.saas.module.crm.mapper.BusinessGoalMapper;
import com.aicode.saas.module.crm.model.BusinessGoal;
import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * 租户经营目标服务，负责目标创建、查询和重复有效目标约束。
 */
@Service
public class TenantBusinessGoalService {
    private final ObjectProvider<BusinessGoalMapper> businessGoalMapperProvider;
    private final ObjectProvider<AuditLogMapper> auditLogMapperProvider;
    private TenantBusinessRuleConfigService tenantBusinessRuleConfigService;

    /**
     * 注入经营目标依赖，所有写入都以当前登录态租户和创建人为准。
     */
    @Autowired
    public TenantBusinessGoalService(ObjectProvider<BusinessGoalMapper> businessGoalMapperProvider,
                                     ObjectProvider<AuditLogMapper> auditLogMapperProvider) {
        this.businessGoalMapperProvider = businessGoalMapperProvider;
        this.auditLogMapperProvider = auditLogMapperProvider;
    }

    /**
     * 注入租户业务规则服务，用于新建经营目标时读取默认周期类型。
     */
    @Autowired(required = false)
    public void setTenantBusinessRuleConfigService(TenantBusinessRuleConfigService tenantBusinessRuleConfigService) {
        this.tenantBusinessRuleConfigService = tenantBusinessRuleConfigService;
    }

    /**
     * 创建经营目标，同一租户、周期、指标和维度只允许存在一个 active 目标。
     */
    public Map<String, Object> createGoal(Long tenantId, Long userId, Map<String, Object> body) {
        String metricCode = requiredString(body.get("metricCode"), "目标指标不能为空");
        String periodType = normalizePeriodType(optionalString(body.get("periodType"), defaultGoalPeriod(tenantId)));
        String periodKey = requiredString(body.get("periodKey"), "目标周期不能为空");
        String dimensionType = normalizeDimensionType(optionalString(body.get("dimensionType"), "tenant"));
        Long departmentId = "department".equals(dimensionType) ? requiredLong(body.get("departmentId"), "部门目标必须选择部门") : null;
        Long ownerUserId = "owner".equals(dimensionType) ? requiredLong(body.get("ownerUserId"), "负责人目标必须选择负责人") : null;
        Long targetValue = requiredLong(body.get("targetValue"), "目标值不能为空");
        ensureNoDuplicateActiveGoal(tenantId, metricCode, periodType, periodKey, dimensionType, departmentId, ownerUserId);

        BusinessGoal goal = new BusinessGoal(null, tenantId, metricCode, periodType, periodKey,
                dimensionType, departmentId, ownerUserId, targetValue, userId);
        requireBusinessGoalMapper().insert(goal);
        writeAudit(tenantId, userId, "business_goal.created", "创建经营目标 " + metricCode + " " + periodKey);
        return goalRow(goal);
    }

    /**
     * 查询当前租户经营目标，可按周期、指标和维度收敛。
     */
    public List<Map<String, Object>> goals(Long tenantId, Map<String, Object> params) {
        QueryWrapper<BusinessGoal> wrapper = new QueryWrapper<BusinessGoal>()
                .eq("tenant_id", tenantId)
                .eq("status", optionalString(params.get("status"), "active"))
                .orderByDesc("created_at");
        if (params.get("periodType") != null) {
            wrapper.eq("period_type", normalizePeriodType(String.valueOf(params.get("periodType"))));
        }
        if (params.get("periodKey") != null) {
            wrapper.eq("period_key", String.valueOf(params.get("periodKey")));
        }
        if (params.get("metricCode") != null) {
            wrapper.eq("metric_code", String.valueOf(params.get("metricCode")));
        }
        if (params.get("dimensionType") != null) {
            wrapper.eq("dimension_type", normalizeDimensionType(String.valueOf(params.get("dimensionType"))));
        }
        List<Map<String, Object>> result = new ArrayList<>();
        List<BusinessGoal> rows = requireBusinessGoalMapper().selectList(wrapper);
        if (rows == null) {
            return result;
        }
        for (BusinessGoal goal : rows) {
            if (goal != null && tenantId.equals(goal.getTenantId())) {
                result.add(goalRow(goal));
            }
        }
        return result;
    }

    /**
     * 更新经营目标，租户边界由已有目标归属校验，active 目标继续执行重复口径保护。
     */
    public Map<String, Object> updateGoal(Long tenantId, Long userId, Long goalId, Map<String, Object> body) {
        BusinessGoal existing = requireGoal(tenantId, goalId);
        String metricCode = optionalString(body.get("metricCode"), existing.getMetricCode());
        String periodType = normalizePeriodType(optionalString(body.get("periodType"), existing.getPeriodType()));
        String periodKey = optionalString(body.get("periodKey"), existing.getPeriodKey());
        String dimensionType = normalizeDimensionType(optionalString(body.get("dimensionType"), existing.getDimensionType()));
        Long departmentId = body.containsKey("departmentId") ? nullableLong(body.get("departmentId")) : existing.getDepartmentId();
        Long ownerUserId = body.containsKey("ownerUserId") ? nullableLong(body.get("ownerUserId")) : existing.getOwnerUserId();
        if ("tenant".equals(dimensionType)) {
            departmentId = null;
            ownerUserId = null;
        } else if ("department".equals(dimensionType)) {
            ownerUserId = null;
            if (departmentId == null) {
                throw new IllegalArgumentException("部门目标必须选择部门");
            }
        } else if ("owner".equals(dimensionType)) {
            departmentId = null;
            if (ownerUserId == null) {
                throw new IllegalArgumentException("负责人目标必须选择负责人");
            }
        }
        Long targetValue = body.containsKey("targetValue") ? requiredLong(body.get("targetValue"), "目标值不能为空") : existing.getTargetValue();
        if ("active".equals(existing.getStatus())) {
            ensureNoDuplicateActiveGoalExcept(tenantId, metricCode, periodType, periodKey, dimensionType,
                    departmentId, ownerUserId, existing.getId());
        }
        BusinessGoal updated = new BusinessGoal(existing.getId(), tenantId, metricCode, periodType, periodKey,
                dimensionType, departmentId, ownerUserId, targetValue, existing.getStatus(), existing.getCreatedBy());
        requireBusinessGoalMapper().updateById(updated);
        writeAudit(tenantId, userId, "business_goal.updated", "更新经营目标 " + metricCode + " " + periodKey);
        return goalRow(updated);
    }

    /**
     * 更新经营目标状态，停用不物理删除目标，便于后续复盘和审计。
     */
    public Map<String, Object> updateGoalStatus(Long tenantId, Long userId, Long goalId, String status) {
        BusinessGoal existing = requireGoal(tenantId, goalId);
        String normalizedStatus = normalizeStatus(status);
        BusinessGoal updated = new BusinessGoal(existing.getId(), tenantId, existing.getMetricCode(),
                existing.getPeriodType(), existing.getPeriodKey(), existing.getDimensionType(),
                existing.getDepartmentId(), existing.getOwnerUserId(), existing.getTargetValue(),
                normalizedStatus, existing.getCreatedBy());
        requireBusinessGoalMapper().updateById(updated);
        writeAudit(tenantId, userId, "business_goal.status_updated", "更新经营目标状态 " + normalizedStatus);
        return goalRow(updated);
    }

    /**
     * 重复目标校验必须包含租户、指标、周期、维度和 active 状态，避免同口径目标冲突。
     */
    private void ensureNoDuplicateActiveGoal(Long tenantId, String metricCode, String periodType, String periodKey,
                                             String dimensionType, Long departmentId, Long ownerUserId) {
        QueryWrapper<BusinessGoal> wrapper = new QueryWrapper<BusinessGoal>()
                .eq("tenant_id", tenantId)
                .eq("metric_code", metricCode)
                .eq("period_type", periodType)
                .eq("period_key", periodKey)
                .eq("dimension_type", dimensionType)
                .eq("status", "active");
        if (departmentId == null) {
            wrapper.isNull("department_id");
        } else {
            wrapper.eq("department_id", departmentId);
        }
        if (ownerUserId == null) {
            wrapper.isNull("owner_user_id");
        } else {
            wrapper.eq("owner_user_id", ownerUserId);
        }
        if (requireBusinessGoalMapper().selectOne(wrapper) != null) {
            throw new IllegalArgumentException("同一周期同一维度已存在有效经营目标");
        }
    }

    /**
     * 更新目标时排除自身后执行重复校验，避免同一个目标原样保存被误判重复。
     */
    private void ensureNoDuplicateActiveGoalExcept(Long tenantId, String metricCode, String periodType, String periodKey,
                                                   String dimensionType, Long departmentId, Long ownerUserId,
                                                   Long excludeGoalId) {
        QueryWrapper<BusinessGoal> wrapper = new QueryWrapper<BusinessGoal>()
                .eq("tenant_id", tenantId)
                .eq("metric_code", metricCode)
                .eq("period_type", periodType)
                .eq("period_key", periodKey)
                .eq("dimension_type", dimensionType)
                .eq("status", "active")
                .ne("id", excludeGoalId);
        if (departmentId == null) {
            wrapper.isNull("department_id");
        } else {
            wrapper.eq("department_id", departmentId);
        }
        if (ownerUserId == null) {
            wrapper.isNull("owner_user_id");
        } else {
            wrapper.eq("owner_user_id", ownerUserId);
        }
        if (requireBusinessGoalMapper().selectOne(wrapper) != null) {
            throw new IllegalArgumentException("同一周期同一维度已存在有效经营目标");
        }
    }

    /**
     * 读取并校验经营目标归属当前租户，避免跨租户编辑或停用。
     */
    private BusinessGoal requireGoal(Long tenantId, Long goalId) {
        BusinessGoal goal = requireBusinessGoalMapper().selectById(goalId);
        if (goal == null || !tenantId.equals(goal.getTenantId())) {
            throw new IllegalArgumentException("经营目标不存在");
        }
        return goal;
    }

    private Map<String, Object> goalRow(BusinessGoal goal) {
        return row("id", goal.getId(), "tenantId", goal.getTenantId(), "metricCode", goal.getMetricCode(),
                "periodType", goal.getPeriodType(), "periodKey", goal.getPeriodKey(),
                "dimensionType", goal.getDimensionType(), "departmentId", goal.getDepartmentId(),
                "ownerUserId", goal.getOwnerUserId(), "targetValue", goal.getTargetValue(),
                "status", goal.getStatus(), "createdBy", goal.getCreatedBy());
    }

    private String normalizePeriodType(String value) {
        if ("month".equals(value) || "quarter".equals(value)) {
            return value;
        }
        throw new IllegalArgumentException("目标周期类型不支持");
    }

    /**
     * 读取经营目标默认周期，规则服务缺失时沿用月度目标默认口径。
     */
    private String defaultGoalPeriod(Long tenantId) {
        if (tenantBusinessRuleConfigService == null) {
            return "month";
        }
        return tenantBusinessRuleConfigService.stringValue(tenantId, "default_goal_period");
    }

    private String normalizeDimensionType(String value) {
        if ("tenant".equals(value) || "department".equals(value) || "owner".equals(value)) {
            return value;
        }
        throw new IllegalArgumentException("目标维度不支持");
    }

    private String normalizeStatus(String value) {
        if ("active".equals(value) || "disabled".equals(value)) {
            return value;
        }
        throw new IllegalArgumentException("目标状态不支持");
    }

    private String requiredString(Object value, String message) {
        String text = optionalString(value, null);
        if (text == null) {
            throw new IllegalArgumentException(message);
        }
        return text;
    }

    private String optionalString(Object value, String fallback) {
        if (value == null || String.valueOf(value).trim().isEmpty()) {
            return fallback;
        }
        return String.valueOf(value).trim();
    }

    private Long requiredLong(Object value, String message) {
        if (value == null || String.valueOf(value).trim().isEmpty()) {
            throw new IllegalArgumentException(message);
        }
        return Long.valueOf(String.valueOf(value));
    }

    private Long nullableLong(Object value) {
        if (value == null || String.valueOf(value).trim().isEmpty()) {
            return null;
        }
        return Long.valueOf(String.valueOf(value));
    }

    private void writeAudit(Long tenantId, Long userId, String action, String detail) {
        AuditLogMapper mapper = auditLogMapperProvider == null ? null : auditLogMapperProvider.getIfAvailable();
        if (mapper != null) {
            mapper.insert(new AuditLog(null, tenantId, userId, action, detail));
        }
    }

    private BusinessGoalMapper requireBusinessGoalMapper() {
        BusinessGoalMapper mapper = businessGoalMapperProvider == null ? null : businessGoalMapperProvider.getIfAvailable();
        if (mapper == null) {
            throw new IllegalStateException("经营目标组件不可用");
        }
        return mapper;
    }

    private Map<String, Object> row(Object... values) {
        Map<String, Object> data = new LinkedHashMap<>();
        for (int i = 0; i < values.length; i += 2) {
            data.put(String.valueOf(values[i]), values[i + 1]);
        }
        return data;
    }
}
