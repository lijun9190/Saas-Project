package com.aicode.saas.service;

import com.aicode.saas.module.billing.mapper.PlanEntitlementMapper;
import com.aicode.saas.module.billing.mapper.PlanMapper;
import com.aicode.saas.module.billing.model.Plan;
import com.aicode.saas.module.billing.model.PlanEntitlementDefinition;
import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.stereotype.Service;

import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * 平台套餐查询服务，负责套餐列表、套餐展示字段和演示兜底套餐读取。
 */
@Service
public class PlatformPlanQueryService {
    private final ObjectProvider<PlanMapper> planMapperProvider;
    private final ObjectProvider<PlanEntitlementMapper> entitlementMapperProvider;

    /**
     * 注入套餐 Mapper，Mapper 不可用时使用演示套餐兜底以兼容无数据库场景。
     */
    public PlatformPlanQueryService(ObjectProvider<PlanMapper> planMapperProvider) {
        this(planMapperProvider, null);
    }

    /**
     * 注入套餐和权益 Mapper，平台套餐页可同时展示套餐定义和正式商用权益摘要。
     */
    @Autowired
    public PlatformPlanQueryService(ObjectProvider<PlanMapper> planMapperProvider,
                                    ObjectProvider<PlanEntitlementMapper> entitlementMapperProvider) {
        this.planMapperProvider = planMapperProvider;
        this.entitlementMapperProvider = entitlementMapperProvider;
    }

    /**
     * 查询套餐列表，供租户订阅页和平台套餐配置页复用。
     */
    public List<Map<String, Object>> plans() {
        PlanMapper planMapper = planMapperProvider.getIfAvailable();
        if (planMapper != null) {
            List<Plan> persistedPlans = planMapper.selectList(null);
            if (persistedPlans != null && !persistedPlans.isEmpty()) {
                List<Map<String, Object>> rows = new ArrayList<>();
                for (Plan plan : persistedPlans) {
                    rows.add(planRow(plan));
                }
                return rows;
            }
        }
        return demoPlans();
    }

    /**
     * 按套餐编码查询服务端套餐定义，优先读取真实套餐表，缺失时使用演示套餐兜底。
     */
    public Plan findPlan(String planCode) {
        PlanMapper planMapper = planMapperProvider.getIfAvailable();
        if (planMapper != null) {
            Plan plan = planMapper.selectById(planCode);
            if (plan != null) {
                return plan;
            }
        }
        for (Map<String, Object> demoPlan : demoPlans()) {
            if (planCode.equals(demoPlan.get("code"))) {
                return new Plan(
                        String.valueOf(demoPlan.get("code")),
                        String.valueOf(demoPlan.get("name")),
                        String.valueOf(demoPlan.get("description")),
                        String.valueOf(demoPlan.get("status")),
                        String.valueOf(demoPlan.get("billingCycle")),
                        (Integer) demoPlan.get("priceCent"),
                        String.valueOf(demoPlan.get("priceMode")),
                        (Integer) demoPlan.get("sortOrder"),
                        (Integer) demoPlan.get("memberLimit"),
                        (Integer) demoPlan.get("customerLimit"),
                        (Integer) demoPlan.get("leadLimit"),
                        Boolean.TRUE.equals(demoPlan.get("exportEnabled")),
                        Boolean.TRUE.equals(demoPlan.get("analyticsEnabled")),
                        (Integer) demoPlan.get("monthlyExportLimit"),
                        (Integer) demoPlan.get("automationRuleLimit"),
                        String.valueOf(demoPlan.get("reportLevel"))
                );
            }
        }
        return null;
    }

    /**
     * 查询套餐名称，真实套餐缺失时保留套餐编码方便平台发现历史订单脏数据。
     */
    public String planName(String planCode) {
        Plan plan = findPlan(planCode);
        return plan == null ? "套餐-" + planCode : plan.getName();
    }

    /**
     * 将套餐实体转换为前端页面需要的统一字段结构。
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
                "reportLevel", plan.getReportLevel(),
                "entitlements", entitlementRows(plan.getCode())
        );
    }

    /**
     * 查询指定套餐的正式商用权益摘要，Mapper 不可用时返回空列表以兼容旧测试和演示模式。
     */
    public List<Map<String, Object>> entitlementRows(String planCode) {
        PlanEntitlementMapper entitlementMapper = entitlementMapperProvider == null
                ? null : entitlementMapperProvider.getIfAvailable();
        if (entitlementMapper == null) {
            return Collections.emptyList();
        }
        List<PlanEntitlementDefinition> definitions = entitlementMapper.selectList(
                new QueryWrapper<PlanEntitlementDefinition>()
                        .eq("plan_code", planCode)
                        .orderByAsc("display_order")
                        .orderByAsc("id"));
        if (definitions == null || definitions.isEmpty()) {
            return Collections.emptyList();
        }
        List<Map<String, Object>> rows = new ArrayList<>();
        for (PlanEntitlementDefinition definition : definitions) {
            if (definition != null && planCode.equals(definition.getPlanCode())) {
                rows.add(row(
                        "id", definition.getId(),
                        "planCode", definition.getPlanCode(),
                        "entitlementCode", definition.getEntitlementCode(),
                        "entitlementName", definition.getEntitlementName(),
                        "entitlementType", definition.getEntitlementType(),
                        "enabled", definition.isEnabled(),
                        "limitValue", definition.getLimitValue(),
                        "unit", definition.getUnit(),
                        "allowOverage", definition.isAllowOverage(),
                        "displayOrder", definition.getDisplayOrder()
                ));
            }
        }
        return rows;
    }

    /**
     * 返回演示套餐数据，作为数据库未启用或套餐表尚未初始化时的页面兜底。
     */
    private List<Map<String, Object>> demoPlans() {
        List<Map<String, Object>> rows = new ArrayList<>();
        rows.add(row("code", "free", "name", "免费版", "description", "适合体验和演示的免费套餐",
                "status", "active", "billingCycle", "monthly", "priceCent", 0, "priceMode", "free",
                "sortOrder", 10, "memberLimit", 3, "customerLimit", 20,
                "leadLimit", 50, "exportEnabled", false, "analyticsEnabled", false,
                "monthlyExportLimit", 0, "automationRuleLimit", 0, "reportLevel", "none"));
        rows.add(row("code", "basic", "name", "基础版", "description", "适合小团队正式使用的基础套餐",
                "status", "active", "billingCycle", "monthly", "priceCent", 9900, "priceMode", "fixed",
                "sortOrder", 20, "memberLimit", 20, "customerLimit", 500,
                "leadLimit", 2000, "exportEnabled", true, "analyticsEnabled", false,
                "monthlyExportLimit", 20, "automationRuleLimit", 3, "reportLevel", "basic"));
        rows.add(row("code", "professional", "name", "专业版", "description", "适合需要高级报表和自动化的成长团队",
                "status", "active", "billingCycle", "monthly", "priceCent", 29900, "priceMode", "fixed",
                "sortOrder", 30, "memberLimit", 100, "customerLimit", 5000,
                "leadLimit", 20000, "exportEnabled", true, "analyticsEnabled", true,
                "monthlyExportLimit", 200, "automationRuleLimit", 20, "reportLevel", "advanced"));
        return rows;
    }

    /**
     * 构造保持插入顺序的展示行，便于前端和测试稳定读取字段。
     */
    private Map<String, Object> row(Object... values) {
        Map<String, Object> data = new LinkedHashMap<>();
        for (int i = 0; i + 1 < values.length; i += 2) {
            data.put(String.valueOf(values[i]), values[i + 1]);
        }
        return data;
    }
}
