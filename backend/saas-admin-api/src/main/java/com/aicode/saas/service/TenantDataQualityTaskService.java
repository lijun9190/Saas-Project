package com.aicode.saas.service;

import com.aicode.saas.module.audit.mapper.AuditLogMapper;
import com.aicode.saas.module.audit.model.AuditLog;
import com.aicode.saas.module.crm.mapper.CrmDataQualityTaskMapper;
import com.aicode.saas.module.crm.model.CrmDataQualityTask;
import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import com.baomidou.mybatisplus.core.conditions.update.UpdateWrapper;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.regex.Pattern;

/**
 * 租户数据质量治理任务服务，负责统一工作台查询、受控处理和安全预览。
 */
@Service
public class TenantDataQualityTaskService {
    private static final List<String> ALLOWED_STATUSES = Arrays.asList("pending", "resolved", "ignored");
    private static final Pattern SENSITIVE_FRAGMENT = Pattern.compile(
            "(?i)(storagekey|localpath|password|token|api[_-]?key|secret)\\s*[:=]\\s*[^,，;；\\s]+");
    private static final Pattern WINDOWS_PATH = Pattern.compile("(?i)[a-z]:\\\\[^,，;；\\s]+");

    private final ObjectProvider<CrmDataQualityTaskMapper> taskMapperProvider;
    private final ObjectProvider<AuditLogMapper> auditLogMapperProvider;

    /**
     * 注入统一治理任务依赖，处理动作统一写审计。
     */
    @Autowired
    public TenantDataQualityTaskService(ObjectProvider<CrmDataQualityTaskMapper> taskMapperProvider,
                                        ObjectProvider<AuditLogMapper> auditLogMapperProvider) {
        this.taskMapperProvider = taskMapperProvider;
        this.auditLogMapperProvider = auditLogMapperProvider;
    }

    /**
     * 查询数据质量工作台任务，普通成员只能查看本人负责的治理项。
     */
    public List<Map<String, Object>> tasks(Long tenantId, Long currentUserId, String roleCode, Map<String, Object> filters) {
        QueryWrapper<CrmDataQualityTask> query = new QueryWrapper<CrmDataQualityTask>().eq("tenant_id", tenantId);
        String status = optionalString(filters, "status");
        if (status != null) {
            if (!ALLOWED_STATUSES.contains(status)) {
                throw new IllegalArgumentException("数据质量任务状态不合法");
            }
            query.eq("status", status);
        }
        String issueType = optionalString(filters, "issueType");
        if (issueType != null) {
            query.eq("issue_type", issueType);
        }
        String objectType = optionalString(filters, "objectType");
        if (objectType != null) {
            query.eq("object_type", objectType);
        }
        Long ownerScope = ownerScope(currentUserId, roleCode, optionalLong(filters, "ownerUserId"));
        if (ownerScope != null) {
            query.eq("owner_user_id", ownerScope);
        }
        List<Map<String, Object>> rows = new ArrayList<>();
        List<CrmDataQualityTask> tasks = requireTaskMapper().selectList(query.orderByDesc("created_at"));
        if (tasks == null) {
            return rows;
        }
        for (CrmDataQualityTask task : tasks) {
            if (isVisibleTask(task, tenantId, ownerScope)) {
                rows.add(taskRow(task));
            }
        }
        return rows;
    }

    /**
     * 执行受控治理动作，只更新任务状态或负责人，不直接修改业务对象数据。
     */
    public Map<String, Object> handleTask(Long tenantId, Long actorUserId, String roleCode, Long taskId,
                                          Map<String, Object> body) {
        CrmDataQualityTask task = loadTask(tenantId, actorUserId, roleCode, taskId);
        String action = requiredString(body.get("action"), "治理动作不能为空");
        String remark = optionalString(body, "remark");
        UpdateWrapper<CrmDataQualityTask> update = new UpdateWrapper<CrmDataQualityTask>()
                .eq("tenant_id", tenantId).eq("id", taskId)
                .set("handled_by_user_id", actorUserId)
                .set("handled_at", LocalDateTime.now())
                .set("handle_remark", remark);
        String auditAction;
        if ("resolve".equals(action)) {
            update.set("status", "resolved");
            auditAction = "data_quality.resolved";
        } else if ("ignore".equals(action)) {
            update.set("status", "ignored");
            auditAction = "data_quality.ignored";
        } else if ("assign_owner".equals(action)) {
            Long ownerUserId = requiredLong(body.get("targetOwnerUserId"), "目标负责人不能为空");
            update.set("owner_user_id", ownerUserId);
            auditAction = "data_quality.assigned";
        } else {
            throw new IllegalArgumentException("治理动作不支持");
        }
        requireTaskMapper().update(null, update);
        writeAudit(tenantId, actorUserId, auditAction, "处理数据质量任务 " + taskId + " 动作 " + action);
        Map<String, Object> row = taskRow(task);
        if ("resolve".equals(action)) {
            row.put("status", "resolved");
        } else if ("ignore".equals(action)) {
            row.put("status", "ignored");
        } else {
            row.put("ownerUserId", requiredLong(body.get("targetOwnerUserId"), "目标负责人不能为空"));
        }
        row.put("handleRecords", Arrays.asList(handleRecord(actorUserId, action, remark)));
        return row;
    }

    /**
     * 返回安全合并预览，只说明候选和主记录，不执行任何删除或合并。
     */
    public Map<String, Object> mergePreview(Long tenantId, Long actorUserId, String roleCode, Long taskId,
                                            List<Long> candidateObjectIds, Long primaryObjectId) {
        CrmDataQualityTask task = loadTask(tenantId, actorUserId, roleCode, taskId);
        if (candidateObjectIds == null || candidateObjectIds.size() < 2) {
            throw new IllegalArgumentException("合并预览至少需要两个候选对象");
        }
        if (primaryObjectId == null || !candidateObjectIds.contains(primaryObjectId)) {
            throw new IllegalArgumentException("主记录必须来自候选对象");
        }
        return row("taskId", taskId, "objectType", task.getObjectType(), "previewOnly", true,
                "autoMerged", false, "candidateObjectIds", candidateObjectIds,
                "primaryObjectId", primaryObjectId,
                "blockedActions", Arrays.asList("不会自动删除", "不会自动覆盖字段", "不会自动合并联系人"));
    }

    private CrmDataQualityTask loadTask(Long tenantId, Long actorUserId, String roleCode, Long taskId) {
        CrmDataQualityTask task = requireTaskMapper().selectOne(new QueryWrapper<CrmDataQualityTask>()
                .eq("tenant_id", tenantId).eq("id", taskId));
        if (task == null || !tenantId.equals(task.getTenantId())) {
            throw new IllegalArgumentException("数据质量任务不存在");
        }
        Long ownerScope = "member".equals(roleCode) ? actorUserId : null;
        if (ownerScope != null && !ownerScope.equals(task.getOwnerUserId())) {
            throw new IllegalArgumentException("无权处理该数据质量任务");
        }
        return task;
    }

    private boolean isVisibleTask(CrmDataQualityTask task, Long tenantId, Long ownerScope) {
        return task != null && tenantId.equals(task.getTenantId())
                && (ownerScope == null || ownerScope.equals(task.getOwnerUserId()));
    }

    private Map<String, Object> taskRow(CrmDataQualityTask task) {
        return row("id", task.getId(), "ruleCode", task.getRuleCode(), "issueType", task.getIssueType(),
                "issueLabel", task.getIssueLabel(), "objectType", task.getObjectType(),
                "objectId", task.getObjectId(), "ownerUserId", task.getOwnerUserId(),
                "fieldCode", task.getFieldCode(), "issueSummary", sanitize(task.getIssueSummary()),
                "suggestedAction", task.getSuggestedAction(), "status", task.getStatus(),
                "sourceType", task.getSourceType(), "sourceId", task.getSourceId(),
                "sourceLineNumber", task.getSourceLineNumber(),
                "handleRecords", task.getHandledByUserId() == null ? new ArrayList<Map<String, Object>>()
                        : Arrays.asList(handleRecord(task.getHandledByUserId(), task.getStatus(), task.getHandleRemark())),
                "routePath", routePath(task));
    }

    private String routePath(CrmDataQualityTask task) {
        if ("customer".equals(task.getObjectType())) {
            return "/tenant/crm/customers?customerId=" + task.getObjectId();
        }
        if ("lead".equals(task.getObjectType())) {
            return "/tenant/crm/leads?leadId=" + task.getObjectId();
        }
        if ("opportunity".equals(task.getObjectType())) {
            return "/tenant/crm/opportunities?opportunityId=" + task.getObjectId();
        }
        return "/tenant/crm/data-quality?taskId=" + task.getId();
    }

    private Map<String, Object> handleRecord(Long actorUserId, String action, String remark) {
        return row("actorUserId", actorUserId, "action", action, "remark", sanitize(remark),
                "handledAt", LocalDateTime.now());
    }

    private String sanitize(String value) {
        if (value == null) {
            return null;
        }
        String sanitized = SENSITIVE_FRAGMENT.matcher(value).replaceAll("[已隐藏]");
        return WINDOWS_PATH.matcher(sanitized).replaceAll("[已隐藏路径]");
    }

    private Long ownerScope(Long currentUserId, String roleCode, Long requestedOwnerUserId) {
        return "member".equals(roleCode) ? currentUserId : requestedOwnerUserId;
    }

    private String requiredString(Object value, String message) {
        if (value == null || String.valueOf(value).trim().isEmpty()) {
            throw new IllegalArgumentException(message);
        }
        return String.valueOf(value).trim();
    }

    private Long requiredLong(Object value, String message) {
        Long parsed = value == null || String.valueOf(value).trim().isEmpty() ? null : Long.valueOf(String.valueOf(value));
        if (parsed == null) {
            throw new IllegalArgumentException(message);
        }
        return parsed;
    }

    private Long optionalLong(Map<String, Object> filters, String key) {
        String value = optionalString(filters, key);
        return value == null ? null : Long.valueOf(value);
    }

    private String optionalString(Map<String, Object> filters, String key) {
        if (filters == null || filters.get(key) == null || String.valueOf(filters.get(key)).trim().isEmpty()) {
            return null;
        }
        return String.valueOf(filters.get(key)).trim();
    }

    private void writeAudit(Long tenantId, Long actorUserId, String action, String detail) {
        AuditLogMapper mapper = auditLogMapperProvider == null ? null : auditLogMapperProvider.getIfAvailable();
        if (mapper != null) {
            mapper.insert(new AuditLog(null, tenantId, actorUserId, action, detail));
        }
    }

    private CrmDataQualityTaskMapper requireTaskMapper() {
        CrmDataQualityTaskMapper mapper = taskMapperProvider == null ? null : taskMapperProvider.getIfAvailable();
        if (mapper == null) {
            throw new IllegalStateException("数据质量任务组件不可用");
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
