package com.aicode.saas.service;

import com.aicode.saas.module.crm.mapper.OpportunityMapper;
import com.aicode.saas.module.crm.model.Opportunity;
import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * 租户销售漏斗报表服务，负责阶段汇总、阶段钻取和明细导出内容生成。
 */
@Service
public class TenantFunnelReportService {
    private final ObjectProvider<OpportunityMapper> opportunityMapperProvider;
    private final TenantReportFilterService reportFilterService;

    /**
     * 注入漏斗报表依赖，筛选条件统一交由报表筛选服务规范化。
     */
    @Autowired
    public TenantFunnelReportService(ObjectProvider<OpportunityMapper> opportunityMapperProvider,
                                     TenantReportFilterService reportFilterService) {
        this.opportunityMapperProvider = opportunityMapperProvider;
        this.reportFilterService = reportFilterService;
    }

    /**
     * 按漏斗阶段钻取商机明细，并返回可下载 CSV 文本。
     */
    public Map<String, Object> stageDrillDown(Long tenantId, Long currentUserId, String roleCode,
                                              String stage, Map<String, Object> params) {
        Map<String, Object> filter = reportFilterService.normalizeFilters(tenantId, currentUserId, roleCode, params);
        List<Map<String, Object>> rows = new ArrayList<>();
        long amountCent = 0L;
        for (Opportunity opportunity : requireOpportunityMapper().selectList(new QueryWrapper<Opportunity>().eq("tenant_id", tenantId))) {
            if (!matches(opportunity, tenantId, filter, stage)) {
                continue;
            }
            amountCent += safeAmountCent(opportunity);
            rows.add(row("id", opportunity.getId(), "name", opportunity.getName(),
                    "stage", opportunity.getStage(), "amountCent", safeAmountCent(opportunity),
                    "ownerUserId", opportunity.getOwnerUserId()));
        }
        return row("stage", stage, "count", rows.size(), "amountCent", amountCent,
                "averageAmountCent", rows.isEmpty() ? 0L : amountCent / rows.size(),
                "opportunities", rows, "exportCsv", exportCsv(rows));
    }

    private boolean matches(Opportunity opportunity, Long tenantId, Map<String, Object> filter, String stage) {
        if (opportunity == null || !tenantId.equals(opportunity.getTenantId()) || !stage.equals(opportunity.getStage())) {
            return false;
        }
        Long ownerUserId = (Long) filter.get("ownerUserId");
        return ownerUserId == null || ownerUserId.equals(opportunity.getOwnerUserId());
    }

    private String exportCsv(List<Map<String, Object>> rows) {
        StringBuilder builder = new StringBuilder("商机ID,商机名称,阶段,金额分,负责人ID\n");
        for (Map<String, Object> row : rows) {
            builder.append(row.get("id")).append(',')
                    .append(row.get("name")).append(',')
                    .append(row.get("stage")).append(',')
                    .append(row.get("amountCent")).append(',')
                    .append(row.get("ownerUserId")).append('\n');
        }
        return builder.toString();
    }

    private long safeAmountCent(Opportunity opportunity) {
        return opportunity.getAmountCent() == null ? 0L : opportunity.getAmountCent().longValue();
    }

    private OpportunityMapper requireOpportunityMapper() {
        OpportunityMapper mapper = opportunityMapperProvider == null ? null : opportunityMapperProvider.getIfAvailable();
        if (mapper == null) {
            throw new IllegalStateException("商机数据源不可用");
        }
        return mapper;
    }

    private Map<String, Object> row(Object... values) {
        Map<String, Object> row = new LinkedHashMap<>();
        for (int i = 0; i < values.length; i += 2) {
            row.put(String.valueOf(values[i]), values[i + 1]);
        }
        return row;
    }
}
