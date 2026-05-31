package com.aicode.saas.service;

import com.aicode.saas.module.crm.mapper.OpportunityMapper;
import com.aicode.saas.module.crm.model.Opportunity;
import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;

import java.time.LocalDate;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * 租户预计收入预测服务，按开放商机金额和阶段赢率计算未来收入。
 */
@Service
public class TenantRevenueForecastService {
    private final ObjectProvider<OpportunityMapper> opportunityMapperProvider;
    private final ObjectProvider<TenantSalesProcessService> salesProcessServiceProvider;

    /**
     * 注入收入预测依赖，商机读取和阶段赢率都必须按当前租户上下文计算。
     */
    @Autowired
    public TenantRevenueForecastService(ObjectProvider<OpportunityMapper> opportunityMapperProvider,
                                        ObjectProvider<TenantSalesProcessService> salesProcessServiceProvider) {
        this.opportunityMapperProvider = opportunityMapperProvider;
        this.salesProcessServiceProvider = salesProcessServiceProvider;
    }

    /**
     * 查询租户预计收入，普通成员限定本人，owner/admin 可查看全租户预测。
     */
    public Map<String, Object> tenantRevenueForecast(Long tenantId, Long currentUserId, String roleCode,
                                                     String rangeType, String startDate, String endDate) {
        LocalDate[] range = dateRange(rangeType, startDate, endDate);
        Long ownerScope = effectiveOwnerScope(currentUserId, roleCode);
        List<Opportunity> opportunities = requireOpportunityMapper().selectList(new QueryWrapper<Opportunity>()
                .eq("tenant_id", tenantId));
        Map<String, Integer> stageWeights = stageWeights(tenantId);
        long openAmountCent = 0L;
        long forecastAmountCent = 0L;
        long wonAmountCent = 0L;
        int openCount = 0;
        int wonCount = 0;
        int probabilitySum = 0;
        for (Opportunity opportunity : opportunities) {
            if (!isCurrentScopeOpportunity(opportunity, tenantId, ownerScope)) {
                continue;
            }
            if ("open".equals(opportunity.getStatus()) && inDateRange(opportunity.getExpectedCloseDate(), range)) {
                long amount = safeAmountCent(opportunity);
                openAmountCent += amount;
                int probability = stageWeight(opportunity.getStage(), stageWeights);
                forecastAmountCent += forecastAmountCent(tenantId, opportunity, amount, probability);
                probabilitySum += probability;
                openCount++;
            }
            if ("won".equals(opportunity.getStatus()) && inDateRange(opportunity.getUpdatedAt() == null
                    ? null : opportunity.getUpdatedAt().toLocalDate(), range)) {
                wonAmountCent += safeAmountCent(opportunity);
                wonCount++;
            }
        }
        return row("rangeType", normalizeRangeType(rangeType), "startDate", range[0], "endDate", range[1],
                "openAmountCent", openAmountCent, "forecastAmountCent", forecastAmountCent,
                "wonAmountCent", wonAmountCent, "openOpportunityCount", openCount,
                "wonOpportunityCount", wonCount,
                "averageForecastProbability", openCount == 0 ? 0 : Math.round(probabilitySum * 1.0f / openCount));
    }

    /**
     * 统一调用销售流程服务计算预测金额，服务缺失时回落到已读取的阶段赢率。
     */
    private long forecastAmountCent(Long tenantId, Opportunity opportunity, long amount, int fallbackProbability) {
        TenantSalesProcessService service = salesProcessServiceProvider == null ? null : salesProcessServiceProvider.getIfAvailable();
        if (service == null) {
            return amount * fallbackProbability / 100;
        }
        return service.forecastAmountCent(tenantId, opportunity.getPipelineCode(), opportunity.getStage(), amount);
    }

    /**
     * 解析预测时间范围，默认本月，自定义范围使用闭区间日期。
     */
    private LocalDate[] dateRange(String rangeType, String startDate, String endDate) {
        String type = normalizeRangeType(rangeType);
        LocalDate today = LocalDate.now();
        if ("quarter".equals(type)) {
            int firstMonth = ((today.getMonthValue() - 1) / 3) * 3 + 1;
            LocalDate start = LocalDate.of(today.getYear(), firstMonth, 1);
            return new LocalDate[] {start, start.plusMonths(3).minusDays(1)};
        }
        if ("year".equals(type)) {
            LocalDate start = today.withDayOfYear(1);
            return new LocalDate[] {start, start.plusYears(1).minusDays(1)};
        }
        if ("custom".equals(type)) {
            return new LocalDate[] {LocalDate.parse(startDate), LocalDate.parse(endDate)};
        }
        LocalDate start = today.withDayOfMonth(1);
        return new LocalDate[] {start, start.plusMonths(1).minusDays(1)};
    }

    /**
     * 读取租户阶段赢率配置，配置服务缺失时使用默认销售阶段权重。
     */
    @SuppressWarnings("unchecked")
    private Map<String, Integer> stageWeights(Long tenantId) {
        Map<String, Integer> weights = defaultStageWeights();
        TenantSalesProcessService service = salesProcessServiceProvider == null ? null : salesProcessServiceProvider.getIfAvailable();
        if (service == null) {
            return weights;
        }
        Object stages = service.tenantSalesProcess(tenantId).get("stages");
        if (stages instanceof List) {
            for (Map<String, Object> stage : (List<Map<String, Object>>) stages) {
                weights.put(String.valueOf(stage.get("stageCode")), intValue(stage.get("winProbability")));
            }
        }
        return weights;
    }

    /**
     * 默认阶段赢率兼容未配置销售流程的旧租户。
     */
    private Map<String, Integer> defaultStageWeights() {
        Map<String, Integer> weights = new LinkedHashMap<>();
        weights.put("qualified", 30);
        weights.put("proposal", 55);
        weights.put("negotiation", 75);
        weights.put("won", 100);
        weights.put("lost", 0);
        return weights;
    }

    private String normalizeRangeType(String value) {
        if ("quarter".equals(value) || "year".equals(value) || "custom".equals(value)) {
            return value;
        }
        return "month";
    }

    private boolean inDateRange(LocalDate value, LocalDate[] range) {
        return value != null && !value.isBefore(range[0]) && !value.isAfter(range[1]);
    }

    private Long effectiveOwnerScope(Long currentUserId, String roleCode) {
        return roleCode == null || "owner".equals(roleCode) || "admin".equals(roleCode) ? null : currentUserId;
    }

    private boolean isCurrentScopeOpportunity(Opportunity opportunity, Long tenantId, Long ownerScope) {
        return opportunity != null && tenantId.equals(opportunity.getTenantId())
                && (ownerScope == null || ownerScope.equals(opportunity.getOwnerUserId()));
    }

    private int stageWeight(String stage, Map<String, Integer> weights) {
        Integer weight = weights.get(stage);
        return weight == null ? 0 : weight;
    }

    private long safeAmountCent(Opportunity opportunity) {
        return opportunity.getAmountCent() == null ? 0L : opportunity.getAmountCent().longValue();
    }

    private int intValue(Object value) {
        if (value == null || String.valueOf(value).trim().isEmpty()) {
            return 0;
        }
        return Integer.parseInt(String.valueOf(value));
    }

    private OpportunityMapper requireOpportunityMapper() {
        OpportunityMapper mapper = opportunityMapperProvider == null ? null : opportunityMapperProvider.getIfAvailable();
        if (mapper == null) {
            throw new IllegalStateException("商机数据源不可用");
        }
        return mapper;
    }

    private Map<String, Object> row(Object... values) {
        Map<String, Object> data = new LinkedHashMap<>();
        for (int i = 0; i < values.length; i += 2) {
            data.put(String.valueOf(values[i]), values[i + 1]);
        }
        return data;
    }
}
