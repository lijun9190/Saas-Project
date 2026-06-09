package com.aicode.saas.service;

import com.aicode.saas.module.crm.mapper.OpportunityMapper;
import com.aicode.saas.module.crm.model.Opportunity;
import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;

import java.time.LocalDate;
import java.util.Collections;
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
    private ObjectProvider<TenantOpportunityForecastCalculationService> forecastCalculationServiceProvider;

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
        List<TenantOpportunityForecastCalculationService.OpportunityForecastSummary> summaries =
                forecastCalculationService().summarizeOpportunities(tenantId, opportunities,
                        ownerScopeIds(ownerScope), range[0], range[1]);
        long openAmountCent = 0L;
        long forecastAmountCent = 0L;
        long wonAmountCent = 0L;
        int openCount = 0;
        int wonCount = 0;
        int probabilitySum = 0;
        for (int i = 0; i < opportunities.size(); i++) {
            Opportunity opportunity = opportunities.get(i);
            if (!isCurrentScopeOpportunity(opportunity, tenantId, ownerScope)) {
                continue;
            }
            TenantOpportunityForecastCalculationService.OpportunityForecastSummary summary = summaries.get(i);
            if (summary.isOpen() && summary.isInPeriod()) {
                openAmountCent += summary.getOpenAmountCent();
                forecastAmountCent += summary.getForecastAmountCent();
                probabilitySum += summary.getWinProbability();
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
     * 注入统一预测计算服务，收入预测与其他页面共用同一阶段赢率和预测金额口径。
     */
    @Autowired(required = false)
    public void setForecastCalculationServiceProvider(
            ObjectProvider<TenantOpportunityForecastCalculationService> forecastCalculationServiceProvider) {
        this.forecastCalculationServiceProvider = forecastCalculationServiceProvider;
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

    /**
     * 将旧单负责人范围转换为统一预测服务使用的负责人集合。
     */
    private List<Long> ownerScopeIds(Long ownerScope) {
        return ownerScope == null ? null : Collections.singletonList(ownerScope);
    }

    private boolean isCurrentScopeOpportunity(Opportunity opportunity, Long tenantId, Long ownerScope) {
        return opportunity != null && tenantId.equals(opportunity.getTenantId())
                && (ownerScope == null || ownerScope.equals(opportunity.getOwnerUserId()));
    }

    private long safeAmountCent(Opportunity opportunity) {
        return opportunity.getAmountCent() == null ? 0L : opportunity.getAmountCent().longValue();
    }

    /**
     * 获取统一预测计算服务，测试路径未注入时用销售流程服务构造兼容实例。
     */
    private TenantOpportunityForecastCalculationService forecastCalculationService() {
        TenantOpportunityForecastCalculationService service = forecastCalculationServiceProvider == null
                ? null : forecastCalculationServiceProvider.getIfAvailable();
        return service == null
                ? new TenantOpportunityForecastCalculationService(salesProcessServiceProvider)
                : service;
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
