package com.aicode.saas.service;

import com.aicode.saas.module.audit.mapper.AuditLogMapper;
import com.aicode.saas.module.audit.model.AuditLog;
import com.aicode.saas.module.billing.mapper.CommercialFollowupMapper;
import com.aicode.saas.module.billing.model.CommercialFollowup;
import com.aicode.saas.module.tenant.mapper.TenantMapper;
import com.aicode.saas.module.tenant.model.Tenant;
import com.aicode.saas.service.support.ConsoleAuditDetailSanitizer;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;

/**
 * 商业跟进服务，负责平台记录订阅跟进、报价沟通、折扣原因和商业待办。
 */
@Service
public class CommercialFollowupService {
    private static final String TENANT_MANAGE_PERMISSION = "platform.tenant.manage";
    private static final List<String> SUPPORTED_TODO_STATUSES =
            Arrays.asList("none", "pending", "completed", "canceled");

    private final ObjectProvider<TenantMapper> tenantMapperProvider;
    private final ObjectProvider<CommercialFollowupMapper> followupMapperProvider;
    private final ObjectProvider<AuditLogMapper> auditLogMapperProvider;
    private final RbacPermissionService rbacPermissionService;

    /**
     * 注入商业跟进服务依赖，所有写操作必须校验平台租户管理权限并写审计。
     */
    @Autowired
    public CommercialFollowupService(ObjectProvider<TenantMapper> tenantMapperProvider,
                                     ObjectProvider<CommercialFollowupMapper> followupMapperProvider,
                                     ObjectProvider<AuditLogMapper> auditLogMapperProvider,
                                     RbacPermissionService rbacPermissionService) {
        this.tenantMapperProvider = tenantMapperProvider;
        this.followupMapperProvider = followupMapperProvider;
        this.auditLogMapperProvider = auditLogMapperProvider;
        this.rbacPermissionService = rbacPermissionService;
    }

    /**
     * 创建平台商业跟进记录，保存订阅沟通、报价、折扣和下一步跟进时间。
     */
    @Transactional(rollbackFor = Exception.class)
    public Map<String, Object> createFollowup(Long actorUserId, String actorRoleScope, String actorRoleCode,
                                              Map<String, Object> body) {
        requirePlatformPermission(actorRoleScope, actorRoleCode);
        Map<String, Object> input = requiredBody(body);
        Long tenantId = requiredLong(input.get("tenantId"), "租户ID不能为空");
        Tenant tenant = requireTenant(tenantId);
        String followupType = requiredText(input.get("followupType"), "跟进类型不能为空", 64);
        String content = safeRequiredText(input.get("content"), "跟进内容不能为空", 1000);
        LocalDateTime nextFollowAt = optionalDateTime(input.get("nextFollowAt"));
        String todoStatus = normalizeTodoStatus(input.get("todoStatus"),
                nextFollowAt == null ? "none" : "pending");
        CommercialFollowup followup = new CommercialFollowup(null, tenant.getId(),
                optionalLong(input.get("subscriptionId"), "订阅ID格式不正确"),
                optionalLong(input.get("internalBillId"), "内部账单ID格式不正确"),
                followupType,
                optionalText(input.get("sourceType"), 64),
                optionalLong(input.get("sourceId"), "来源ID格式不正确"),
                content,
                safeOptionalText(input.get("quoteCommunication"), 500),
                safeOptionalText(input.get("discountReason"), 500),
                safeOptionalText(input.get("pendingItems"), 500),
                nextFollowAt,
                todoStatus,
                actorUserId);
        requireFollowupMapper().insert(followup);
        writeFollowupAudit(actorUserId, tenant.getId(), followup, "commercial_followup.created");
        return followupRow(followup);
    }

    /**
     * 为到期、超限等商业触发项创建平台跟进待办，待办只保存在商业跟进表。
     */
    @Transactional(rollbackFor = Exception.class)
    public Map<String, Object> createTriggeredTodo(Long actorUserId, String actorRoleScope, String actorRoleCode,
                                                   Map<String, Object> body) {
        requirePlatformPermission(actorRoleScope, actorRoleCode);
        Map<String, Object> input = requiredBody(body);
        Long tenantId = requiredLong(input.get("tenantId"), "租户ID不能为空");
        Tenant tenant = requireTenant(tenantId);
        String triggerType = requiredText(input.get("triggerType"), "触发类型不能为空", 64);
        String pendingItems = safeRequiredText(input.get("pendingItems"), "待确认事项不能为空", 500);
        LocalDateTime nextFollowAt = requiredDateTime(input.get("nextFollowAt"), "下一步跟进时间不能为空");
        CommercialFollowup followup = new CommercialFollowup(null, tenant.getId(), null, null,
                "triggered_todo", triggerType,
                optionalLong(input.get("sourceId"), "来源ID格式不正确"),
                pendingItems, null, null, pendingItems, nextFollowAt, "pending", actorUserId);
        requireFollowupMapper().insert(followup);
        writeFollowupAudit(actorUserId, tenant.getId(), followup, "commercial_followup.todo_created");
        return followupRow(followup);
    }

    /**
     * 查询指定租户的平台商业跟进记录，页面只展示平台侧跟进和待办信息。
     */
    public List<Map<String, Object>> followups(String actorRoleScope, String actorRoleCode, Long tenantId) {
        requirePlatformPermission(actorRoleScope, actorRoleCode);
        Tenant tenant = requireTenant(tenantId);
        List<CommercialFollowup> followups = requireFollowupMapper().selectList(new QueryWrapper<CommercialFollowup>()
                .eq("tenant_id", tenant.getId())
                .orderByDesc("created_at")
                .orderByDesc("id")
                .last("limit 100"));
        List<Map<String, Object>> rows = new ArrayList<>();
        if (followups == null) {
            return rows;
        }
        for (CommercialFollowup followup : followups) {
            rows.add(followupRow(followup));
        }
        return rows;
    }

    /**
     * 校验调用者必须来自平台后台，并具备平台租户管理权限。
     */
    private void requirePlatformPermission(String actorRoleScope, String actorRoleCode) {
        if (!"platform".equals(optionalString(actorRoleScope))) {
            throw new AccessDeniedException("商业跟进只能由平台维护");
        }
        if (rbacPermissionService == null) {
            throw new IllegalStateException("权限服务不可用");
        }
        rbacPermissionService.requirePermission("platform", optionalString(actorRoleCode), TENANT_MANAGE_PERMISSION);
    }

    /**
     * 查询并校验租户存在，平台商业跟进必须绑定真实企业租户。
     */
    private Tenant requireTenant(Long tenantId) {
        Tenant tenant = requireTenantMapper().selectById(tenantId);
        if (tenant == null) {
            throw new IllegalArgumentException("企业不存在");
        }
        return tenant;
    }

    /**
     * 标准化待办状态，避免任意状态污染平台商业跟进队列。
     */
    private String normalizeTodoStatus(Object value, String defaultValue) {
        String status = optionalString(value);
        String normalized = status == null ? defaultValue : status;
        if (!SUPPORTED_TODO_STATUSES.contains(normalized)) {
            throw new IllegalArgumentException("商业跟进待办状态不支持");
        }
        return normalized;
    }

    /**
     * 读取必填安全文本，命中凭据或外部支付关键词时拒绝落库。
     */
    private String safeRequiredText(Object value, String message, int maxLength) {
        String text = requiredText(value, message, maxLength);
        rejectSensitiveCommercialText(text);
        return text;
    }

    /**
     * 读取可选安全文本，命中凭据或外部支付关键词时拒绝落库。
     */
    private String safeOptionalText(Object value, int maxLength) {
        String text = optionalText(value, maxLength);
        if (text != null) {
            rejectSensitiveCommercialText(text);
        }
        return text;
    }

    /**
     * 拒绝保存密码、Token、密钥、收款凭据或外部支付信息，避免平台跟进记录沉淀敏感内容。
     */
    private void rejectSensitiveCommercialText(String text) {
        if (ConsoleAuditDetailSanitizer.containsSensitiveCredential(text)) {
            throw new IllegalArgumentException("商业跟进内容不能保存密码、Token、密钥、收款凭据或外部支付信息");
        }
    }

    /**
     * 读取必填长整型参数，兼容 JSON 数字和字符串数字。
     */
    private Long requiredLong(Object value, String message) {
        String text = requiredText(value, message, 32);
        try {
            return Long.parseLong(text);
        } catch (NumberFormatException ex) {
            throw new IllegalArgumentException(message);
        }
    }

    /**
     * 读取可选长整型参数，空值表示未关联订阅、账单或来源对象。
     */
    private Long optionalLong(Object value, String message) {
        String text = optionalString(value);
        if (text == null) {
            return null;
        }
        try {
            return Long.parseLong(text);
        } catch (NumberFormatException ex) {
            throw new IllegalArgumentException(message);
        }
    }

    /**
     * 读取必填跟进时间，生成平台待办时必须有明确下一步时间。
     */
    private LocalDateTime requiredDateTime(Object value, String message) {
        LocalDateTime parsed = optionalDateTime(value);
        if (parsed == null) {
            throw new IllegalArgumentException(message);
        }
        return parsed;
    }

    /**
     * 读取可选跟进时间，支持 LocalDateTime 对象和 ISO LocalDateTime 字符串。
     */
    private LocalDateTime optionalDateTime(Object value) {
        if (value == null || optionalString(value) == null) {
            return null;
        }
        if (value instanceof LocalDateTime) {
            return (LocalDateTime) value;
        }
        try {
            return LocalDateTime.parse(String.valueOf(value).trim());
        } catch (DateTimeParseException ex) {
            throw new IllegalArgumentException("下一步跟进时间格式不正确");
        }
    }

    /**
     * 读取必填文本并限制长度，避免平台跟进内容超过数据库字段定义。
     */
    private String requiredText(Object value, String message, int maxLength) {
        String text = optionalText(value, maxLength);
        if (text == null) {
            throw new IllegalArgumentException(message);
        }
        return text;
    }

    /**
     * 读取可选文本并限制最大长度，空白文本统一按空值处理。
     */
    private String optionalText(Object value, int maxLength) {
        String text = optionalString(value);
        if (text == null) {
            return null;
        }
        if (text.length() > maxLength) {
            throw new IllegalArgumentException("文本长度不能超过" + maxLength + "个字符");
        }
        return text;
    }

    /**
     * 校验请求体存在，避免空请求在字段读取时触发空指针。
     */
    private Map<String, Object> requiredBody(Map<String, Object> body) {
        if (body == null) {
            throw new IllegalArgumentException("请求体不能为空");
        }
        return body;
    }

    /**
     * 将对象规范化为去空白字符串，空值或空白内容返回 null。
     */
    private String optionalString(Object value) {
        if (value == null) {
            return null;
        }
        String text = String.valueOf(value).trim();
        return text.isEmpty() ? null : text;
    }

    /**
     * 写入平台商业跟进审计，详情只包含平台运营定位字段，不写入正文内容。
     */
    private void writeFollowupAudit(Long actorUserId, Long tenantId, CommercialFollowup followup, String action) {
        AuditLog audit = new AuditLog(null, tenantId, actorUserId, action,
                ConsoleAuditDetailSanitizer.sanitize("tenantId=" + tenantId
                        + "，followupType=" + followup.getFollowupType()
                        + "，sourceType=" + followup.getSourceType()
                        + "，sourceId=" + followup.getSourceId()
                        + "，todoStatus=" + followup.getTodoStatus()
                        + "，platformSide=true"
                        + "，crmFollowTaskCreated=false"));
        audit.markObject("commercial_followup", followup.getId() == null ? tenantId : followup.getId(), "normal");
        requireAuditLogMapper().insert(audit);
    }

    /**
     * 构造商业跟进响应行，明确平台侧记录不会创建租户 CRM 跟进任务。
     */
    private Map<String, Object> followupRow(CommercialFollowup followup) {
        return row(
                "id", followup.getId(),
                "tenantId", followup.getTenantId(),
                "subscriptionId", followup.getSubscriptionId(),
                "internalBillId", followup.getInternalBillId(),
                "followupType", followup.getFollowupType(),
                "sourceType", followup.getSourceType(),
                "sourceId", followup.getSourceId(),
                "content", followup.getContent(),
                "quoteCommunication", followup.getQuoteCommunication(),
                "discountReason", followup.getDiscountReason(),
                "pendingItems", followup.getPendingItems(),
                "nextFollowAt", followup.getNextFollowAt(),
                "todoStatus", followup.getTodoStatus(),
                "createdByUserId", followup.getCreatedByUserId(),
                "platformSide", true,
                "crmFollowTaskCreated", false
        );
    }

    private TenantMapper requireTenantMapper() {
        TenantMapper mapper = tenantMapperProvider == null ? null : tenantMapperProvider.getIfAvailable();
        if (mapper == null) {
            throw new IllegalStateException("租户组件不可用");
        }
        return mapper;
    }

    private CommercialFollowupMapper requireFollowupMapper() {
        CommercialFollowupMapper mapper = followupMapperProvider == null
                ? null : followupMapperProvider.getIfAvailable();
        if (mapper == null) {
            throw new IllegalStateException("商业跟进组件不可用");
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
     * 构造保持插入顺序的响应行，便于前端和测试稳定读取字段。
     */
    private Map<String, Object> row(Object... values) {
        Map<String, Object> data = new LinkedHashMap<>();
        for (int i = 0; i + 1 < values.length; i += 2) {
            data.put(String.valueOf(values[i]), values[i + 1]);
        }
        return data;
    }
}
