package com.aicode.saas.service;

import com.aicode.saas.module.audit.mapper.AuditLogMapper;
import com.aicode.saas.module.crm.mapper.TenantImportJobMapper;
import com.aicode.saas.module.crm.model.TenantImportJob;
import com.aicode.saas.module.tenant.mapper.PilotFeedbackMapper;
import com.aicode.saas.module.tenant.mapper.PilotIssueMapper;
import com.aicode.saas.module.tenant.mapper.PilotTenantAcceptanceHistoryMapper;
import com.aicode.saas.module.tenant.mapper.PilotTenantAcceptanceStateMapper;
import com.aicode.saas.module.tenant.mapper.TenantMapper;
import com.aicode.saas.module.tenant.model.PilotFeedback;
import com.aicode.saas.module.tenant.model.PilotIssue;
import com.aicode.saas.module.tenant.model.PilotTenantAcceptanceHistory;
import com.aicode.saas.module.tenant.model.PilotTenantAcceptanceState;
import com.aicode.saas.module.tenant.model.Tenant;
import com.aicode.saas.service.support.PilotFeedbackIssueValidator;
import com.aicode.saas.service.support.PlatformAuditWriter;
import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * 试点租户验收服务，聚合试点验收所需的阻塞问题和后续验收指标。
 */
@Service
public class PilotTenantAcceptanceService {
    private final ObjectProvider<TenantMapper> tenantMapperProvider;
    private final ObjectProvider<PilotIssueMapper> issueMapperProvider;
    private final ObjectProvider<PilotFeedbackMapper> feedbackMapperProvider;
    private final ObjectProvider<TenantImportJobMapper> importJobMapperProvider;
    private final ObjectProvider<PlatformTenantUsageHealthService> usageHealthServiceProvider;
    private final ObjectProvider<PilotTenantAcceptanceStateMapper> acceptanceStateMapperProvider;
    private final ObjectProvider<PilotTenantAcceptanceHistoryMapper> acceptanceHistoryMapperProvider;
    private final PlatformAuditWriter platformAuditWriter;
    private final RbacPermissionService rbacPermissionService;

    /**
     * 注入验收服务依赖，租户校验、问题查询和平台权限由服务层统一处理。
     */
    public PilotTenantAcceptanceService(ObjectProvider<TenantMapper> tenantMapperProvider,
                                        ObjectProvider<PilotIssueMapper> issueMapperProvider,
                                        RbacPermissionService rbacPermissionService) {
        this(tenantMapperProvider, issueMapperProvider, null, null, null, null, null, null, rbacPermissionService);
    }

    /**
     * 注入验收指标完整依赖，指标聚合只返回计数、枚举和建议，不返回租户业务明细。
     */
    @Autowired
    public PilotTenantAcceptanceService(ObjectProvider<TenantMapper> tenantMapperProvider,
                                        ObjectProvider<PilotIssueMapper> issueMapperProvider,
                                        ObjectProvider<PilotFeedbackMapper> feedbackMapperProvider,
                                        ObjectProvider<TenantImportJobMapper> importJobMapperProvider,
                                        ObjectProvider<PlatformTenantUsageHealthService> usageHealthServiceProvider,
                                        ObjectProvider<PilotTenantAcceptanceStateMapper> acceptanceStateMapperProvider,
                                        ObjectProvider<PilotTenantAcceptanceHistoryMapper> acceptanceHistoryMapperProvider,
                                        ObjectProvider<AuditLogMapper> auditLogMapperProvider,
                                        RbacPermissionService rbacPermissionService) {
        this.tenantMapperProvider = tenantMapperProvider;
        this.issueMapperProvider = issueMapperProvider;
        this.feedbackMapperProvider = feedbackMapperProvider;
        this.importJobMapperProvider = importJobMapperProvider;
        this.usageHealthServiceProvider = usageHealthServiceProvider;
        this.acceptanceStateMapperProvider = acceptanceStateMapperProvider;
        this.acceptanceHistoryMapperProvider = acceptanceHistoryMapperProvider;
        this.platformAuditWriter = new PlatformAuditWriter(auditLogMapperProvider);
        this.rbacPermissionService = rbacPermissionService;
    }

    /**
     * 查询试点验收阻塞问题摘要，只返回问题状态和处理字段，不展示租户业务明细。
     */
    public Map<String, Object> blockingIssueSummary(String actorRoleScope, String actorRoleCode, Long tenantId) {
        requirePlatformTenantManagePermission(actorRoleScope, actorRoleCode);
        Tenant tenant = requireTenant(tenantId);
        List<PilotIssue> issues = requireIssueMapper().selectList(new QueryWrapper<PilotIssue>()
                .eq("tenant_id", tenant.getId())
                .eq("blocking_pilot", true)
                .notIn("status", "resolved", "closed")
                .orderByDesc("created_at"));
        List<Map<String, Object>> rows = issueRows(issues);
        return row(
                "tenantId", tenant.getId(),
                "tenantName", tenant.getName(),
                "blockingIssueCount", rows.size(),
                "blockingIssues", rows
        );
    }

    /**
     * 构建试点验收指标摘要，聚合活跃度、核心流程、导入、报表、反馈、问题和健康状态。
     */
    public Map<String, Object> acceptanceMetrics(String actorRoleScope, String actorRoleCode, Long tenantId) {
        requirePlatformTenantManagePermission(actorRoleScope, actorRoleCode);
        Tenant tenant = requireTenant(tenantId);
        Map<String, Object> usage = usageHealthRow(actorRoleScope, actorRoleCode, tenant.getId());
        long feedbackCount = countFeedbacks(tenant.getId());
        long blockingIssueCount = countBlockingIssues(tenant.getId());
        long openIssueCount = countOpenIssues(tenant.getId());
        long completedImportCount = countCompletedImports(tenant.getId());
        long failedImportCount = countFailedImports(tenant.getId());
        long reportUsageCount = metricNumber(usage.get("reportViewCount")) + metricNumber(usage.get("reportExportCount"));
        long coreFlowUsageCount = metricNumber(usage.get("customerCount")) + metricNumber(usage.get("opportunityCount"))
                + metricNumber(usage.get("contractCount")) + metricNumber(usage.get("ticketCount"))
                + metricNumber(usage.get("automationTriggerCount"));
        String suggestion = acceptanceSuggestion(usage, completedImportCount, failedImportCount,
                blockingIssueCount, reportUsageCount, coreFlowUsageCount);

        return row(
                "tenantId", tenant.getId(),
                "activitySummary", row(
                        "recentLoginCount", metricNumber(usage.get("recentLoginCount")),
                        "recentUsageCount", metricNumber(usage.get("recentUsageCount")),
                        "activityTrend", optionalString(usage.get("activityTrend"))
                ),
                "coreFlowSummary", row(
                        "customerCount", metricNumber(usage.get("customerCount")),
                        "opportunityCount", metricNumber(usage.get("opportunityCount")),
                        "contractCount", metricNumber(usage.get("contractCount")),
                        "ticketCount", metricNumber(usage.get("ticketCount")),
                        "automationTriggerCount", metricNumber(usage.get("automationTriggerCount")),
                        "coreFlowUsageCount", coreFlowUsageCount
                ),
                "importSummary", row(
                        "completedImportCount", completedImportCount,
                        "failedImportCount", failedImportCount,
                        "importCompletionStatus", importCompletionStatus(completedImportCount, failedImportCount)
                ),
                "reportSummary", row(
                        "reportViewCount", metricNumber(usage.get("reportViewCount")),
                        "reportExportCount", metricNumber(usage.get("reportExportCount")),
                        "reportUsageCount", reportUsageCount
                ),
                "feedbackSummary", row("feedbackCount", feedbackCount),
                "issueSummary", row(
                        "blockingIssueCount", blockingIssueCount,
                        "openIssueCount", openIssueCount
                ),
                "healthStatus", optionalString(usage.get("healthLevel")),
                "acceptanceSuggestion", suggestion,
                "suggestedActions", suggestedActions(suggestion)
        );
    }

    /**
     * 更新试点租户验收状态，状态变更写入当前状态、历史表和平台审计。
     */
    @Transactional(rollbackFor = Exception.class)
    public Map<String, Object> updateAcceptanceStatus(Long actorUserId, String actorRoleScope, String actorRoleCode,
                                                      Long tenantId, Map<String, Object> body) {
        requirePlatformTenantManagePermission(actorRoleScope, actorRoleCode);
        Tenant tenant = requireTenant(tenantId);
        String targetStatus = acceptanceStatus(firstPresent(body, "status", "acceptanceStatus"));
        Long ownerUserId = requiredLong(firstPresent(body, "acceptanceOwnerUserId", "ownerUserId"),
                "验收负责人不能为空");
        LocalDateTime acceptanceAt = acceptanceAt(firstPresent(body, "acceptanceAt"));
        String conclusion = PilotFeedbackIssueValidator.requiredSafeText(firstPresent(body, "conclusion"),
                "验收结论不能为空", 500);
        String remark = PilotFeedbackIssueValidator.optionalSafeText(firstPresent(body, "remark"), 1000);
        if (remark == null) {
            remark = "";
        }
        PilotTenantAcceptanceStateMapper stateMapper = requireAcceptanceStateMapper();
        PilotTenantAcceptanceState state = stateMapper.selectOne(new QueryWrapper<PilotTenantAcceptanceState>()
                .eq("tenant_id", tenant.getId())
                .last("limit 1"));
        String previousStatus = state == null ? null : state.getAcceptanceStatus();
        if (state == null) {
            state = new PilotTenantAcceptanceState(null, tenant.getId(), targetStatus, ownerUserId,
                    acceptanceAt, conclusion, remark, actorUserId);
            stateMapper.insert(state);
        } else {
            state.updateStatus(targetStatus, ownerUserId, acceptanceAt, conclusion, remark, actorUserId);
            stateMapper.updateById(state);
        }
        requireAcceptanceHistoryMapper().insert(new PilotTenantAcceptanceHistory(null, tenant.getId(),
                previousStatus, targetStatus, ownerUserId, state.getAcceptanceAt(), conclusion, remark, actorUserId));
        platformAuditWriter.write(actorUserId, "pilot_acceptance.status_changed",
                "更新试点验收状态 tenantId=" + tenant.getId() + "，fromStatus=" + previousStatus
                        + "，toStatus=" + targetStatus);
        return acceptanceStateRow(state);
    }

    /**
     * 将阻塞问题转换为验收看板字段，避免泄露客户、合同或附件明细。
     */
    private List<Map<String, Object>> issueRows(List<PilotIssue> issues) {
        List<Map<String, Object>> rows = new ArrayList<>();
        if (issues == null) {
            return rows;
        }
        for (PilotIssue issue : issues) {
            if (issue == null) {
                continue;
            }
            rows.add(row(
                    "id", issue.getId(),
                    "tenantId", issue.getTenantId(),
                    "title", issue.getTitle(),
                    "priority", issue.getPriority(),
                    "severity", issue.getSeverity(),
                    "status", issue.getStatus(),
                    "relatedModule", issue.getRelatedModule(),
                    "ownerUserId", issue.getOwnerUserId(),
                    "createdAt", issue.getCreatedAt()
            ));
        }
        return rows;
    }

    /**
     * 将当前验收状态转换为前端展示字段。
     */
    private Map<String, Object> acceptanceStateRow(PilotTenantAcceptanceState state) {
        return row(
                "id", state.getId(),
                "tenantId", state.getTenantId(),
                "acceptanceStatus", state.getAcceptanceStatus(),
                "acceptanceOwnerUserId", state.getAcceptanceOwnerUserId(),
                "acceptanceAt", state.getAcceptanceAt(),
                "conclusion", state.getConclusion(),
                "remark", state.getRemark(),
                "updatedByUserId", state.getUpdatedByUserId(),
                "updatedAt", state.getUpdatedAt()
        );
    }

    /**
     * 从平台使用健康度聚合中提取目标租户行，未找到时返回空聚合，避免误暴露租户名称。
     */
    private Map<String, Object> usageHealthRow(String actorRoleScope, String actorRoleCode, Long tenantId) {
        List<Map<String, Object>> rows = requireUsageHealthService().usageHealthRows(actorRoleScope, actorRoleCode);
        if (rows != null) {
            for (Map<String, Object> row : rows) {
                if (tenantId.equals(optionalLong(row.get("tenantId")))) {
                    return row;
                }
            }
        }
        return row("tenantId", tenantId, "healthLevel", "unknown", "activityTrend", "inactive");
    }

    /**
     * 统计试点反馈数量，只返回计数，不读取反馈描述明细。
     */
    private long countFeedbacks(Long tenantId) {
        return safeCount(requireFeedbackMapper().selectCount(new QueryWrapper<PilotFeedback>()
                .eq("tenant_id", tenantId)));
    }

    /**
     * 统计仍阻塞试点的问题数量，已关闭或已解决的问题不再阻塞验收。
     */
    private long countBlockingIssues(Long tenantId) {
        return safeCount(requireIssueMapper().selectCount(new QueryWrapper<PilotIssue>()
                .eq("tenant_id", tenantId)
                .eq("blocking_pilot", true)
                .notIn("status", "resolved", "closed")));
    }

    /**
     * 统计未关闭问题数量，作为验收风险判断的辅助信号。
     */
    private long countOpenIssues(Long tenantId) {
        return safeCount(requireIssueMapper().selectCount(new QueryWrapper<PilotIssue>()
                .eq("tenant_id", tenantId)
                .notIn("status", "resolved", "closed")));
    }

    /**
     * 统计成功或部分成功的导入任务，代表租户已完成基础数据导入动作。
     */
    private long countCompletedImports(Long tenantId) {
        return safeCount(requireImportJobMapper().selectCount(new QueryWrapper<TenantImportJob>()
                .eq("tenant_id", tenantId)
                .in("status", TenantImportJobService.STATUS_IMPORT_SUCCESS,
                        TenantImportJobService.STATUS_PARTIAL_SUCCESS)));
    }

    /**
     * 统计预检或正式导入失败任务，失败项会让验收建议进入修复后复验。
     */
    private long countFailedImports(Long tenantId) {
        return safeCount(requireImportJobMapper().selectCount(new QueryWrapper<TenantImportJob>()
                .eq("tenant_id", tenantId)
                .in("status", TenantImportJobService.STATUS_PREVIEW_FAILED,
                        TenantImportJobService.STATUS_IMPORT_FAILED)));
    }

    /**
     * 生成导入完成状态枚举，前端只需要展示状态和计数。
     */
    private String importCompletionStatus(long completedImportCount, long failedImportCount) {
        if (completedImportCount > 0 && failedImportCount == 0) {
            return "completed";
        }
        if (completedImportCount > 0) {
            return "partial";
        }
        if (failedImportCount > 0) {
            return "failed";
        }
        return "not_started";
    }

    /**
     * 根据聚合指标输出验收建议，建议只代表试点运营判断，不触发商业或生产动作。
     */
    private String acceptanceSuggestion(Map<String, Object> usage, long completedImportCount, long failedImportCount,
                                        long blockingIssueCount, long reportUsageCount, long coreFlowUsageCount) {
        String healthLevel = optionalString(usage.get("healthLevel"));
        long recentLoginCount = metricNumber(usage.get("recentLoginCount"));
        if (blockingIssueCount > 0 || failedImportCount > 0) {
            return "repair_then_review";
        }
        if ("high_risk".equals(healthLevel) && recentLoginCount <= 0 && coreFlowUsageCount <= 0) {
            return "pause_pilot";
        }
        if ("healthy".equals(healthLevel) && completedImportCount > 0
                && reportUsageCount > 0 && coreFlowUsageCount > 0) {
            return "ready_to_convert";
        }
        return "continue_pilot";
    }

    /**
     * 根据验收建议输出运营动作文案，保持和建议枚举一一对应。
     */
    private List<String> suggestedActions(String suggestion) {
        List<String> actions = new ArrayList<>();
        if ("ready_to_convert".equals(suggestion)) {
            actions.add("准备正式使用转换评估");
        } else if ("repair_then_review".equals(suggestion)) {
            actions.add("优先修复阻塞问题或导入失败项后复验");
        } else if ("pause_pilot".equals(suggestion)) {
            actions.add("暂停扩大试点并重新确认租户使用意愿");
        } else {
            actions.add("继续观察核心流程、报表和反馈趋势");
        }
        return actions;
    }

    /**
     * 校验调用者必须来自平台后台，并具备平台租户管理权限。
     */
    private void requirePlatformTenantManagePermission(String actorRoleScope, String actorRoleCode) {
        if (!"platform".equals(optionalString(actorRoleScope))) {
            throw new AccessDeniedException("当前角色无权访问试点验收");
        }
        if (rbacPermissionService == null) {
            throw new IllegalStateException("权限服务不可用");
        }
        rbacPermissionService.requirePermission("platform", optionalString(actorRoleCode), "platform.tenant.manage");
    }

    /**
     * 查询并校验目标租户存在，验收摘要必须绑定真实企业租户。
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
     * 将空白文本规整为空值，避免角色字段出现空字符串。
     */
    private String optionalString(Object value) {
        if (value == null) {
            return null;
        }
        String text = String.valueOf(value).trim();
        return text.isEmpty() ? null : text;
    }

    /**
     * 从请求体读取第一个存在的字段，兼容前端不同命名但不信任额外字段。
     */
    private Object firstPresent(Map<String, Object> body, String... keys) {
        if (body == null) {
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
     * 校验试点验收状态枚举，避免前后端口径不一致。
     */
    private String acceptanceStatus(Object value) {
        String status = optionalString(value);
        if ("not_started".equals(status) || "trial".equals(status) || "blocked".equals(status)
                || "pending_review".equals(status) || "accepted".equals(status) || "exited".equals(status)) {
            return status;
        }
        throw new IllegalArgumentException("验收状态不受支持");
    }

    /**
     * 读取必填 Long 字段，验收负责人等编号不能使用弱类型空值。
     */
    private Long requiredLong(Object value, String message) {
        Long number = optionalLong(value);
        if (number == null || number <= 0) {
            throw new IllegalArgumentException(message);
        }
        return number;
    }

    /**
     * 解析验收时间，缺失时使用当前时间作为本次状态变更的验收记录时间。
     */
    private LocalDateTime acceptanceAt(Object value) {
        if (value instanceof LocalDateTime) {
            return (LocalDateTime) value;
        }
        String text = optionalString(value);
        if (text == null) {
            return LocalDateTime.now();
        }
        try {
            return LocalDateTime.parse(text.replace(' ', 'T'));
        } catch (DateTimeParseException ex) {
            throw new IllegalArgumentException("验收时间格式不合法");
        }
    }

    /**
     * 将弱类型编号转换为 Long，用于匹配使用健康度聚合中的目标租户。
     */
    private Long optionalLong(Object value) {
        if (value instanceof Number) {
            return ((Number) value).longValue();
        }
        String text = optionalString(value);
        if (text == null) {
            return null;
        }
        try {
            return Long.parseLong(text);
        } catch (NumberFormatException ex) {
            return null;
        }
    }

    /**
     * 将弱类型计数字段转换为 long，避免聚合服务返回空值导致验收指标异常。
     */
    private long metricNumber(Object value) {
        Long number = optionalLong(value);
        return number == null ? 0L : number;
    }

    /**
     * 兼容 MyBatis-Plus 计数返回空值的边界情况。
     */
    private long safeCount(Long count) {
        return count == null ? 0L : count;
    }

    /**
     * 获取租户 Mapper，验收摘要必须绑定真实企业租户。
     */
    private TenantMapper requireTenantMapper() {
        TenantMapper mapper = tenantMapperProvider.getIfAvailable();
        if (mapper == null) {
            throw new IllegalStateException("租户查询组件不可用");
        }
        return mapper;
    }

    /**
     * 获取问题 Mapper，阻塞摘要必须读取真实问题记录。
     */
    private PilotIssueMapper requireIssueMapper() {
        PilotIssueMapper mapper = issueMapperProvider.getIfAvailable();
        if (mapper == null) {
            throw new IllegalStateException("试点问题组件不可用");
        }
        return mapper;
    }

    /**
     * 获取反馈 Mapper，验收指标需要统计试点反馈数量。
     */
    private PilotFeedbackMapper requireFeedbackMapper() {
        PilotFeedbackMapper mapper = feedbackMapperProvider == null ? null : feedbackMapperProvider.getIfAvailable();
        if (mapper == null) {
            throw new IllegalStateException("试点反馈组件不可用");
        }
        return mapper;
    }

    /**
     * 获取导入任务 Mapper，验收指标需要统计导入完成和失败情况。
     */
    private TenantImportJobMapper requireImportJobMapper() {
        TenantImportJobMapper mapper = importJobMapperProvider == null ? null : importJobMapperProvider.getIfAvailable();
        if (mapper == null) {
            throw new IllegalStateException("导入任务组件不可用");
        }
        return mapper;
    }

    /**
     * 获取平台使用健康度服务，验收指标复用既有聚合口径。
     */
    private PlatformTenantUsageHealthService requireUsageHealthService() {
        PlatformTenantUsageHealthService service = usageHealthServiceProvider == null
                ? null : usageHealthServiceProvider.getIfAvailable();
        if (service == null) {
            throw new IllegalStateException("租户使用健康度服务不可用");
        }
        return service;
    }

    /**
     * 获取试点验收状态 Mapper，状态流转必须持久化当前状态。
     */
    private PilotTenantAcceptanceStateMapper requireAcceptanceStateMapper() {
        PilotTenantAcceptanceStateMapper mapper = acceptanceStateMapperProvider == null
                ? null : acceptanceStateMapperProvider.getIfAvailable();
        if (mapper == null) {
            throw new IllegalStateException("试点验收状态组件不可用");
        }
        return mapper;
    }

    /**
     * 获取试点验收历史 Mapper，状态流转必须保存历史。
     */
    private PilotTenantAcceptanceHistoryMapper requireAcceptanceHistoryMapper() {
        PilotTenantAcceptanceHistoryMapper mapper = acceptanceHistoryMapperProvider == null
                ? null : acceptanceHistoryMapperProvider.getIfAvailable();
        if (mapper == null) {
            throw new IllegalStateException("试点验收历史组件不可用");
        }
        return mapper;
    }

    /**
     * 构造保持插入顺序的返回行，便于前端和单元测试稳定读取字段。
     */
    private Map<String, Object> row(Object... values) {
        Map<String, Object> data = new LinkedHashMap<>();
        for (int i = 0; i + 1 < values.length; i += 2) {
            data.put(String.valueOf(values[i]), values[i + 1]);
        }
        return data;
    }
}
