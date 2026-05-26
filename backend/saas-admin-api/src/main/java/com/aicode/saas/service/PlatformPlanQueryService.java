package com.aicode.saas.service;

import com.aicode.saas.module.billing.mapper.PlanMapper;
import com.aicode.saas.module.billing.model.Plan;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * 平台套餐查询服务，负责套餐列表读取、演示套餐兜底和套餐展示字段转换。
 */
@Service
public class PlatformPlanQueryService {
    private final ObjectProvider<PlanMapper> planMapperProvider;

    /**
     * 注入套餐 Mapper，可用时优先读取真实套餐表，不可用时回落演示套餐。
     */
    @Autowired
    public PlatformPlanQueryService(ObjectProvider<PlanMapper> planMapperProvider) {
        this.planMapperProvider = planMapperProvider;
    }

    /**
     * 查询套餐列表，优先读取真实套餐表；无真实数据时返回演示套餐，保证前端套餐选择可用。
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
     * 根据套餐编码查询套餐定义，真实套餐缺失时回落演示套餐，支撑支付和订阅链路兼容无库测试场景。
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
                        (Integer) demoPlan.get("priceCent"),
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
     * 将套餐定义转换为接口字段，统一真实套餐和演示套餐的响应结构。
     */
    public Map<String, Object> planRow(Plan plan) {
        return row(
                "code", plan.getCode(),
                "name", plan.getName(),
                "priceCent", plan.getPriceCent(),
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
     * 返回演示套餐兜底数据，避免无数据库测试场景下套餐、订阅和支付链路不可用。
     */
    private List<Map<String, Object>> demoPlans() {
        List<Map<String, Object>> rows = new ArrayList<>();
        rows.add(row("code", "free", "name", "免费版", "priceCent", 0, "memberLimit", 3,
                "customerLimit", 20, "leadLimit", 50, "exportEnabled", false, "analyticsEnabled", false,
                "monthlyExportLimit", 0, "automationRuleLimit", 0, "reportLevel", "none"));
        rows.add(row("code", "basic", "name", "基础版", "priceCent", 9900, "memberLimit", 20,
                "customerLimit", 500, "leadLimit", 2000, "exportEnabled", true, "analyticsEnabled", false,
                "monthlyExportLimit", 20, "automationRuleLimit", 3, "reportLevel", "basic"));
        rows.add(row("code", "professional", "name", "专业版", "priceCent", 29900, "memberLimit", 100,
                "customerLimit", 5000, "leadLimit", 20000, "exportEnabled", true, "analyticsEnabled", true,
                "monthlyExportLimit", 200, "automationRuleLimit", 20, "reportLevel", "advanced"));
        return rows;
    }

    /**
     * 生成稳定顺序的 Map，便于接口响应和测试断言保持一致。
     */
    private Map<String, Object> row(Object... values) {
        Map<String, Object> data = new LinkedHashMap<>();
        for (int i = 0; i + 1 < values.length; i += 2) {
            data.put(String.valueOf(values[i]), values[i + 1]);
        }
        return data;
    }
}
