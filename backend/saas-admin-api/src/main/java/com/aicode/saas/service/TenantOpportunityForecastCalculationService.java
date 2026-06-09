package com.aicode.saas.service;

import com.aicode.saas.module.crm.model.Opportunity;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * 商机预测统一计算服务，集中输出开放金额、阶段赢率、预测金额和周期归属。
 */
@Service
public class TenantOpportunityForecastCalculationService {
    private static final String DEFAULT_PIPELINE_CODE = "default";

    private final ObjectProvider<TenantSalesProcessService> salesProcessServiceProvider;

    /**
     * 注入销售流程配置服务，阶段赢率必须从服务端配置读取，缺失时使用兼容默认口径。
     */
    @Autowired
    public TenantOpportunityForecastCalculationService(ObjectProvider<TenantSalesProcessService> salesProcessServiceProvider) {
        this.salesProcessServiceProvider = salesProcessServiceProvider;
    }

    /**
     * 批量计算商机预测摘要，先加载一次阶段赢率，避免同一页面内重复查询销售流程配置。
     */
    public List<OpportunityForecastSummary> summarizeOpportunities(Long tenantId, List<Opportunity> opportunities,
                                                                   List<Long> ownerUserIds,
                                                                   LocalDate periodStartInclusive,
                                                                   LocalDate periodEndInclusive) {
        Map<String, Integer> probabilities = stageProbabilities(tenantId);
        List<OpportunityForecastSummary> summaries = new ArrayList<>();
        for (Opportunity opportunity : opportunities == null ? new ArrayList<Opportunity>() : opportunities) {
            summaries.add(summarizeOpportunity(tenantId, opportunity, ownerUserIds,
                    periodStartInclusive, periodEndInclusive, probabilities));
        }
        return summaries;
    }

    /**
     * 计算单个商机预测摘要，适合测试或少量明细场景直接复用统一口径。
     */
    public OpportunityForecastSummary summarizeOpportunity(Long tenantId, Opportunity opportunity,
                                                           List<Long> ownerUserIds,
                                                           LocalDate periodStartInclusive,
                                                           LocalDate periodEndInclusive) {
        return summarizeOpportunity(tenantId, opportunity, ownerUserIds, periodStartInclusive, periodEndInclusive,
                stageProbabilities(tenantId));
    }

    /**
     * 按销售阶段赢率直接计算预测金额，旧服务迁移时可先复用该轻量入口。
     */
    public long forecastAmountCent(Long tenantId, String pipelineCode, String stageCode, long amountCent) {
        return amountCent * winProbability(tenantId, pipelineCode, stageCode) / 100;
    }

    /**
     * 返回指定阶段赢率，前端传入的历史预测字段不参与服务端预测口径。
     */
    public int winProbability(Long tenantId, String pipelineCode, String stageCode) {
        return stageProbability(stageProbabilities(tenantId), normalizePipelineCode(pipelineCode), stageCode);
    }

    /**
     * 在已缓存阶段赢率的基础上计算单条商机摘要，保证批量聚合和单条明细使用同一判断。
     */
    private OpportunityForecastSummary summarizeOpportunity(Long tenantId, Opportunity opportunity,
                                                            List<Long> ownerUserIds,
                                                            LocalDate periodStartInclusive,
                                                            LocalDate periodEndInclusive,
                                                            Map<String, Integer> probabilities) {
        if (!isVisibleOpportunity(tenantId, opportunity, ownerUserIds) || !"open".equals(opportunity.getStatus())) {
            return OpportunityForecastSummary.empty(opportunity, isVisibleOpportunity(tenantId, opportunity, ownerUserIds));
        }
        long amountCent = safeAmountCent(opportunity);
        String pipelineCode = normalizePipelineCode(opportunity.getPipelineCode());
        int probability = stageProbability(probabilities, pipelineCode, opportunity.getStage());
        long forecastAmountCent = amountCent * probability / 100;
        LocalDate expectedCloseDate = opportunity.getExpectedCloseDate();
        return new OpportunityForecastSummary(true, true,
                isInPeriod(expectedCloseDate, periodStartInclusive, periodEndInclusive),
                expectedCloseDate != null && expectedCloseDate.isBefore(LocalDate.now()),
                opportunity.getOwnerUserId(), pipelineCode, opportunity.getStage(), expectedCloseDate,
                amountCent, amountCent, probability, forecastAmountCent);
    }

    /**
     * 读取销售流程中的阶段赢率，多管道优先匹配管道内阶段，再回落默认管道和兼容默认阶段。
     */
    @SuppressWarnings("unchecked")
    private Map<String, Integer> stageProbabilities(Long tenantId) {
        Map<String, Integer> probabilities = defaultStageWeights();
        TenantSalesProcessService service = salesProcessServiceProvider == null
                ? null : salesProcessServiceProvider.getIfAvailable();
        if (service == null) {
            return probabilities;
        }
        Map<String, Object> process = service.tenantSalesProcess(tenantId);
        Object pipelines = process.get("pipelines");
        if (pipelines instanceof List) {
            for (Object item : (List<?>) pipelines) {
                if (!(item instanceof Map)) {
                    continue;
                }
                Map<String, Object> pipeline = (Map<String, Object>) item;
                String pipelineCode = normalizePipelineCode(pipeline.get("pipelineCode"));
                appendStageProbabilities(probabilities, pipelineCode, pipeline.get("stages"));
            }
        }
        appendStageProbabilities(probabilities, DEFAULT_PIPELINE_CODE, process.get("stages"));
        return probabilities;
    }

    /**
     * 将阶段行追加到赢率索引，空阶段编码会被忽略，赢率限定在 0 到 100。
     */
    @SuppressWarnings("unchecked")
    private void appendStageProbabilities(Map<String, Integer> probabilities, String pipelineCode, Object stages) {
        if (!(stages instanceof List)) {
            return;
        }
        for (Object item : (List<?>) stages) {
            if (!(item instanceof Map)) {
                continue;
            }
            Map<String, Object> stage = (Map<String, Object>) item;
            String stageCode = optionalString(stage.get("stageCode"));
            if (stageCode == null) {
                continue;
            }
            probabilities.put(stageKey(pipelineCode, stageCode), boundedInt(stage.get("winProbability"), 0, 100));
        }
    }

    /**
     * 解析阶段赢率，先匹配指定管道，再匹配默认管道，最后未知阶段按 0 处理。
     */
    private int stageProbability(Map<String, Integer> probabilities, String pipelineCode, String stageCode) {
        if (stageCode == null) {
            return 0;
        }
        Integer exact = probabilities.get(stageKey(pipelineCode, stageCode));
        if (exact != null) {
            return exact;
        }
        Integer fallback = probabilities.get(stageKey(DEFAULT_PIPELINE_CODE, stageCode));
        return fallback == null ? 0 : fallback;
    }

    /**
     * 判断商机是否属于当前租户和当前可见负责人范围，ownerUserIds 为 null 表示全租户可见。
     */
    private boolean isVisibleOpportunity(Long tenantId, Opportunity opportunity, List<Long> ownerUserIds) {
        if (opportunity == null || !tenantId.equals(opportunity.getTenantId())) {
            return false;
        }
        return ownerUserIds == null || ownerUserIds.contains(opportunity.getOwnerUserId());
    }

    /**
     * 判断预计成交日是否落入周期，未传周期时开放商机默认属于当前统计口径。
     */
    private boolean isInPeriod(LocalDate expectedCloseDate, LocalDate periodStartInclusive,
                               LocalDate periodEndInclusive) {
        if (periodStartInclusive == null || periodEndInclusive == null) {
            return true;
        }
        return expectedCloseDate != null
                && !expectedCloseDate.isBefore(periodStartInclusive)
                && !expectedCloseDate.isAfter(periodEndInclusive);
    }

    /**
     * 构造阶段赢率索引键，管道为空时统一回落默认管道。
     */
    private String stageKey(String pipelineCode, String stageCode) {
        return normalizePipelineCode(pipelineCode) + ":" + stageCode;
    }

    /**
     * 规范化管道编码，旧商机空管道统一使用默认销售管道。
     */
    private String normalizePipelineCode(Object value) {
        String pipelineCode = optionalString(value);
        return pipelineCode == null ? DEFAULT_PIPELINE_CODE : pipelineCode;
    }

    /**
     * 读取金额字段，历史空值按 0 处理，避免聚合时出现空指针。
     */
    private long safeAmountCent(Opportunity opportunity) {
        return opportunity.getAmountCent() == null ? 0L : opportunity.getAmountCent().longValue();
    }

    /**
     * 解析可选字符串，空白字符串不进入阶段或管道口径。
     */
    private String optionalString(Object value) {
        if (value == null || String.valueOf(value).trim().isEmpty()) {
            return null;
        }
        return String.valueOf(value).trim();
    }

    /**
     * 将赢率限制在百分比范围内，防止异常配置扩大预测金额。
     */
    private int boundedInt(Object value, int min, int max) {
        int parsed = value == null ? 0 : Integer.parseInt(String.valueOf(value));
        return Math.max(min, Math.min(max, parsed));
    }

    /**
     * 返回旧工作台兼容默认赢率，只有销售流程服务不可用时才使用。
     */
    private Map<String, Integer> defaultStageWeights() {
        Map<String, Integer> weights = new LinkedHashMap<>();
        for (String stage : Arrays.asList("qualified", "proposal", "negotiation", "won", "lost")) {
            weights.put(stageKey(DEFAULT_PIPELINE_CODE, stage), 0);
        }
        weights.put(stageKey(DEFAULT_PIPELINE_CODE, "qualified"), 30);
        weights.put(stageKey(DEFAULT_PIPELINE_CODE, "proposal"), 55);
        weights.put(stageKey(DEFAULT_PIPELINE_CODE, "negotiation"), 75);
        weights.put(stageKey(DEFAULT_PIPELINE_CODE, "won"), 100);
        weights.put(stageKey(DEFAULT_PIPELINE_CODE, "lost"), 0);
        return weights;
    }

    /**
     * 商机预测摘要值对象，供收入预测、工作台、报表和 forecast commit 快照统一读取。
     */
    public static class OpportunityForecastSummary {
        private final boolean visible;
        private final boolean open;
        private final boolean inPeriod;
        private final boolean overdue;
        private final Long ownerUserId;
        private final String pipelineCode;
        private final String stage;
        private final LocalDate expectedCloseDate;
        private final long amountCent;
        private final long openAmountCent;
        private final int winProbability;
        private final long forecastAmountCent;

        /**
         * 创建商机预测摘要，金额和赢率均为服务端可信计算结果。
         */
        private OpportunityForecastSummary(boolean visible, boolean open, boolean inPeriod, boolean overdue,
                                           Long ownerUserId, String pipelineCode, String stage,
                                           LocalDate expectedCloseDate, long amountCent, long openAmountCent,
                                           int winProbability, long forecastAmountCent) {
            this.visible = visible;
            this.open = open;
            this.inPeriod = inPeriod;
            this.overdue = overdue;
            this.ownerUserId = ownerUserId;
            this.pipelineCode = pipelineCode;
            this.stage = stage;
            this.expectedCloseDate = expectedCloseDate;
            this.amountCent = amountCent;
            this.openAmountCent = openAmountCent;
            this.winProbability = winProbability;
            this.forecastAmountCent = forecastAmountCent;
        }

        /**
         * 创建不可计入预测的空摘要，保留可见标记便于调用方区分越权和非开放商机。
         */
        private static OpportunityForecastSummary empty(Opportunity opportunity, boolean visible) {
            return new OpportunityForecastSummary(visible, false, false, false,
                    opportunity == null ? null : opportunity.getOwnerUserId(),
                    opportunity == null ? DEFAULT_PIPELINE_CODE : opportunity.getPipelineCode(),
                    opportunity == null ? null : opportunity.getStage(),
                    opportunity == null ? null : opportunity.getExpectedCloseDate(),
                    0L, 0L, 0, 0L);
        }

        /**
         * 返回商机是否处于当前用户可见范围内。
         */
        public boolean isVisible() { return visible; }

        /**
         * 返回商机是否为开放状态，只有开放商机会进入预测金额。
         */
        public boolean isOpen() { return open; }

        /**
         * 返回预计成交日期是否落入调用方指定周期。
         */
        public boolean isInPeriod() { return inPeriod; }

        /**
         * 返回预计成交日期是否早于当天，用于风险和逾期口径。
         */
        public boolean isOverdue() { return overdue; }

        /**
         * 返回商机负责人编号，便于调用方按成员继续聚合。
         */
        public Long getOwnerUserId() { return ownerUserId; }

        /**
         * 返回商机所属销售管道编码。
         */
        public String getPipelineCode() { return pipelineCode; }

        /**
         * 返回商机当前阶段编码。
         */
        public String getStage() { return stage; }

        /**
         * 返回商机预计成交日期。
         */
        public LocalDate getExpectedCloseDate() { return expectedCloseDate; }

        /**
         * 返回商机原始金额，非开放或不可见商机返回 0。
         */
        public long getAmountCent() { return amountCent; }

        /**
         * 返回开放商机金额，供开放金额聚合复用。
         */
        public long getOpenAmountCent() { return openAmountCent; }

        /**
         * 返回服务端阶段赢率百分比。
         */
        public int getWinProbability() { return winProbability; }

        /**
         * 返回按阶段赢率计算后的预测金额。
         */
        public long getForecastAmountCent() { return forecastAmountCent; }
    }
}
