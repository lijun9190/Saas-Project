package com.aicode.saas.service;

import com.aicode.saas.module.crm.mapper.MemberSalesTargetMapper;
import com.aicode.saas.module.crm.mapper.OpportunityMapper;
import com.aicode.saas.module.crm.model.MemberSalesTarget;
import com.aicode.saas.module.crm.model.Opportunity;
import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;

import java.time.LocalDate;
import java.time.YearMonth;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * 租户目标偏差分析服务，负责对比成员目标、已赢单、预测和缺口。
 */
@Service
public class TenantGoalVarianceReportService {
    private final ObjectProvider<MemberSalesTargetMapper> memberSalesTargetMapperProvider;
    private final ObjectProvider<OpportunityMapper> opportunityMapperProvider;
    private ObjectProvider<TenantOpportunityForecastCalculationService> forecastCalculationServiceProvider;

    /**
     * 注入目标和商机依赖，目标偏差分析统一在租户范围内计算。
     */
    @Autowired
    public TenantGoalVarianceReportService(ObjectProvider<MemberSalesTargetMapper> memberSalesTargetMapperProvider,
                                           ObjectProvider<OpportunityMapper> opportunityMapperProvider) {
        this.memberSalesTargetMapperProvider = memberSalesTargetMapperProvider;
        this.opportunityMapperProvider = opportunityMapperProvider;
    }

    /**
     * 查询目标偏差分析，当前实现以成员维度为准并预留部门、产品、来源维度字段。
     */
    public Map<String, Object> variance(Long tenantId, Map<String, Object> params) {
        String dimension = optional(params.get("dimension"), "member");
        String periodKey = optional(params.get("periodKey"), YearMonth.now().toString());
        if (!java.util.Arrays.asList("member", "department", "product", "source").contains(dimension)) {
            throw new IllegalArgumentException("目标维度不支持");
        }
        List<MemberSalesTarget> targets = requireTargetMapper().selectList(new QueryWrapper<MemberSalesTarget>().eq("tenant_id", tenantId));
        List<Opportunity> opportunities = requireOpportunityMapper().selectList(new QueryWrapper<Opportunity>().eq("tenant_id", tenantId));
        LocalDate[] periodRange = monthRange(periodKey);
        List<Map<String, Object>> rows = new ArrayList<>();
        for (MemberSalesTarget target : targets) {
            if (target == null || !tenantId.equals(target.getTenantId()) || !periodKey.equals(target.getTargetPeriodKey())) {
                continue;
            }
            long actual = actualAmount(tenantId, target.getOwnerUserId(), opportunities);
            long openForecast = openForecastAmount(tenantId, target.getOwnerUserId(), opportunities, periodRange);
            long forecast = actual + openForecast;
            long targetAmount = target.getTargetAmountCent() == null ? 0L : target.getTargetAmountCent();
            rows.add(row("dimension", dimension, "dimensionValue", String.valueOf(target.getOwnerUserId()),
                    "ownerUserId", target.getOwnerUserId(), "periodKey", periodKey,
                    "targetAmountCent", targetAmount, "actualAmountCent", actual,
                    "forecastAmountCent", forecast, "gapAmountCent", actual - targetAmount,
                    "reasonSummary", reasonSummary(targetAmount, actual, forecast)));
        }
        return row("dimension", dimension, "periodKey", periodKey, "rows", rows);
    }

    /**
     * 注入统一预测计算服务，目标偏差不再使用固定比例估算开放商机。
     */
    @Autowired(required = false)
    public void setForecastCalculationServiceProvider(
            ObjectProvider<TenantOpportunityForecastCalculationService> forecastCalculationServiceProvider) {
        this.forecastCalculationServiceProvider = forecastCalculationServiceProvider;
    }

    private long actualAmount(Long tenantId, Long ownerUserId, List<Opportunity> opportunities) {
        long amount = 0L;
        for (Opportunity opportunity : opportunities) {
            if (opportunity != null && tenantId.equals(opportunity.getTenantId())
                    && ownerUserId.equals(opportunity.getOwnerUserId()) && "won".equals(opportunity.getStatus())) {
                amount += opportunity.getAmountCent() == null ? 0L : opportunity.getAmountCent();
            }
        }
        return amount;
    }

    private long openForecastAmount(Long tenantId, Long ownerUserId, List<Opportunity> opportunities,
                                    LocalDate[] periodRange) {
        long amount = 0L;
        List<TenantOpportunityForecastCalculationService.OpportunityForecastSummary> summaries =
                forecastCalculationService().summarizeOpportunities(tenantId, opportunities,
                        Collections.singletonList(ownerUserId), periodRange[0], periodRange[1]);
        for (TenantOpportunityForecastCalculationService.OpportunityForecastSummary summary : summaries) {
            if (summary.isOpen() && summary.isInPeriod()) {
                amount += summary.getForecastAmountCent();
            }
        }
        return amount;
    }

    /**
     * 目标偏差当前按月度目标计算，周期键异常时返回空周期避免误计预测。
     */
    private LocalDate[] monthRange(String periodKey) {
        try {
            YearMonth month = YearMonth.parse(periodKey);
            return new LocalDate[] {month.atDay(1), month.atEndOfMonth()};
        } catch (RuntimeException ex) {
            return new LocalDate[] {null, null};
        }
    }

    private String reasonSummary(long target, long actual, long forecast) {
        if (actual >= target) {
            return "实际已达成目标";
        }
        if (forecast < target) {
            return "预测不足，需补充高质量商机";
        }
        return "预测可达成，需推进在途商机";
    }

    private MemberSalesTargetMapper requireTargetMapper() {
        MemberSalesTargetMapper mapper = memberSalesTargetMapperProvider == null ? null : memberSalesTargetMapperProvider.getIfAvailable();
        if (mapper == null) {
            throw new IllegalStateException("销售目标数据源不可用");
        }
        return mapper;
    }

    private OpportunityMapper requireOpportunityMapper() {
        OpportunityMapper mapper = opportunityMapperProvider == null ? null : opportunityMapperProvider.getIfAvailable();
        if (mapper == null) {
            throw new IllegalStateException("商机数据源不可用");
        }
        return mapper;
    }

    private String optional(Object value, String fallback) {
        return value == null || String.valueOf(value).trim().isEmpty() ? fallback : String.valueOf(value).trim();
    }

    /**
     * 获取统一预测计算服务，未注入时使用默认阶段赢率保持旧测试构造可运行。
     */
    private TenantOpportunityForecastCalculationService forecastCalculationService() {
        TenantOpportunityForecastCalculationService service = forecastCalculationServiceProvider == null
                ? null : forecastCalculationServiceProvider.getIfAvailable();
        return service == null ? new TenantOpportunityForecastCalculationService(null) : service;
    }

    private Map<String, Object> row(Object... values) {
        Map<String, Object> data = new LinkedHashMap<>();
        for (int i = 0; i < values.length; i += 2) {
            data.put(String.valueOf(values[i]), values[i + 1]);
        }
        return data;
    }
}
