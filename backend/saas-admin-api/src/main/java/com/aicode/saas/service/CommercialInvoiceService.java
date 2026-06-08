package com.aicode.saas.service;

import com.aicode.saas.module.audit.mapper.AuditLogMapper;
import com.aicode.saas.module.audit.model.AuditLog;
import com.aicode.saas.module.billing.mapper.CommercialFollowupMapper;
import com.aicode.saas.module.billing.mapper.InternalBillMapper;
import com.aicode.saas.module.billing.model.CommercialFollowup;
import com.aicode.saas.module.billing.model.InternalBill;
import com.aicode.saas.service.support.ConsoleAuditDetailSanitizer;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.time.format.DateTimeParseException;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * 商业内部账单跟进服务，负责把待确认内部账单转为平台商业待办，不生成真实发票。
 */
@Service
public class CommercialInvoiceService {
    private static final String TENANT_MANAGE_PERMISSION = "platform.tenant.manage";

    private final ObjectProvider<InternalBillMapper> billMapperProvider;
    private final ObjectProvider<CommercialFollowupMapper> followupMapperProvider;
    private final ObjectProvider<AuditLogMapper> auditLogMapperProvider;
    private final RbacPermissionService rbacPermissionService;

    /**
     * 注入内部账单跟进服务依赖，所有动作只处理平台内部商用口径。
     */
    @Autowired
    public CommercialInvoiceService(ObjectProvider<InternalBillMapper> billMapperProvider,
                                    ObjectProvider<CommercialFollowupMapper> followupMapperProvider,
                                    ObjectProvider<AuditLogMapper> auditLogMapperProvider,
                                    RbacPermissionService rbacPermissionService) {
        this.billMapperProvider = billMapperProvider;
        this.followupMapperProvider = followupMapperProvider;
        this.auditLogMapperProvider = auditLogMapperProvider;
        this.rbacPermissionService = rbacPermissionService;
    }

    /**
     * 为待确认内部账单创建平台跟进待办，返回值明确内部口径且不是发票。
     */
    @Transactional(rollbackFor = Exception.class)
    public Map<String, Object> createPendingBillFollowupTodo(Long actorUserId, String actorRoleScope,
                                                             String actorRoleCode, Long billId,
                                                             Map<String, Object> body) {
        requirePlatformPermission(actorRoleScope, actorRoleCode);
        Map<String, Object> input = requiredBody(body);
        InternalBill bill = requireBill(billId);
        if (!"pending_confirm".equals(bill.getStatus())) {
            throw new IllegalStateException("只有待确认内部账单可以生成商务跟进待办");
        }
        String pendingItems = safeRequiredText(input.get("pendingItems"), "待确认事项不能为空", 500);
        LocalDateTime nextFollowAt = requiredDateTime(input.get("nextFollowAt"), "下一步跟进时间不能为空");
        CommercialFollowup followup = new CommercialFollowup(null, bill.getTenantId(), bill.getSubscriptionId(),
                bill.getId(), "internal_bill_followup", "bill_pending_confirm", bill.getId(),
                "待确认内部账单跟进", null, null, pendingItems, nextFollowAt, "pending", actorUserId);
        requireFollowupMapper().insert(followup);
        writePendingBillAudit(actorUserId, bill, followup);
        return pendingBillRow(followup);
    }

    /**
     * 校验调用者必须来自平台后台，并具备平台租户管理权限。
     */
    private void requirePlatformPermission(String actorRoleScope, String actorRoleCode) {
        if (!"platform".equals(optionalString(actorRoleScope))) {
            throw new AccessDeniedException("内部账单跟进只能由平台维护");
        }
        if (rbacPermissionService == null) {
            throw new IllegalStateException("权限服务不可用");
        }
        rbacPermissionService.requirePermission("platform", optionalString(actorRoleCode), TENANT_MANAGE_PERMISSION);
    }

    /**
     * 查询并校验内部账单存在，跟进待办必须基于已有内部账单生成。
     */
    private InternalBill requireBill(Long billId) {
        if (billId == null) {
            throw new IllegalArgumentException("内部账单ID不能为空");
        }
        InternalBill bill = requireBillMapper().selectById(billId);
        if (bill == null) {
            throw new IllegalArgumentException("内部账单不存在");
        }
        return bill;
    }

    /**
     * 读取必填安全文本，命中凭据或外部支付关键词时拒绝生成平台待办。
     */
    private String safeRequiredText(Object value, String message, int maxLength) {
        String text = requiredText(value, message, maxLength);
        if (ConsoleAuditDetailSanitizer.containsSensitiveCredential(text)) {
            throw new IllegalArgumentException("商业跟进内容不能保存密码、Token、密钥、收款凭据或外部支付信息");
        }
        return text;
    }

    /**
     * 读取必填跟进时间，生成平台待办时必须有明确下一步时间。
     */
    private LocalDateTime requiredDateTime(Object value, String message) {
        String text = optionalString(value);
        if (text == null) {
            throw new IllegalArgumentException(message);
        }
        try {
            return LocalDateTime.parse(text);
        } catch (DateTimeParseException ex) {
            throw new IllegalArgumentException("下一步跟进时间格式不正确");
        }
    }

    /**
     * 读取必填文本并限制长度，避免平台跟进待办超过数据库字段定义。
     */
    private String requiredText(Object value, String message, int maxLength) {
        String text = optionalString(value);
        if (text == null) {
            throw new IllegalArgumentException(message);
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
     * 写入待确认内部账单跟进审计，详情明确不包含真实发票、税务或外部财务字段。
     */
    private void writePendingBillAudit(Long actorUserId, InternalBill bill, CommercialFollowup followup) {
        AuditLog audit = new AuditLog(null, bill.getTenantId(), actorUserId,
                "commercial_invoice.pending_bill_followup_created",
                ConsoleAuditDetailSanitizer.sanitize("tenantId=" + bill.getTenantId()
                        + "，internalBillId=" + bill.getId()
                        + "，subscriptionId=" + bill.getSubscriptionId()
                        + "，sourceType=bill_pending_confirm"
                        + "，internalOnly=true"
                        + "，notRealInvoice=true"
                        + "，noTax=true"
                        + "，noExternalFinance=true"));
        audit.markObject("commercial_followup", followup.getId() == null ? bill.getId() : followup.getId(), "normal");
        requireAuditLogMapper().insert(audit);
    }

    /**
     * 构造内部账单待确认跟进响应行，限定为平台内部商用字段。
     */
    private Map<String, Object> pendingBillRow(CommercialFollowup followup) {
        return row(
                "id", followup.getId(),
                "tenantId", followup.getTenantId(),
                "subscriptionId", followup.getSubscriptionId(),
                "internalBillId", followup.getInternalBillId(),
                "followupType", followup.getFollowupType(),
                "sourceType", followup.getSourceType(),
                "sourceId", followup.getSourceId(),
                "pendingItems", followup.getPendingItems(),
                "nextFollowAt", followup.getNextFollowAt(),
                "todoStatus", followup.getTodoStatus(),
                "platformSide", true,
                "crmFollowTaskCreated", false,
                "internalOnly", true,
                "notRealInvoice", true
        );
    }

    private InternalBillMapper requireBillMapper() {
        InternalBillMapper mapper = billMapperProvider == null ? null : billMapperProvider.getIfAvailable();
        if (mapper == null) {
            throw new IllegalStateException("内部账单组件不可用");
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
