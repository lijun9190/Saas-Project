package com.aicode.saas.service;

import com.aicode.saas.module.audit.mapper.AuditLogMapper;
import com.aicode.saas.module.audit.model.AuditLog;
import com.aicode.saas.module.billing.mapper.PlanMapper;
import com.aicode.saas.module.billing.model.Plan;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;

import java.util.Map;

/**
 * 平台套餐命令服务，负责平台套餐定义编辑和相关审计写入。
 */
@Service
public class PlatformPlanCommandService {
    private final ObjectProvider<PlanMapper> planMapperProvider;
    private final ObjectProvider<AuditLogMapper> auditLogMapperProvider;
    private final PlatformPlanQueryService platformPlanQueryService;

    /**
     * 注入套餐写操作所需 Mapper 和查询服务，写操作完成后复用查询服务生成套餐返回行。
     */
    @Autowired
    public PlatformPlanCommandService(ObjectProvider<PlanMapper> planMapperProvider,
                                      ObjectProvider<AuditLogMapper> auditLogMapperProvider,
                                      PlatformPlanQueryService platformPlanQueryService) {
        this.planMapperProvider = planMapperProvider;
        this.auditLogMapperProvider = auditLogMapperProvider;
        this.platformPlanQueryService = platformPlanQueryService;
    }

    /**
     * 平台编辑套餐配置，真实更新 billing_plan，后续订单金额和套餐权益都会以更新后的服务端定义为准。
     */
    public Map<String, Object> updatePlatformPlan(Long actorUserId, String planCode, Map<String, Object> body) {
        String name = stringValue(body.get("name"), "套餐名称不能为空");
        int priceCent = nonNegativeIntValue(body.get("priceCent"), "套餐价格不能为空", "套餐价格不能小于 0");
        int memberLimit = positiveIntValue(body.get("memberLimit"), "成员上限不能为空", "成员上限必须大于 0");
        int customerLimit = positiveIntValue(body.get("customerLimit"), "客户上限不能为空", "客户上限必须大于 0");
        boolean exportEnabled = booleanValue(body.get("exportEnabled"));
        boolean analyticsEnabled = booleanValue(body.get("analyticsEnabled"));
        PlanMapper planMapper = requirePlanMapper();
        Plan plan = planMapper.selectById(planCode);
        if (plan == null) {
            throw new IllegalArgumentException("套餐不存在");
        }
        plan.updateDefinition(name, priceCent, memberLimit, customerLimit, exportEnabled, analyticsEnabled);
        planMapper.updateById(plan);
        writePlatformAuditLog(actorUserId, "plan.updated", planUpdateAuditDetail(plan));
        return platformPlanQueryService.planRow(plan);
    }

    /**
     * 获取套餐 Mapper，平台编辑套餐必须真实落库，不能只返回前端临时状态。
     */
    private PlanMapper requirePlanMapper() {
        PlanMapper planMapper = planMapperProvider.getIfAvailable();
        if (planMapper == null) {
            throw new IllegalStateException("套餐查询组件不可用");
        }
        return planMapper;
    }

    /**
     * 写入平台级审计日志，Mapper 不可用时跳过以兼容无数据库演示和单元测试。
     */
    private void writePlatformAuditLog(Long actorUserId, String action, String detail) {
        AuditLogMapper auditLogMapper = auditLogMapperProvider.getIfAvailable();
        if (auditLogMapper != null) {
            auditLogMapper.insert(new AuditLog(null, null, actorUserId, action, detail));
        }
    }

    /**
     * 生成套餐编辑审计摘要，只记录运营配置字段，避免写入无关或敏感信息。
     */
    private String planUpdateAuditDetail(Plan plan) {
        return "套餐 " + plan.getCode()
                + " 更新为名称=" + plan.getName()
                + "，价格=" + plan.getPriceCent()
                + "，成员上限=" + plan.getMemberLimit()
                + "，客户上限=" + plan.getCustomerLimit()
                + "，线索上限=" + plan.getLeadLimit()
                + "，导出=" + plan.isExportEnabled()
                + "，看板=" + plan.isAnalyticsEnabled()
                + "，月导出上限=" + plan.getMonthlyExportLimit()
                + "，自动化规则上限=" + plan.getAutomationRuleLimit()
                + "，报表等级=" + plan.getReportLevel();
    }

    /**
     * 读取必填文本参数并做基础清洗，避免空名称写入套餐定义。
     */
    private String stringValue(Object value, String message) {
        if (value == null || String.valueOf(value).trim().isEmpty()) {
            throw new IllegalArgumentException(message);
        }
        return String.valueOf(value).trim();
    }

    /**
     * 读取非负整数参数，平台套餐价格允许为 0 以支持免费版，但不允许负数破坏订单金额。
     */
    private int nonNegativeIntValue(Object value, String missingMessage, String negativeMessage) {
        int parsedValue = intValue(value, missingMessage);
        if (parsedValue < 0) {
            throw new IllegalArgumentException(negativeMessage);
        }
        return parsedValue;
    }

    /**
     * 读取正整数参数，套餐成员和客户容量必须大于 0 才能参与权益校验。
     */
    private int positiveIntValue(Object value, String missingMessage, String invalidMessage) {
        int parsedValue = intValue(value, missingMessage);
        if (parsedValue <= 0) {
            throw new IllegalArgumentException(invalidMessage);
        }
        return parsedValue;
    }

    /**
     * 读取整数参数，兼容 JSON 数字和字符串数字，错误时返回清晰业务提示。
     */
    private int intValue(Object value, String message) {
        if (value == null || String.valueOf(value).trim().isEmpty()) {
            throw new IllegalArgumentException(message);
        }
        try {
            return Integer.parseInt(String.valueOf(value).trim());
        } catch (NumberFormatException ex) {
            throw new IllegalArgumentException(message);
        }
    }

    /**
     * 读取布尔开关参数，平台功能权益只接受明确的 true 或 false。
     */
    private boolean booleanValue(Object value) {
        if (value instanceof Boolean) {
            return (Boolean) value;
        }
        if ("true".equals(String.valueOf(value)) || "false".equals(String.valueOf(value))) {
            return Boolean.parseBoolean(String.valueOf(value));
        }
        throw new IllegalArgumentException("功能开关必须是布尔值");
    }
}
