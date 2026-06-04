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
     * 创建经营目标，同一租户、周期、指标和维度只允许存在一个 active 目标。
     */
    public Map<String, Object> createGoal(Long tenantId, Long userId, Map<String, Object> body) {
        String metricCode = requiredString(body.get("metricCode"), "目标指标不能为空");
        String periodType = normalizePeriodType(optionalString(body.get("periodType"), "month"));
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

    private String normalizeDimensionType(String value) {
        if ("tenant".equals(value) || "department".equals(value) || "owner".equals(value)) {
            return value;
        }
        throw new IllegalArgumentException("目标维度不支持");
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
