package com.aicode.saas.service;

import com.aicode.saas.module.audit.mapper.AuditLogMapper;
import com.aicode.saas.module.audit.model.AuditLog;
import com.aicode.saas.module.billing.mapper.InternalBillMapper;
import com.aicode.saas.module.billing.mapper.PlanMapper;
import com.aicode.saas.module.billing.mapper.SubscriptionMapper;
import com.aicode.saas.module.billing.model.InternalBill;
import com.aicode.saas.module.billing.model.Plan;
import com.aicode.saas.module.billing.model.Subscription;
import com.aicode.saas.module.tenant.mapper.TenantMapper;
import com.aicode.saas.module.tenant.model.Tenant;
import com.aicode.saas.service.support.ConsoleAuditDetailSanitizer;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;

/**
 * 内部账单服务，负责平台维护租户订阅应收口径和内部状态，不接真实支付、发票或税务系统。
 */
@Service
public class InternalBillService {
    private static final String TENANT_MANAGE_PERMISSION = "platform.tenant.manage";
    private static final List<String> SUPPORTED_STATUSES = Arrays.asList(
            "draft",
            "pending_confirm",
            "confirmed",
            "voided",
            "archived"
    );
    private static final List<String> EXTERNAL_INVOICE_FIELDS = Arrays.asList(
            "invoiceNo",
            "invoiceTitle",
            "realInvoice",
            "taxNo",
            "taxAmountCent",
            "buyerTaxNo",
            "externalFinanceId",
            "paymentChannel",
            "paymentNo",
            "providerTradeNo"
    );

    private final ObjectProvider<TenantMapper> tenantMapperProvider;
    private final ObjectProvider<SubscriptionMapper> subscriptionMapperProvider;
    private final ObjectProvider<PlanMapper> planMapperProvider;
    private final ObjectProvider<InternalBillMapper> billMapperProvider;
    private final ObjectProvider<AuditLogMapper> auditLogMapperProvider;
    private final RbacPermissionService rbacPermissionService;

    /**
     * 注入内部账单服务依赖，所有写操作必须校验平台权限并写入平台侧审计。
     */
    @Autowired
    public InternalBillService(ObjectProvider<TenantMapper> tenantMapperProvider,
                               ObjectProvider<SubscriptionMapper> subscriptionMapperProvider,
                               ObjectProvider<PlanMapper> planMapperProvider,
                               ObjectProvider<InternalBillMapper> billMapperProvider,
                               ObjectProvider<AuditLogMapper> auditLogMapperProvider,
                               RbacPermissionService rbacPermissionService) {
        this.tenantMapperProvider = tenantMapperProvider;
        this.subscriptionMapperProvider = subscriptionMapperProvider;
        this.planMapperProvider = planMapperProvider;
        this.billMapperProvider = billMapperProvider;
        this.auditLogMapperProvider = auditLogMapperProvider;
        this.rbacPermissionService = rbacPermissionService;
    }

    /**
     * 平台创建内部账单，记录订阅账期、套餐金额、折扣和应收金额，不生成真实发票或收款动作。
     */
    @Transactional(rollbackFor = Exception.class)
    public Map<String, Object> createBill(Long actorUserId, String actorRoleScope, String actorRoleCode,
                                          Map<String, Object> body) {
        requirePlatformBillPermission(actorRoleScope, actorRoleCode);
        rejectExternalInvoiceFields(body);
        Map<String, Object> input = requiredBody(body);
        Long tenantId = requiredLong(input.get("tenantId"), "租户ID不能为空");
        Long subscriptionId = requiredLong(input.get("subscriptionId"), "订阅ID不能为空");
        Tenant tenant = requireTenant(tenantId);
        Subscription subscription = requireSubscription(subscriptionId);
        requireSubscriptionBelongsToTenant(subscription, tenant.getId());
        Plan plan = requirePlan(subscription.getPlanCode());
        LocalDateTime periodStart = requiredDateTime(input.get("periodStart"), "账期开始时间不能为空");
        LocalDateTime periodEnd = requiredDateTime(input.get("periodEnd"), "账期结束时间不能为空");
        requireValidPeriod(periodStart, periodEnd);
        int planAmountCent = nonNegativeInt(input.getOrDefault("planAmountCent", plan.getPriceCent()),
                "套餐金额不能为空", "套餐金额不能小于 0");
        int discountCent = nonNegativeInt(input.getOrDefault("discountCent", 0),
                "折扣金额不能为空", "折扣金额不能小于 0");
        if (discountCent > planAmountCent) {
            throw new IllegalArgumentException("折扣金额不能大于套餐金额");
        }
        String status = enumValue(input.get("status"), "draft", "内部账单状态不支持",
                "draft", "pending_confirm", "confirmed", "voided", "archived");
        String remark = optionalText(input.get("remark"), 500);
        InternalBill bill = new InternalBill(null, tenant.getId(), subscription.getId(), subscription.getPlanCode(),
                periodStart, periodEnd, planAmountCent, discountCent, status, actorUserId, remark);
        requireBillMapper().insert(bill);
        writeBillAudit(actorUserId, tenant.getId(), bill, "internal_bill.created", null, status,
                "创建内部账单", "normal");
        return billRow(bill);
    }

    /**
     * 查询指定租户的内部账单列表，平台商业运营页只展示内部应收字段。
     */
    public List<Map<String, Object>> internalBills(String actorRoleScope, String actorRoleCode, Long tenantId) {
        requirePlatformBillPermission(actorRoleScope, actorRoleCode);
        Tenant tenant = requireTenant(tenantId);
        List<InternalBill> bills = requireBillMapper().selectList(new QueryWrapper<InternalBill>()
                .eq("tenant_id", tenant.getId())
                .orderByDesc("period_end")
                .orderByDesc("id")
                .last("limit 100"));
        List<Map<String, Object>> rows = new ArrayList<>();
        if (bills == null) {
            return rows;
        }
        for (InternalBill bill : bills) {
            rows.add(billRow(bill));
        }
        return rows;
    }

    /**
     * 确认内部账单，允许草稿或待确认账单进入已确认状态，状态变更只作为内部应收确认。
     */
    @Transactional(rollbackFor = Exception.class)
    public Map<String, Object> confirmBill(Long actorUserId, String actorRoleScope, String actorRoleCode,
                                           Long billId, Map<String, Object> body) {
        requirePlatformBillPermission(actorRoleScope, actorRoleCode);
        rejectExternalInvoiceFields(body);
        String reason = requiredText(requiredBody(body).get("reason"), "确认原因不能为空", 500);
        InternalBill bill = requireBill(billId);
        String previousStatus = bill.getStatus();
        if (!"draft".equals(previousStatus) && !"pending_confirm".equals(previousStatus)) {
            throw new IllegalArgumentException("只有草稿或待确认账单可以确认");
        }
        bill.confirm();
        requireBillMapper().updateById(bill);
        writeBillAudit(actorUserId, bill.getTenantId(), bill, "internal_bill.confirmed",
                previousStatus, bill.getStatus(), reason, "normal");
        return billRow(bill);
    }

    /**
     * 作废内部账单，作废原因必填并写入高风险审计，避免金额调整缺少追溯依据。
     */
    @Transactional(rollbackFor = Exception.class)
    public Map<String, Object> voidBill(Long actorUserId, String actorRoleScope, String actorRoleCode,
                                        Long billId, Map<String, Object> body) {
        requirePlatformBillPermission(actorRoleScope, actorRoleCode);
        rejectExternalInvoiceFields(body);
        String reason = requiredText(requiredBody(body).get("reason"), "作废原因不能为空", 500);
        InternalBill bill = requireBill(billId);
        String previousStatus = bill.getStatus();
        if ("archived".equals(previousStatus)) {
            throw new IllegalArgumentException("已归档账单不能作废");
        }
        bill.voidWithReason(reason, actorUserId);
        requireBillMapper().updateById(bill);
        writeBillAudit(actorUserId, bill.getTenantId(), bill, "internal_bill.voided",
                previousStatus, bill.getStatus(), reason, "high");
        return billRow(bill);
    }

    /**
     * 归档内部账单，归档只表示内部商务跟进完成，不作为财务归档或真实发票凭证。
     */
    @Transactional(rollbackFor = Exception.class)
    public Map<String, Object> archiveBill(Long actorUserId, String actorRoleScope, String actorRoleCode,
                                           Long billId, Map<String, Object> body) {
        requirePlatformBillPermission(actorRoleScope, actorRoleCode);
        rejectExternalInvoiceFields(body);
        String reason = requiredText(requiredBody(body).get("reason"), "归档原因不能为空", 500);
        InternalBill bill = requireBill(billId);
        String previousStatus = bill.getStatus();
        if (!"confirmed".equals(previousStatus) && !"voided".equals(previousStatus)) {
            throw new IllegalArgumentException("只有已确认或已作废账单可以归档");
        }
        bill.archive();
        requireBillMapper().updateById(bill);
        writeBillAudit(actorUserId, bill.getTenantId(), bill, "internal_bill.archived",
                previousStatus, bill.getStatus(), reason, "normal");
        return billRow(bill);
    }

    /**
     * 校验平台内部账单维护权限，租户侧请求必须在触碰账单数据前被拒绝。
     */
    private void requirePlatformBillPermission(String actorRoleScope, String actorRoleCode) {
        if (!"platform".equals(optionalString(actorRoleScope))) {
            throw new AccessDeniedException("内部账单只能由平台维护，租户只读");
        }
        if (rbacPermissionService == null) {
            throw new IllegalStateException("权限服务不可用");
        }
        rbacPermissionService.requirePermission("platform", optionalString(actorRoleCode), TENANT_MANAGE_PERMISSION);
    }

    /**
     * 拒绝真实发票、税务、支付和外部财务字段，确保内部账单不被误用为真实财务凭证。
     */
    private void rejectExternalInvoiceFields(Map<String, Object> body) {
        if (body == null) {
            return;
        }
        for (String field : EXTERNAL_INVOICE_FIELDS) {
            if (body.containsKey(field)) {
                throw new IllegalArgumentException("内部账单不是发票，不能写入税务或外部财务字段");
            }
        }
    }

    /**
     * 查询并校验租户存在，内部账单必须绑定真实企业租户。
     */
    private Tenant requireTenant(Long tenantId) {
        Tenant tenant = requireTenantMapper().selectById(tenantId);
        if (tenant == null) {
            throw new IllegalArgumentException("租户不存在");
        }
        return tenant;
    }

    /**
     * 查询并校验订阅存在，内部账单必须绑定已有商用订阅。
     */
    private Subscription requireSubscription(Long subscriptionId) {
        Subscription subscription = requireSubscriptionMapper().selectById(subscriptionId);
        if (subscription == null) {
            throw new IllegalArgumentException("订阅不存在");
        }
        return subscription;
    }

    /**
     * 校验订阅归属租户，避免平台误把其他企业订阅生成到账单中。
     */
    private void requireSubscriptionBelongsToTenant(Subscription subscription, Long tenantId) {
        if (subscription.getTenantId() == null || !subscription.getTenantId().equals(tenantId)) {
            throw new IllegalArgumentException("订阅不属于当前租户");
        }
    }

    /**
     * 查询套餐基线，内部账单默认套餐金额可回落到套餐当前价格口径。
     */
    private Plan requirePlan(String planCode) {
        Plan plan = requirePlanMapper().selectById(planCode);
        if (plan == null) {
            throw new IllegalArgumentException("套餐不存在");
        }
        return plan;
    }

    /**
     * 查询并校验内部账单存在，状态变更必须基于已有账单执行。
     */
    private InternalBill requireBill(Long billId) {
        if (billId == null) {
            throw new IllegalArgumentException("账单ID不能为空");
        }
        InternalBill bill = requireBillMapper().selectById(billId);
        if (bill == null) {
            throw new IllegalArgumentException("内部账单不存在");
        }
        return bill;
    }

    /**
     * 写入内部账单审计，详情明确内部口径和非发票边界。
     */
    private void writeBillAudit(Long actorUserId, Long tenantId, InternalBill bill, String action,
                                String fromStatus, String toStatus, String reason, String riskLevel) {
        AuditLog audit = new AuditLog(null, tenantId, actorUserId, action,
                ConsoleAuditDetailSanitizer.sanitize("tenantId=" + tenantId
                        + "，billId=" + bill.getId()
                        + "，subscriptionId=" + bill.getSubscriptionId()
                        + "，planCode=" + bill.getPlanCode()
                        + "，fromStatus=" + fromStatus
                        + "，toStatus=" + toStatus
                        + "，reason=" + reason
                        + "，internalOnly=true"
                        + "，notRealInvoice=true"
                        + "，noTax=true"
                        + "，noExternalFinance=true"));
        audit.markObject("internal_bill", bill.getId() == null ? tenantId : bill.getId(), riskLevel);
        requireAuditLogMapper().insert(audit);
    }

    /**
     * 构造内部账单响应行，只返回内部运营字段，不包含发票、税务或外部财务字段。
     */
    private Map<String, Object> billRow(InternalBill bill) {
        return row(
                "id", bill.getId(),
                "tenantId", bill.getTenantId(),
                "subscriptionId", bill.getSubscriptionId(),
                "planCode", bill.getPlanCode(),
                "periodStart", bill.getPeriodStart(),
                "periodEnd", bill.getPeriodEnd(),
                "planAmountCent", bill.getPlanAmountCent(),
                "discountCent", bill.getDiscountCent(),
                "receivableAmountCent", bill.getReceivableAmountCent(),
                "status", bill.getStatus(),
                "createdByUserId", bill.getCreatedByUserId(),
                "remark", bill.getRemark(),
                "voidReason", bill.getVoidReason(),
                "voidedByUserId", bill.getVoidedByUserId(),
                "voidedAt", bill.getVoidedAt()
        );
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
     * 读取必填时间参数，前端使用 ISO LocalDateTime 字符串传递。
     */
    private LocalDateTime requiredDateTime(Object value, String message) {
        LocalDateTime parsed = optionalDateTime(value);
        if (parsed == null) {
            throw new IllegalArgumentException(message);
        }
        return parsed;
    }

    /**
     * 校验账期结束时间必须晚于开始时间，避免内部应收周期无效。
     */
    private void requireValidPeriod(LocalDateTime periodStart, LocalDateTime periodEnd) {
        if (!periodEnd.isAfter(periodStart)) {
            throw new IllegalArgumentException("账期结束时间必须晚于开始时间");
        }
    }

    /**
     * 读取可选时间参数，支持 LocalDateTime 对象和 ISO LocalDateTime 字符串。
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
        } catch (RuntimeException ex) {
            throw new IllegalArgumentException("时间格式不合法");
        }
    }

    /**
     * 读取枚举字段，空值使用默认值，非枚举值拒绝写入内部账单状态。
     */
    private String enumValue(Object value, String defaultValue, String message, String... allowedValues) {
        String text = optionalString(value);
        String normalized = text == null ? defaultValue : text;
        if (!Arrays.asList(allowedValues).contains(normalized) || !SUPPORTED_STATUSES.contains(normalized)) {
            throw new IllegalArgumentException(message);
        }
        return normalized;
    }

    /**
     * 读取非负整数，套餐金额、折扣和应收金额不能写入负数。
     */
    private int nonNegativeInt(Object value, String missingMessage, String negativeMessage) {
        if (value == null || optionalString(value) == null) {
            throw new IllegalArgumentException(missingMessage);
        }
        int parsed;
        try {
            parsed = Integer.parseInt(String.valueOf(value).trim());
        } catch (NumberFormatException ex) {
            throw new IllegalArgumentException(missingMessage);
        }
        if (parsed < 0) {
            throw new IllegalArgumentException(negativeMessage);
        }
        return parsed;
    }

    /**
     * 读取必填文本并限制长度，避免原因和备注超出数据库定义。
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
     * 将对象规范化为去空白字符串，空值或空白内容返回 null。
     */
    private String optionalString(Object value) {
        if (value == null) {
            return null;
        }
        String text = String.valueOf(value).trim();
        return text.isEmpty() ? null : text;
    }

    private TenantMapper requireTenantMapper() {
        TenantMapper mapper = tenantMapperProvider == null ? null : tenantMapperProvider.getIfAvailable();
        if (mapper == null) {
            throw new IllegalStateException("租户组件不可用");
        }
        return mapper;
    }

    private SubscriptionMapper requireSubscriptionMapper() {
        SubscriptionMapper mapper = subscriptionMapperProvider == null
                ? null : subscriptionMapperProvider.getIfAvailable();
        if (mapper == null) {
            throw new IllegalStateException("订阅组件不可用");
        }
        return mapper;
    }

    private PlanMapper requirePlanMapper() {
        PlanMapper mapper = planMapperProvider == null ? null : planMapperProvider.getIfAvailable();
        if (mapper == null) {
            throw new IllegalStateException("套餐组件不可用");
        }
        return mapper;
    }

    private InternalBillMapper requireBillMapper() {
        InternalBillMapper mapper = billMapperProvider == null ? null : billMapperProvider.getIfAvailable();
        if (mapper == null) {
            throw new IllegalStateException("内部账单组件不可用");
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
