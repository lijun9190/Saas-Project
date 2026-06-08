package com.aicode.saas.service;

import com.aicode.saas.module.audit.mapper.AuditLogMapper;
import com.aicode.saas.module.tenant.mapper.PilotFeedbackMapper;
import com.aicode.saas.module.tenant.mapper.TenantMapper;
import com.aicode.saas.module.tenant.model.PilotFeedback;
import com.aicode.saas.module.tenant.model.Tenant;
import com.aicode.saas.service.support.PilotFeedbackIssueValidator;
import com.aicode.saas.service.support.PlatformAuditWriter;
import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * 试点反馈服务，负责平台运营登记和查询试点客户反馈基础记录。
 */
@Service
public class PilotFeedbackService {
    private final ObjectProvider<TenantMapper> tenantMapperProvider;
    private final ObjectProvider<PilotFeedbackMapper> feedbackMapperProvider;
    private final PlatformAuditWriter platformAuditWriter;
    private final RbacPermissionService rbacPermissionService;

    /**
     * 注入反馈服务依赖，租户校验、平台权限和审计写入由服务层统一处理。
     */
    public PilotFeedbackService(ObjectProvider<TenantMapper> tenantMapperProvider,
                                ObjectProvider<PilotFeedbackMapper> feedbackMapperProvider,
                                ObjectProvider<AuditLogMapper> auditLogMapperProvider,
                                RbacPermissionService rbacPermissionService) {
        this.tenantMapperProvider = tenantMapperProvider;
        this.feedbackMapperProvider = feedbackMapperProvider;
        this.platformAuditWriter = new PlatformAuditWriter(auditLogMapperProvider);
        this.rbacPermissionService = rbacPermissionService;
    }

    /**
     * 平台运营代租户登记试点反馈，内容命中敏感凭据或连接串时直接拒绝落库。
     */
    @Transactional(rollbackFor = Exception.class)
    public Map<String, Object> createFeedback(Long actorUserId, String actorRoleScope, String actorRoleCode,
                                              Long tenantId, Map<String, Object> body) {
        requirePlatformTenantManagePermission(actorRoleScope, actorRoleCode);
        Tenant tenant = requireTenant(tenantId);
        PilotFeedback feedback = new PilotFeedback(null, tenant.getId(), actorUserId,
                text(body, "source", "来源不能为空", 64),
                PilotFeedbackIssueValidator.category(PilotFeedbackIssueValidator.firstPresent(body, "category")),
                PilotFeedbackIssueValidator.priority(PilotFeedbackIssueValidator.firstPresent(body, "priority")),
                PilotFeedbackIssueValidator.severity(PilotFeedbackIssueValidator.firstPresent(body, "severity")),
                PilotFeedbackIssueValidator.status(PilotFeedbackIssueValidator.firstPresent(body, "status")),
                text(body, "title", "标题不能为空", 160),
                text(body, "description", "描述不能为空", 2000),
                text(body, "relatedModule", "关联模块不能为空", 64));
        requireFeedbackMapper().insert(feedback);
        platformAuditWriter.write(actorUserId, "pilot_feedback.created",
                "登记试点反馈 tenantId=" + tenant.getId() + "，category=" + feedback.getCategory()
                        + "，priority=" + feedback.getPriority());
        return feedbackRow(feedback);
    }

    /**
     * 租户管理员站内提交试点反馈，租户编号只来自服务端登录态，不能由请求体覆盖。
     */
    @Transactional(rollbackFor = Exception.class)
    public Map<String, Object> submitTenantFeedback(Long actorUserId, Long actorTenantId, String actorRoleCode,
                                                    Map<String, Object> body) {
        requireTenantAdminRole(actorRoleCode);
        Tenant tenant = requireTenant(actorTenantId);
        PilotFeedback feedback = new PilotFeedback(null, tenant.getId(), actorUserId,
                "tenant_admin",
                PilotFeedbackIssueValidator.category(PilotFeedbackIssueValidator.firstPresent(body, "category")),
                PilotFeedbackIssueValidator.priority(PilotFeedbackIssueValidator.firstPresent(body, "priority")),
                PilotFeedbackIssueValidator.severity(PilotFeedbackIssueValidator.firstPresent(body, "severity")),
                "new",
                text(body, "title", "标题不能为空", 160),
                text(body, "description", "描述不能为空", 2000),
                text(body, "relatedModule", "关联模块不能为空", 64));
        requireFeedbackMapper().insert(feedback);
        platformAuditWriter.write(actorUserId, "pilot_feedback.tenant_submitted",
                "租户管理员提交试点反馈 tenantId=" + tenant.getId() + "，category=" + feedback.getCategory()
                        + "；不接外部工单或外部 IM");
        return feedbackRow(feedback);
    }

    /**
     * 查询租户反馈列表，第一版只返回反馈基础字段，不展开业务对象明细。
     */
    public List<Map<String, Object>> feedbackRows(String actorRoleScope, String actorRoleCode, Long tenantId) {
        requirePlatformTenantManagePermission(actorRoleScope, actorRoleCode);
        Tenant tenant = requireTenant(tenantId);
        List<PilotFeedback> feedbacks = requireFeedbackMapper().selectList(new QueryWrapper<PilotFeedback>()
                .eq("tenant_id", tenant.getId())
                .orderByDesc("created_at"));
        List<Map<String, Object>> rows = new ArrayList<>();
        if (feedbacks != null) {
            for (PilotFeedback feedback : feedbacks) {
                rows.add(feedbackRow(feedback));
            }
        }
        return rows;
    }

    /**
     * 租户侧查询本租户反馈列表，查询条件不接受外部租户编号。
     */
    public List<Map<String, Object>> tenantFeedbackRows(Long actorTenantId, String actorRoleCode) {
        requireTenantAdminRole(actorRoleCode);
        List<PilotFeedback> feedbacks = requireFeedbackMapper().selectList(new QueryWrapper<PilotFeedback>()
                .eq("tenant_id", actorTenantId)
                .orderByDesc("created_at"));
        List<Map<String, Object>> rows = new ArrayList<>();
        if (feedbacks != null) {
            for (PilotFeedback feedback : feedbacks) {
                rows.add(feedbackRow(feedback));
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
            throw new AccessDeniedException("当前角色无权登记试点反馈");
        }
        if (rbacPermissionService == null) {
            throw new IllegalStateException("权限服务不可用");
        }
        rbacPermissionService.requirePermission("platform", PilotFeedbackIssueValidator.optionalString(actorRoleCode),
                "platform.tenant.manage");
    }

    /**
     * 校验租户侧必须是管理员或所有者，普通成员不能提交试点反馈入口。
     */
    private void requireTenantAdminRole(String actorRoleCode) {
        String roleCode = PilotFeedbackIssueValidator.optionalString(actorRoleCode);
        if (!"admin".equals(roleCode) && !"owner".equals(roleCode)) {
            throw new AccessDeniedException("当前角色无权提交试点反馈");
        }
    }

    /**
     * 查询并校验目标租户存在，反馈记录必须绑定真实企业租户。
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
     * 获取租户 Mapper，反馈必须绑定真实企业租户。
     */
    private TenantMapper requireTenantMapper() {
        TenantMapper mapper = tenantMapperProvider.getIfAvailable();
        if (mapper == null) {
            throw new IllegalStateException("租户查询组件不可用");
        }
        return mapper;
    }

    /**
     * 获取反馈 Mapper，反馈记录必须真实落库形成可追踪记录。
     */
    private PilotFeedbackMapper requireFeedbackMapper() {
        PilotFeedbackMapper mapper = feedbackMapperProvider.getIfAvailable();
        if (mapper == null) {
            throw new IllegalStateException("试点反馈组件不可用");
        }
        return mapper;
    }

    /**
     * 将反馈模型转换为平台展示字段。
     */
    private Map<String, Object> feedbackRow(PilotFeedback feedback) {
        return row(
                "id", feedback.getId(),
                "tenantId", feedback.getTenantId(),
                "submittedByUserId", feedback.getSubmittedByUserId(),
                "source", feedback.getSource(),
                "category", feedback.getCategory(),
                "priority", feedback.getPriority(),
                "severity", feedback.getSeverity(),
                "status", feedback.getStatus(),
                "title", feedback.getTitle(),
                "description", feedback.getDescription(),
                "relatedModule", feedback.getRelatedModule(),
                "createdAt", feedback.getCreatedAt(),
                "updatedAt", feedback.getUpdatedAt()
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
