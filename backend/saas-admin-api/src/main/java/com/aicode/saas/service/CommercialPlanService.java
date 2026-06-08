package com.aicode.saas.service;

import com.aicode.saas.module.audit.mapper.AuditLogMapper;
import com.aicode.saas.module.billing.mapper.PlanMapper;
import com.aicode.saas.module.billing.model.Plan;
import com.aicode.saas.service.support.PlatformAuditWriter;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * 正式商用套餐服务，负责平台侧创建套餐基线并保护租户侧只读边界。
 */
@Service
public class CommercialPlanService {
    private static final String PLAN_MANAGE_PERMISSION = "platform.plan.manage";

    private final ObjectProvider<PlanMapper> planMapperProvider;
    private final PlatformAuditWriter platformAuditWriter;
    private final RbacPermissionService rbacPermissionService;

    /**
     * 注入套餐 Mapper、审计 Mapper 和权限服务，套餐维护必须在服务端完成权限校验与审计留痕。
     */
    @Autowired
    public CommercialPlanService(ObjectProvider<PlanMapper> planMapperProvider,
                                 ObjectProvider<AuditLogMapper> auditLogMapperProvider,
                                 RbacPermissionService rbacPermissionService) {
        this.planMapperProvider = planMapperProvider;
        this.platformAuditWriter = new PlatformAuditWriter(auditLogMapperProvider);
        this.rbacPermissionService = rbacPermissionService;
    }

    /**
     * 平台创建正式商用套餐，写入套餐编码、说明、状态、周期、价格口径和排序等基线字段。
     */
    @Transactional(rollbackFor = Exception.class)
    public Map<String, Object> createPlan(Long actorUserId, String actorRoleScope, String actorRoleCode,
                                          Map<String, Object> body) {
        requirePlatformPlanPermission(actorRoleScope, actorRoleCode, "套餐只能由平台维护，租户只读");
        Map<String, Object> input = requiredBody(body);
        String code = requiredCode(input.get("code"));
        PlanMapper planMapper = requirePlanMapper();
        if (planMapper.selectById(code) != null) {
            throw new IllegalArgumentException("套餐编码已存在");
        }
        Plan plan = new Plan(code,
                requiredText(input.get("name"), "套餐名称不能为空", 64),
                optionalText(input.get("description"), 500),
                enumValue(input.get("status"), "active", "套餐状态不合法", "active", "inactive", "archived"),
                enumValue(input.get("billingCycle"), "monthly", "套餐周期不合法", "monthly", "yearly", "trial"),
                nonNegativeInt(input.get("priceCent"), "套餐价格不能为空", "套餐价格不能小于 0"),
                enumValue(input.get("priceMode"), "fixed", "价格口径不合法", "fixed", "negotiated", "free"),
                nonNegativeInt(input.getOrDefault("sortOrder", 0), "套餐排序不能为空", "套餐排序不能小于 0"),
                nonNegativeInt(input.getOrDefault("memberLimit", 0), "成员上限不能为空", "成员上限不能小于 0"),
                nonNegativeInt(input.getOrDefault("customerLimit", 0), "客户上限不能为空", "客户上限不能小于 0"),
                nonNegativeInt(input.getOrDefault("leadLimit", 0), "线索上限不能为空", "线索上限不能小于 0"),
                booleanValue(input.getOrDefault("exportEnabled", false), "导出开关必须是布尔值"),
                booleanValue(input.getOrDefault("analyticsEnabled", false), "看板开关必须是布尔值"),
                nonNegativeInt(input.getOrDefault("monthlyExportLimit", 0), "月导出上限不能为空", "月导出上限不能小于 0"),
                nonNegativeInt(input.getOrDefault("automationRuleLimit", 0), "自动化规则上限不能为空",
                        "自动化规则上限不能小于 0"),
                optionalText(input.getOrDefault("reportLevel", "none"), 32));
        planMapper.insert(plan);
        platformAuditWriter.write(actorUserId, "commercial_plan.created",
                "创建正式商用套餐 code=" + plan.getCode()
                        + ", name=" + plan.getName()
                        + ", status=" + plan.getStatus()
                        + ", billingCycle=" + plan.getBillingCycle()
                        + ", priceMode=" + plan.getPriceMode()
                        + ", priceCent=" + plan.getPriceCent());
        return planRow(plan);
    }

    /**
     * 平台编辑正式商用套餐，统一维护状态、周期、价格口径、容量限额和功能开关。
     */
    @Transactional(rollbackFor = Exception.class)
    public Map<String, Object> updatePlan(Long actorUserId, String actorRoleScope, String actorRoleCode,
                                          String planCode, Map<String, Object> body) {
        requirePlatformPlanPermission(actorRoleScope, actorRoleCode, "套餐只能由平台维护，租户只读");
        Map<String, Object> input = requiredBody(body);
        String normalizedPlanCode = requiredCode(planCode);
        PlanMapper planMapper = requirePlanMapper();
        Plan plan = planMapper.selectById(normalizedPlanCode);
        if (plan == null) {
            throw new IllegalArgumentException("套餐不存在");
        }
        plan.updateCommercialDefinition(
                requiredText(input.get("name"), "套餐名称不能为空", 64),
                optionalText(input.get("description"), 500),
                enumValue(input.get("status"), plan.getStatus(), "套餐状态不合法", "active", "inactive", "archived"),
                enumValue(input.get("billingCycle"), plan.getBillingCycle(), "套餐周期不合法",
                        "monthly", "yearly", "trial"),
                nonNegativeInt(input.get("priceCent"), "套餐价格不能为空", "套餐价格不能小于 0"),
                enumValue(input.get("priceMode"), plan.getPriceMode(), "价格口径不合法",
                        "fixed", "negotiated", "free"),
                nonNegativeInt(input.getOrDefault("sortOrder", plan.getSortOrder()), "套餐排序不能为空",
                        "套餐排序不能小于 0"),
                nonNegativeInt(input.get("memberLimit"), "成员上限不能为空", "成员上限不能小于 0"),
                nonNegativeInt(input.get("customerLimit"), "客户上限不能为空", "客户上限不能小于 0"),
                nonNegativeInt(input.get("leadLimit"), "线索上限不能为空", "线索上限不能小于 0"),
                booleanValue(input.getOrDefault("exportEnabled", plan.isExportEnabled()), "导出开关必须是布尔值"),
                booleanValue(input.getOrDefault("analyticsEnabled", plan.isAnalyticsEnabled()), "看板开关必须是布尔值"),
                nonNegativeInt(input.get("monthlyExportLimit"), "月导出上限不能为空", "月导出上限不能小于 0"),
                nonNegativeInt(input.get("automationRuleLimit"), "自动化规则上限不能为空",
                        "自动化规则上限不能小于 0"),
                optionalText(input.getOrDefault("reportLevel", plan.getReportLevel()), 32));
        planMapper.updateById(plan);
        platformAuditWriter.write(actorUserId, "commercial_plan.updated", planAuditDetail("更新正式商用套餐", plan));
        return planRow(plan);
    }

    /**
     * 平台启用或停用套餐，只更新状态字段，避免快捷操作覆盖套餐价格和限额。
     */
    @Transactional(rollbackFor = Exception.class)
    public Map<String, Object> updatePlanStatus(Long actorUserId, String actorRoleScope, String actorRoleCode,
                                                String planCode, Map<String, Object> body) {
        requirePlatformPlanPermission(actorRoleScope, actorRoleCode, "套餐只能由平台维护，租户只读");
        Map<String, Object> input = requiredBody(body);
        String normalizedPlanCode = requiredCode(planCode);
        String status = enumValue(input.get("status"), null, "套餐状态不合法", "active", "inactive", "archived");
        PlanMapper planMapper = requirePlanMapper();
        Plan plan = planMapper.selectById(normalizedPlanCode);
        if (plan == null) {
            throw new IllegalArgumentException("套餐不存在");
        }
        plan.updateStatus(status);
        planMapper.updateById(plan);
        platformAuditWriter.write(actorUserId, "commercial_plan.status_changed",
                planAuditDetail("更新正式商用套餐状态", plan));
        return planRow(plan);
    }

    /**
     * 将套餐模型转换为平台和租户都可安全读取的展示字段，不包含内部审计或敏感信息。
     */
    public Map<String, Object> planRow(Plan plan) {
        return row(
                "code", plan.getCode(),
                "name", plan.getName(),
                "description", plan.getDescription(),
                "status", plan.getStatus(),
                "billingCycle", plan.getBillingCycle(),
                "priceCent", plan.getPriceCent(),
                "priceMode", plan.getPriceMode(),
                "sortOrder", plan.getSortOrder(),
                "memberLimit", plan.getMemberLimit(),
                "customerLimit", plan.getCustomerLimit(),
                "leadLimit", plan.getLeadLimit(),
                "exportEnabled", plan.isExportEnabled(),
                "analyticsEnabled", plan.isAnalyticsEnabled(),
                "monthlyExportLimit", plan.getMonthlyExportLimit(),
                "automationRuleLimit", plan.getAutomationRuleLimit(),
                "reportLevel", plan.getReportLevel()
        );
    }

    /**
     * 校验平台套餐维护权限，租户侧请求必须在触碰套餐数据前被拒绝。
     */
    private void requirePlatformPlanPermission(String actorRoleScope, String actorRoleCode, String deniedMessage) {
        if (!"platform".equals(optionalString(actorRoleScope))) {
            throw new AccessDeniedException(deniedMessage);
        }
        if (rbacPermissionService == null) {
            throw new IllegalStateException("权限服务不可用");
        }
        rbacPermissionService.requirePermission("platform", optionalString(actorRoleCode), PLAN_MANAGE_PERMISSION);
    }

    /**
     * 获取套餐 Mapper，正式商用套餐维护必须真实写入 billing_plan。
     */
    private PlanMapper requirePlanMapper() {
        PlanMapper planMapper = planMapperProvider.getIfAvailable();
        if (planMapper == null) {
            throw new IllegalStateException("套餐查询组件不可用");
        }
        return planMapper;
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
     * 读取并校验套餐编码，编码会作为订阅和权益绑定的稳定外键。
     */
    private String requiredCode(Object value) {
        String code = requiredText(value, "套餐编码不能为空", 32);
        if (!code.matches("[a-z][a-z0-9_]{1,31}")) {
            throw new IllegalArgumentException("套餐编码格式不合法");
        }
        return code;
    }

    /**
     * 读取必填文本并限制长度，避免套餐名称、编码和口径字段超出数据库定义。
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
     * 读取枚举字段，空值使用默认值，非枚举值拒绝写入套餐定义。
     */
    private String enumValue(Object value, String defaultValue, String message, String... allowedValues) {
        String text = optionalString(value);
        String normalized = text == null ? defaultValue : text;
        if (!Arrays.asList(allowedValues).contains(normalized)) {
            throw new IllegalArgumentException(message);
        }
        return normalized;
    }

    /**
     * 读取非负整数，套餐金额、排序和早期容量字段不能写入负数。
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
     * 读取布尔字段，避免前端传入任意字符串污染功能开关。
     */
    private boolean booleanValue(Object value, String message) {
        if (value instanceof Boolean) {
            return (Boolean) value;
        }
        if ("true".equals(String.valueOf(value)) || "false".equals(String.valueOf(value))) {
            return Boolean.parseBoolean(String.valueOf(value));
        }
        throw new IllegalArgumentException(message);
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
     * 生成套餐维护审计摘要，只记录运营口径字段，避免写入敏感或外部凭据信息。
     */
    private String planAuditDetail(String actionName, Plan plan) {
        return actionName + " code=" + plan.getCode()
                + ", name=" + plan.getName()
                + ", status=" + plan.getStatus()
                + ", billingCycle=" + plan.getBillingCycle()
                + ", priceMode=" + plan.getPriceMode()
                + ", priceCent=" + plan.getPriceCent()
                + ", memberLimit=" + plan.getMemberLimit()
                + ", customerLimit=" + plan.getCustomerLimit()
                + ", leadLimit=" + plan.getLeadLimit()
                + ", monthlyExportLimit=" + plan.getMonthlyExportLimit()
                + ", automationRuleLimit=" + plan.getAutomationRuleLimit()
                + ", reportLevel=" + plan.getReportLevel();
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
