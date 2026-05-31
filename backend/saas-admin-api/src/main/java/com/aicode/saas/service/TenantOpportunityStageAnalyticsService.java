package com.aicode.saas.service;

import com.aicode.saas.module.crm.mapper.OpportunityMapper;
import com.aicode.saas.module.crm.mapper.OpportunityStageHistoryMapper;
import com.aicode.saas.module.crm.model.Opportunity;
import com.aicode.saas.module.crm.model.OpportunityStageHistory;
import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;

import java.time.LocalDateTime;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * 商机阶段分析服务，基于阶段历史计算阶段停留、销售周期和超期风险。
 */
@Service
public class TenantOpportunityStageAnalyticsService {
    private final ObjectProvider<OpportunityMapper> opportunityMapperProvider;
    private final ObjectProvider<OpportunityStageHistoryMapper> historyMapperProvider;
    private final ObjectProvider<TenantSalesProcessService> salesProcessServiceProvider;

    /**
     * 注入商机、阶段历史和销售流程配置依赖，分析口径始终按当前租户读取。
     */
    @Autowired
    public TenantOpportunityStageAnalyticsService(ObjectProvider<OpportunityMapper> opportunityMapperProvider,
                                                  ObjectProvider<OpportunityStageHistoryMapper> historyMapperProvider,
                                                  ObjectProvider<TenantSalesProcessService> salesProcessServiceProvider) {
        this.opportunityMapperProvider = opportunityMapperProvider;
        this.historyMapperProvider = historyMapperProvider;
        this.salesProcessServiceProvider = salesProcessServiceProvider;
    }

    /**
     * 查询单个商机阶段分析，历史缺失时回落到商机创建时间到当前阶段的停留。
     */
    public Map<String, Object> stageAnalytics(Long tenantId, Long opportunityId) {
        Opportunity opportunity = requireOpportunityMapper().selectOne(new QueryWrapper<Opportunity>()
                .eq("tenant_id", tenantId)
                .eq("id", opportunityId));
        if (opportunity == null) {
            throw new IllegalArgumentException("商机不存在或不属于当前企业");
        }
        List<OpportunityStageHistory> histories = requireHistoryMapper().selectList(new QueryWrapper<OpportunityStageHistory>()
                .eq("tenant_id", tenantId)
                .eq("opportunity_id", opportunityId)
                .orderByAsc("changed_at"));
        List<Map<String, Object>> stages = stageRows(tenantId, opportunity, histories);
        int overdueCount = 0;
        for (Map<String, Object> stage : stages) {
            if (Boolean.TRUE.equals(stage.get("overdue"))) {
                overdueCount++;
            }
        }
        return row("opportunityId", opportunityId,
                "salesCycleDays", daysBetween(opportunity.getCreatedAt(), LocalDateTime.now()),
                "overdueStageCount", overdueCount,
                "stages", stages);
    }

    /**
     * 将阶段历史转换为连续停留区间，当前阶段截止到当前时间。
     */
    private List<Map<String, Object>> stageRows(Long tenantId, Opportunity opportunity,
                                                List<OpportunityStageHistory> histories) {
        List<Map<String, Object>> rows = new ArrayList<>();
        if (histories == null || histories.isEmpty()) {
            addStageRow(rows, tenantId, opportunity.getPipelineCode(), opportunity.getStage(),
                    stageName(tenantId, opportunity.getPipelineCode(), opportunity.getStage()),
                    daysBetween(opportunity.getCreatedAt(), LocalDateTime.now()));
            return rows;
        }
        for (int i = 0; i < histories.size(); i++) {
            OpportunityStageHistory current = histories.get(i);
            LocalDateTime start = current.getChangedAt();
            LocalDateTime end = i + 1 < histories.size() ? histories.get(i + 1).getChangedAt() : LocalDateTime.now();
            addStageRow(rows, tenantId, opportunity.getPipelineCode(), current.getToStage(),
                    stageName(tenantId, opportunity.getPipelineCode(), current.getToStage()),
                    daysBetween(start, end));
        }
        return rows;
    }

    /**
     * 追加阶段停留行，并按销售流程建议停留天数标记超期。
     */
    private void addStageRow(List<Map<String, Object>> rows, Long tenantId, String pipelineCode,
                             String stage, String stageName, long stayDays) {
        int stayLimitDays = stayLimitDays(tenantId, pipelineCode, stage);
        rows.add(row("stage", stage, "stageName", stageName, "stayDays", stayDays,
                "stayLimitDays", stayLimitDays, "overdue", stayLimitDays > 0 && stayDays > stayLimitDays));
    }

    private int stayLimitDays(Long tenantId, String pipelineCode, String stage) {
        TenantSalesProcessService service = salesProcessService();
        if (service == null) {
            return 0;
        }
        return service.stageStayLimitDays(tenantId, pipelineCode, stage);
    }

    private String stageName(Long tenantId, String pipelineCode, String stage) {
        TenantSalesProcessService service = salesProcessService();
        return service == null ? stage : service.stageName(tenantId, pipelineCode, stage);
    }

    private long daysBetween(LocalDateTime start, LocalDateTime end) {
        if (start == null || end == null) {
            return 0L;
        }
        return Math.max(0L, ChronoUnit.DAYS.between(start, end));
    }

    private TenantSalesProcessService salesProcessService() {
        return salesProcessServiceProvider == null ? null : salesProcessServiceProvider.getIfAvailable();
    }

    private OpportunityMapper requireOpportunityMapper() {
        OpportunityMapper mapper = opportunityMapperProvider == null ? null : opportunityMapperProvider.getIfAvailable();
        if (mapper == null) {
            throw new IllegalStateException("商机数据源不可用");
        }
        return mapper;
    }

    private OpportunityStageHistoryMapper requireHistoryMapper() {
        OpportunityStageHistoryMapper mapper = historyMapperProvider == null ? null : historyMapperProvider.getIfAvailable();
        if (mapper == null) {
            throw new IllegalStateException("商机阶段历史组件不可用");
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
