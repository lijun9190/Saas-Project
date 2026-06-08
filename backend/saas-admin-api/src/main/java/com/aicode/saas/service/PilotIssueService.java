package com.aicode.saas.service;

import com.aicode.saas.module.audit.mapper.AuditLogMapper;
import com.aicode.saas.module.tenant.mapper.PilotIssueHistoryMapper;
import com.aicode.saas.module.tenant.mapper.PilotIssueMapper;
import com.aicode.saas.module.tenant.mapper.TenantMapper;
import com.aicode.saas.module.tenant.model.PilotIssue;
import com.aicode.saas.module.tenant.model.PilotIssueHistory;
import com.aicode.saas.module.tenant.model.Tenant;
import com.aicode.saas.service.support.PilotFeedbackIssueValidator;
import com.aicode.saas.service.support.PlatformAuditWriter;
import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * 试点问题服务，负责平台运营登记和查询试点问题基础记录。
 */
@Service
public class PilotIssueService {
    private final ObjectProvider<TenantMapper> tenantMapperProvider;
    private final ObjectProvider<PilotIssueMapper> issueMapperProvider;
    private final ObjectProvider<PilotIssueHistoryMapper> historyMapperProvider;
    private final PlatformAuditWriter platformAuditWriter;
    private final RbacPermissionService rbacPermissionService;

    /**
     * 注入问题服务依赖，租户校验、平台权限和审计写入由服务层统一处理。
     */
    public PilotIssueService(ObjectProvider<TenantMapper> tenantMapperProvider,
                             ObjectProvider<PilotIssueMapper> issueMapperProvider,
                             ObjectProvider<AuditLogMapper> auditLogMapperProvider,
                             RbacPermissionService rbacPermissionService) {
        this(tenantMapperProvider, issueMapperProvider, null, auditLogMapperProvider, rbacPermissionService);
    }

    /**
     * 注入问题处理历史依赖，状态流转必须写入独立历史表。
     */
    @Autowired
    public PilotIssueService(ObjectProvider<TenantMapper> tenantMapperProvider,
                             ObjectProvider<PilotIssueMapper> issueMapperProvider,
                             ObjectProvider<PilotIssueHistoryMapper> historyMapperProvider,
                             ObjectProvider<AuditLogMapper> auditLogMapperProvider,
                             RbacPermissionService rbacPermissionService) {
        this.tenantMapperProvider = tenantMapperProvider;
        this.issueMapperProvider = issueMapperProvider;
        this.historyMapperProvider = historyMapperProvider;
        this.platformAuditWriter = new PlatformAuditWriter(auditLogMapperProvider);
        this.rbacPermissionService = rbacPermissionService;
    }

    /**
     * 平台运营登记试点问题，基础文本命中敏感凭据或连接串时直接拒绝落库。
     */
    @Transactional(rollbackFor = Exception.class)
    public Map<String, Object> createIssue(Long actorUserId, String actorRoleScope, String actorRoleCode,
                                           Long tenantId, Map<String, Object> body) {
        requirePlatformTenantManagePermission(actorRoleScope, actorRoleCode);
        Tenant tenant = requireTenant(tenantId);
        PilotIssue issue = new PilotIssue(null, tenant.getId(), actorUserId,
                text(body, "source", "来源不能为空", 64),
                PilotFeedbackIssueValidator.category(PilotFeedbackIssueValidator.firstPresent(body, "category")),
                PilotFeedbackIssueValidator.priority(PilotFeedbackIssueValidator.firstPresent(body, "priority")),
                PilotFeedbackIssueValidator.severity(PilotFeedbackIssueValidator.firstPresent(body, "severity")),
                PilotFeedbackIssueValidator.status(PilotFeedbackIssueValidator.firstPresent(body, "status")),
                text(body, "title", "标题不能为空", 160),
                text(body, "description", "描述不能为空", 2000),
                text(body, "relatedModule", "关联模块不能为空", 64));
        issue.markHandling(
                PilotFeedbackIssueValidator.optionalLong(PilotFeedbackIssueValidator.firstPresent(body, "ownerUserId"),
                        "负责人不合法"),
                PilotFeedbackIssueValidator.optionalBoolean(PilotFeedbackIssueValidator.firstPresent(body,
                        "blockingPilot")),
                PilotFeedbackIssueValidator.optionalLong(PilotFeedbackIssueValidator.firstPresent(body,
                        "duplicateOfIssueId"), "重复问题编号不合法"),
                PilotFeedbackIssueValidator.optionalSafeText(PilotFeedbackIssueValidator.firstPresent(body,
                        "processingRemark"), 1000),
                PilotFeedbackIssueValidator.optionalSafeText(PilotFeedbackIssueValidator.firstPresent(body,
                        "closeReason"), 500));
        requireIssueMapper().insert(issue);
        platformAuditWriter.write(actorUserId, "pilot_issue.created",
                "登记试点问题 tenantId=" + tenant.getId() + "，category=" + issue.getCategory()
                        + "，severity=" + issue.getSeverity());
        return issueRow(issue);
    }

    /**
     * 更新试点问题处理字段，状态变更写入处理历史，重复问题只建立关联不自动合并。
     */
    @Transactional(rollbackFor = Exception.class)
    public Map<String, Object> updateIssueHandling(Long actorUserId, String actorRoleScope, String actorRoleCode,
                                                   Long tenantId, Long issueId, Map<String, Object> body) {
        requirePlatformTenantManagePermission(actorRoleScope, actorRoleCode);
        Tenant tenant = requireTenant(tenantId);
        PilotIssue issue = requireTenantIssue(tenant.getId(), issueId);
        String previousStatus = issue.getStatus();
        String priority = optionalEnum(PilotFeedbackIssueValidator.firstPresent(body, "priority"),
                issue.getPriority(), "priority");
        String status = optionalEnum(PilotFeedbackIssueValidator.firstPresent(body, "status"),
                issue.getStatus(), "status");
        String processingRemark = PilotFeedbackIssueValidator.optionalSafeText(
                PilotFeedbackIssueValidator.firstPresent(body, "processingRemark", "remark"), 1000);
        String closeReason = PilotFeedbackIssueValidator.optionalSafeText(
                PilotFeedbackIssueValidator.firstPresent(body, "closeReason"), 500);
        if ("closed".equals(status) && closeReason == null) {
            throw new IllegalArgumentException("关闭原因不能为空");
        }
        issue.updateHandling(priority, status,
                PilotFeedbackIssueValidator.optionalLong(PilotFeedbackIssueValidator.firstPresent(body,
                        "ownerUserId"), "负责人不合法"),
                PilotFeedbackIssueValidator.optionalBoolean(PilotFeedbackIssueValidator.firstPresent(body,
                        "blockingPilot")),
                PilotFeedbackIssueValidator.optionalLong(PilotFeedbackIssueValidator.firstPresent(body,
                        "duplicateOfIssueId"), "重复问题编号不合法"),
                processingRemark, closeReason);
        requireIssueMapper().updateById(issue);
        if (!previousStatus.equals(status)) {
            requireHistoryMapper().insert(new PilotIssueHistory(null, issue.getId(), tenant.getId(),
                    previousStatus, status, actorUserId, processingRemark));
        }
        platformAuditWriter.write(actorUserId, "pilot_issue.handling_updated",
                "更新试点问题处理状态 tenantId=" + tenant.getId() + "，issueId=" + issue.getId()
                        + "，fromStatus=" + previousStatus + "，toStatus=" + status);
        return issueRow(issue);
    }

    /**
     * 查询租户问题列表，只返回问题处理字段，不展开租户业务明细。
     */
    public List<Map<String, Object>> issueRows(String actorRoleScope, String actorRoleCode, Long tenantId) {
        requirePlatformTenantManagePermission(actorRoleScope, actorRoleCode);
        Tenant tenant = requireTenant(tenantId);
        List<PilotIssue> issues = requireIssueMapper().selectList(new QueryWrapper<PilotIssue>()
                .eq("tenant_id", tenant.getId())
                .orderByDesc("created_at"));
        List<Map<String, Object>> rows = new ArrayList<>();
        if (issues != null) {
            for (PilotIssue issue : issues) {
                rows.add(issueRow(issue));
            }
        }
        return rows;
    }

    /**
     * 读取安全文本字段，统一拒绝明显敏感信息。
     */
    private String text(Map<String, Object> body, String key, String message, int limit) {
        return PilotFeedbackIssueValidator.requiredSafeText(PilotFeedbackIssueValidator.firstPresent(body, key),
                message, limit);
    }

    /**
     * 校验调用者必须来自平台后台，并具备平台租户管理权限。
     */
    private void requirePlatformTenantManagePermission(String actorRoleScope, String actorRoleCode) {
        if (!"platform".equals(PilotFeedbackIssueValidator.optionalString(actorRoleScope))) {
            throw new AccessDeniedException("当前角色无权登记试点问题");
        }
        if (rbacPermissionService == null) {
            throw new IllegalStateException("权限服务不可用");
        }
        rbacPermissionService.requirePermission("platform", PilotFeedbackIssueValidator.optionalString(actorRoleCode),
                "platform.tenant.manage");
    }

    /**
     * 查询并校验目标租户存在，问题记录必须绑定真实企业租户。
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
     * 查询并校验问题记录属于当前租户，防止跨租户更新处理状态。
     */
    private PilotIssue requireTenantIssue(Long tenantId, Long issueId) {
        if (issueId == null) {
            throw new IllegalArgumentException("问题ID不能为空");
        }
        PilotIssue issue = requireIssueMapper().selectById(issueId);
        if (issue == null) {
            throw new IllegalArgumentException("问题记录不存在");
        }
        if (!tenantId.equals(issue.getTenantId())) {
            throw new AccessDeniedException("无权处理其他租户的问题");
        }
        return issue;
    }

    /**
     * 读取可选枚举值，未传入时保留原值。
     */
    private String optionalEnum(Object value, String currentValue, String enumType) {
        if (value == null) {
            return currentValue;
        }
        if ("priority".equals(enumType)) {
            return PilotFeedbackIssueValidator.priority(value);
        }
        return PilotFeedbackIssueValidator.status(value);
    }

    /**
     * 获取租户 Mapper，问题必须绑定真实企业租户。
     */
    private TenantMapper requireTenantMapper() {
        TenantMapper mapper = tenantMapperProvider.getIfAvailable();
        if (mapper == null) {
            throw new IllegalStateException("租户查询组件不可用");
        }
        return mapper;
    }

    /**
     * 获取问题 Mapper，问题记录必须真实落库形成可追踪记录。
     */
    private PilotIssueMapper requireIssueMapper() {
        PilotIssueMapper mapper = issueMapperProvider.getIfAvailable();
        if (mapper == null) {
            throw new IllegalStateException("试点问题组件不可用");
        }
        return mapper;
    }

    /**
     * 获取问题处理历史 Mapper，状态变更必须真实落库形成可追溯记录。
     */
    private PilotIssueHistoryMapper requireHistoryMapper() {
        PilotIssueHistoryMapper mapper = historyMapperProvider == null ? null : historyMapperProvider.getIfAvailable();
        if (mapper == null) {
            throw new IllegalStateException("试点问题处理历史组件不可用");
        }
        return mapper;
    }

    /**
     * 将问题模型转换为平台展示字段。
     */
    private Map<String, Object> issueRow(PilotIssue issue) {
        return row(
                "id", issue.getId(),
                "tenantId", issue.getTenantId(),
                "submittedByUserId", issue.getSubmittedByUserId(),
                "source", issue.getSource(),
                "category", issue.getCategory(),
                "priority", issue.getPriority(),
                "severity", issue.getSeverity(),
                "status", issue.getStatus(),
                "title", issue.getTitle(),
                "description", issue.getDescription(),
                "relatedModule", issue.getRelatedModule(),
                "ownerUserId", issue.getOwnerUserId(),
                "blockingPilot", issue.getBlockingPilot(),
                "duplicateOfIssueId", issue.getDuplicateOfIssueId(),
                "processingRemark", issue.getProcessingRemark(),
                "closeReason", issue.getCloseReason(),
                "createdAt", issue.getCreatedAt(),
                "updatedAt", issue.getUpdatedAt()
        );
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
