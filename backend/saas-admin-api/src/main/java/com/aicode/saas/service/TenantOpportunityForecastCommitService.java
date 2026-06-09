package com.aicode.saas.service;

import com.aicode.saas.module.crm.mapper.OpportunityForecastCommitMapper;
import com.aicode.saas.module.crm.mapper.OpportunityForecastSnapshotMapper;
import com.aicode.saas.module.crm.mapper.OpportunityMapper;
import com.aicode.saas.module.crm.model.Opportunity;
import com.aicode.saas.module.crm.model.OpportunityForecastCommit;
import com.aicode.saas.module.crm.model.OpportunityForecastSnapshot;
import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import com.baomidou.mybatisplus.core.conditions.update.UpdateWrapper;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;

import java.time.LocalDate;
import java.time.YearMonth;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * 租户商机预测提交服务，负责 forecast commit 落表和提交时商机预测快照生成。
 */
@Service
public class TenantOpportunityForecastCommitService {
    private static final String DEFAULT_PIPELINE_CODE = "default";

    private final ObjectProvider<OpportunityForecastCommitMapper> commitMapperProvider;
    private final ObjectProvider<OpportunityForecastSnapshotMapper> snapshotMapperProvider;
    private final ObjectProvider<OpportunityMapper> opportunityMapperProvider;
    private final ObjectProvider<TenantSalesProcessService> salesProcessServiceProvider;
    private final ObjectProvider<CrmDataScopeResolver> dataScopeResolverProvider;

    /**
     * 注入预测提交依赖，所有写入 Mapper 均由服务层使用登录态上下文控制范围。
     */
    @Autowired
    public TenantOpportunityForecastCommitService(ObjectProvider<OpportunityForecastCommitMapper> commitMapperProvider,
                                                  ObjectProvider<OpportunityForecastSnapshotMapper> snapshotMapperProvider,
                                                  ObjectProvider<OpportunityMapper> opportunityMapperProvider,
                                                  ObjectProvider<TenantSalesProcessService> salesProcessServiceProvider,
                                                  ObjectProvider<CrmDataScopeResolver> dataScopeResolverProvider) {
        this.commitMapperProvider = commitMapperProvider;
        this.snapshotMapperProvider = snapshotMapperProvider;
        this.opportunityMapperProvider = opportunityMapperProvider;
        this.salesProcessServiceProvider = salesProcessServiceProvider;
        this.dataScopeResolverProvider = dataScopeResolverProvider;
    }

    /**
     * 提交预测承诺并生成商机快照，租户、提交人和可见范围只接受服务端参数。
     */
    public Map<String, Object> submitForecastCommit(Long tenantId, Long currentUserId, String roleCode,
                                                    Map<String, Object> body) {
        Map<String, Object> safeBody = body == null ? new LinkedHashMap<String, Object>() : body;
        String periodType = normalizePeriodType(safeBody.get("periodType"));
        String periodKey = normalizePeriodKey(periodType, safeBody.get("periodKey"));
        LocalDate[] range = periodRange(periodType, periodKey);
        String pipelineCode = normalizePipelineCode(safeBody.get("pipelineCode"));
        ForecastScope scope = resolveScope(tenantId, currentUserId, roleCode, safeBody);
        OpportunityForecastCommit previous = currentCommit(tenantId, periodType, periodKey, scope, pipelineCode);
        OpportunityForecastCommit commit = new OpportunityForecastCommit(null, tenantId, periodType, periodKey,
                range[0], range[1], scope.scopeType, scope.ownerUserId, scope.departmentId, pipelineCode,
                safeAmount(safeBody.get("commitAmountCent")), optionalAmount(safeBody.get("bestCaseAmountCent")),
                optionalAmount(safeBody.get("conservativeAmountCent")), optionalString(safeBody.get("note")),
                currentUserId, previous == null ? null : previous.getId());
        requireCommitMapper().insert(commit);
        if (previous != null) {
            markPreviousCommitRevised(tenantId, previous.getId());
        }
        SnapshotSummary summary = snapshotOpenOpportunities(tenantId, commit, scope, range);
        return row("id", commit.getId(), "periodType", periodType, "periodKey", periodKey,
                "scopeType", scope.scopeType, "ownerUserId", scope.ownerUserId,
                "departmentId", scope.departmentId, "pipelineCode", pipelineCode,
                "snapshotCount", summary.snapshotCount, "openAmountCent", summary.openAmountCent,
                "forecastAmountCent", summary.forecastAmountCent,
                "revisedFromId", commit.getRevisedFromId());
    }

    /**
     * 解析预测提交范围，普通成员收敛到本人，部门范围忽略伪造 owner，管理员可提交租户范围。
     */
    private ForecastScope resolveScope(Long tenantId, Long currentUserId, String roleCode, Map<String, Object> body) {
        CrmDataScopeResolver resolver = requireDataScopeResolver();
        String requestedScope = optionalString(body.get("scopeType"));
        Long requestedOwnerUserId = optionalLong(body.get("ownerUserId"));
        if ("tenant".equals(requestedScope) && canSubmitTenantScope(roleCode)) {
            List<Long> ownerIds = resolver.readableOwnerUserIds(tenantId, currentUserId, roleCode, null);
            return new ForecastScope("tenant", null, null, ownerIds);
        }
        if ("department".equals(requestedScope)) {
            Long requestedDepartmentId = optionalLong(body.get("departmentId"));
            List<Long> departmentIds = resolver.readableDepartmentIds(tenantId, currentUserId, roleCode,
                    requestedDepartmentId);
            if (departmentIds != null && !departmentIds.isEmpty()) {
                List<Long> ownerIds = resolver.readableOwnerUserIds(tenantId, currentUserId, roleCode, null);
                return new ForecastScope("department", null, departmentIds.get(0), ownerIds);
            }
        }
        List<Long> ownerIds = resolver.readableOwnerUserIds(tenantId, currentUserId, roleCode, requestedOwnerUserId);
        Long ownerUserId = ownerIds == null ? requestedOwnerUserId : (ownerIds.isEmpty() ? null : ownerIds.get(0));
        if (ownerIds != null && ownerIds.isEmpty()) {
            ownerIds = new ArrayList<>();
        }
        return new ForecastScope("owner", ownerUserId == null ? currentUserId : ownerUserId, null,
                ownerIds == null ? singleton(ownerUserId == null ? currentUserId : ownerUserId) : ownerIds);
    }

    /**
     * 查询同范围当前提交，重复提交时用于建立修正链路。
     */
    private OpportunityForecastCommit currentCommit(Long tenantId, String periodType, String periodKey,
                                                    ForecastScope scope, String pipelineCode) {
        QueryWrapper<OpportunityForecastCommit> query = new QueryWrapper<OpportunityForecastCommit>()
                .eq("tenant_id", tenantId)
                .eq("period_type", periodType)
                .eq("period_key", periodKey)
                .eq("scope_type", scope.scopeType)
                .eq(scope.ownerUserId != null, "owner_user_id", scope.ownerUserId)
                .isNull(scope.ownerUserId == null, "owner_user_id")
                .eq(scope.departmentId != null, "department_id", scope.departmentId)
                .isNull(scope.departmentId == null, "department_id")
                .eq("pipeline_code", pipelineCode)
                .eq("revision_status", "current")
                .orderByDesc("submitted_at")
                .last("LIMIT 1");
        return requireCommitMapper().selectOne(query);
    }

    /**
     * 将上一版提交标记为已修正，避免同一范围同时存在多个 current 口径。
     */
    private void markPreviousCommitRevised(Long tenantId, Long previousCommitId) {
        if (previousCommitId == null) {
            return;
        }
        OpportunityForecastCommit update = new OpportunityForecastCommit();
        update.markRevised();
        requireCommitMapper().update(update, new UpdateWrapper<OpportunityForecastCommit>()
                .eq("tenant_id", tenantId)
                .eq("id", previousCommitId));
    }

    /**
     * 读取当前范围内开放商机并逐条固化阶段、金额、赢率和预测金额快照。
     */
    private SnapshotSummary snapshotOpenOpportunities(Long tenantId, OpportunityForecastCommit commit,
                                                      ForecastScope scope, LocalDate[] range) {
        List<Opportunity> opportunities = requireOpportunityMapper().selectList(new QueryWrapper<Opportunity>()
                .eq("tenant_id", tenantId));
        int snapshotCount = 0;
        long openAmountCent = 0L;
        long forecastAmountCent = 0L;
        for (Opportunity opportunity : opportunities == null ? new ArrayList<Opportunity>() : opportunities) {
            if (!matchesSnapshotScope(opportunity, tenantId, commit, scope, range)) {
                continue;
            }
            long amount = opportunity.getAmountCent() == null ? 0L : opportunity.getAmountCent().longValue();
            int probability = stageProbability(tenantId, opportunity.getPipelineCode(), opportunity.getStage());
            long forecast = amount * probability / 100;
            requireSnapshotMapper().insert(new OpportunityForecastSnapshot(null, tenantId, commit.getId(),
                    commit.getPeriodType(), commit.getPeriodKey(), commit.getScopeType(), opportunity.getOwnerUserId(),
                    commit.getDepartmentId(), commit.getPipelineCode(), opportunity.getId(), opportunity.getStage(),
                    opportunity.getStatus(), amount, probability, forecast, opportunity.getExpectedCloseDate()));
            snapshotCount++;
            openAmountCent += amount;
            forecastAmountCent += forecast;
        }
        return new SnapshotSummary(snapshotCount, openAmountCent, forecastAmountCent);
    }

    /**
     * 判断商机是否应进入当前预测快照，租户、状态、周期、管道和负责人范围均需命中。
     */
    private boolean matchesSnapshotScope(Opportunity opportunity, Long tenantId, OpportunityForecastCommit commit,
                                         ForecastScope scope, LocalDate[] range) {
        if (opportunity == null || !tenantId.equals(opportunity.getTenantId())) {
            return false;
        }
        if (!"open".equals(opportunity.getStatus()) || !inRange(opportunity.getExpectedCloseDate(), range)) {
            return false;
        }
        if (!commit.getPipelineCode().equals(opportunity.getPipelineCode())) {
            return false;
        }
        return scope.ownerUserIds == null || scope.ownerUserIds.contains(opportunity.getOwnerUserId());
    }

    /**
     * 按销售流程配置读取阶段赢率，配置服务缺失时使用内置默认阶段权重兜底。
     */
    @SuppressWarnings("unchecked")
    private int stageProbability(Long tenantId, String pipelineCode, String stageCode) {
        TenantSalesProcessService service = salesProcessServiceProvider == null
                ? null : salesProcessServiceProvider.getIfAvailable();
        if (service == null) {
            Integer probability = defaultStageWeights().get(stageCode);
            return probability == null ? 0 : probability;
        }
        Object stages = service.tenantSalesProcess(tenantId).get("stages");
        if (stages instanceof List) {
            for (Map<String, Object> stage : (List<Map<String, Object>>) stages) {
                if (stageCode != null && stageCode.equals(String.valueOf(stage.get("stageCode")))) {
                    return boundedInt(stage.get("winProbability"), 0, 100);
                }
            }
        }
        return 0;
    }

    /**
     * 规范化预测周期类型，只允许报表已有的月、季、年粒度。
     */
    private String normalizePeriodType(Object value) {
        String periodType = optionalString(value);
        if (periodType == null) {
            return "month";
        }
        if (Arrays.asList("month", "quarter", "year").contains(periodType)) {
            return periodType;
        }
        throw new IllegalArgumentException("预测周期类型只能是 month、quarter 或 year");
    }

    /**
     * 校验并返回预测周期键，防止任意字符串污染后续查询和唯一口径。
     */
    private String normalizePeriodKey(String periodType, Object value) {
        String periodKey = optionalString(value);
        if (periodKey == null) {
            throw new IllegalArgumentException("预测周期不能为空");
        }
        if ("month".equals(periodType) && periodKey.matches("\\d{4}-(0[1-9]|1[0-2])")) {
            return periodKey;
        }
        if ("quarter".equals(periodType) && periodKey.matches("\\d{4}-Q[1-4]")) {
            return periodKey;
        }
        if ("year".equals(periodType) && periodKey.matches("\\d{4}")) {
            return periodKey;
        }
        throw new IllegalArgumentException("预测周期格式不正确");
    }

    /**
     * 根据周期键推导预测日期区间，快照只纳入预计成交日期落在该区间内的开放商机。
     */
    private LocalDate[] periodRange(String periodType, String periodKey) {
        if ("month".equals(periodType)) {
            YearMonth month = YearMonth.parse(periodKey);
            return new LocalDate[] {month.atDay(1), month.atEndOfMonth()};
        }
        if ("quarter".equals(periodType)) {
            int year = Integer.parseInt(periodKey.substring(0, 4));
            int quarter = Integer.parseInt(periodKey.substring(6, 7));
            LocalDate start = LocalDate.of(year, (quarter - 1) * 3 + 1, 1);
            return new LocalDate[] {start, start.plusMonths(3).minusDays(1)};
        }
        LocalDate start = LocalDate.of(Integer.parseInt(periodKey), 1, 1);
        return new LocalDate[] {start, start.plusYears(1).minusDays(1)};
    }

    /**
     * 规范化管道编码，空值回落默认管道且不接受前端提交多管道扩大查询范围。
     */
    private String normalizePipelineCode(Object value) {
        TenantSalesProcessService service = salesProcessServiceProvider == null
                ? null : salesProcessServiceProvider.getIfAvailable();
        if (service != null) {
            return service.normalizePipelineCode(value);
        }
        String pipelineCode = optionalString(value);
        return pipelineCode == null ? DEFAULT_PIPELINE_CODE : pipelineCode;
    }

    /**
     * 判断当前角色是否可提交全租户预测范围，非管理员即使伪造 tenant 范围也会降级。
     */
    private boolean canSubmitTenantScope(String roleCode) {
        return roleCode == null || "owner".equals(roleCode) || "admin".equals(roleCode)
                || "tenant_admin".equals(roleCode);
    }

    /**
     * 判断日期是否落入闭区间，空预计成交日期不能进入预测提交快照。
     */
    private boolean inRange(LocalDate value, LocalDate[] range) {
        return value != null && !value.isBefore(range[0]) && !value.isAfter(range[1]);
    }

    /**
     * 读取必填金额字段，负数统一拒绝以避免提交承诺出现反向金额。
     */
    private Long safeAmount(Object value) {
        Long amount = optionalAmount(value);
        if (amount == null) {
            return 0L;
        }
        if (amount < 0) {
            throw new IllegalArgumentException("预测金额不能为负数");
        }
        return amount;
    }

    /**
     * 解析可选金额字段，空值由提交模型兜底为 0。
     */
    private Long optionalAmount(Object value) {
        if (value == null || String.valueOf(value).trim().isEmpty()) {
            return null;
        }
        return Long.parseLong(String.valueOf(value));
    }

    /**
     * 解析可选长整型参数，前端伪造字段只作为请求意图，最终仍由数据范围服务收敛。
     */
    private Long optionalLong(Object value) {
        if (value == null || String.valueOf(value).trim().isEmpty()) {
            return null;
        }
        return Long.parseLong(String.valueOf(value));
    }

    /**
     * 解析可选字符串并裁剪空白，避免空字符串落入结构化字段。
     */
    private String optionalString(Object value) {
        if (value == null) {
            return null;
        }
        String text = String.valueOf(value).trim();
        return text.isEmpty() ? null : text;
    }

    /**
     * 将对象转为指定范围内整数，用于限制阶段赢率只能在 0 到 100 之间。
     */
    private int boundedInt(Object value, int min, int max) {
        int parsed = value == null ? 0 : Integer.parseInt(String.valueOf(value));
        return Math.max(min, Math.min(max, parsed));
    }

    /**
     * 构造单负责人范围，空负责人返回空集合表示不能读取任何负责人商机。
     */
    private List<Long> singleton(Long value) {
        List<Long> values = new ArrayList<>();
        if (value != null) {
            values.add(value);
        }
        return values;
    }

    /**
     * 返回未配置销售流程时的默认阶段赢率，兼容旧租户已有商机预测口径。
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

    /**
     * 获取预测提交 Mapper，缺失时明确抛出配置错误避免静默丢失提交。
     */
    private OpportunityForecastCommitMapper requireCommitMapper() {
        OpportunityForecastCommitMapper mapper = commitMapperProvider == null ? null : commitMapperProvider.getIfAvailable();
        if (mapper == null) {
            throw new IllegalStateException("预测提交数据源不可用");
        }
        return mapper;
    }

    /**
     * 获取预测快照 Mapper，缺失时明确抛出配置错误避免提交缺少明细快照。
     */
    private OpportunityForecastSnapshotMapper requireSnapshotMapper() {
        OpportunityForecastSnapshotMapper mapper = snapshotMapperProvider == null ? null : snapshotMapperProvider.getIfAvailable();
        if (mapper == null) {
            throw new IllegalStateException("预测快照数据源不可用");
        }
        return mapper;
    }

    /**
     * 获取商机 Mapper，快照必须来自当前租户真实商机表而非前端提交明细。
     */
    private OpportunityMapper requireOpportunityMapper() {
        OpportunityMapper mapper = opportunityMapperProvider == null ? null : opportunityMapperProvider.getIfAvailable();
        if (mapper == null) {
            throw new IllegalStateException("商机数据源不可用");
        }
        return mapper;
    }

    /**
     * 获取数据范围解析器，缺失时不能提交预测，避免负责人范围被意外扩大。
     */
    private CrmDataScopeResolver requireDataScopeResolver() {
        CrmDataScopeResolver resolver = dataScopeResolverProvider == null ? null : dataScopeResolverProvider.getIfAvailable();
        if (resolver == null) {
            throw new IllegalStateException("数据范围服务不可用");
        }
        return resolver;
    }

    /**
     * 构造轻量返回行，便于后续接口直接复用服务结果。
     */
    private Map<String, Object> row(Object... values) {
        Map<String, Object> data = new LinkedHashMap<>();
        for (int i = 0; i < values.length; i += 2) {
            data.put(String.valueOf(values[i]), values[i + 1]);
        }
        return data;
    }

    /**
     * 预测提交范围值对象，封装写入范围和快照筛选负责人集合。
     */
    private static class ForecastScope {
        private final String scopeType;
        private final Long ownerUserId;
        private final Long departmentId;
        private final List<Long> ownerUserIds;

        /**
         * 创建预测范围快照，ownerUserIds 为 null 表示管理员全租户范围。
         */
        private ForecastScope(String scopeType, Long ownerUserId, Long departmentId, List<Long> ownerUserIds) {
            this.scopeType = scopeType;
            this.ownerUserId = ownerUserId;
            this.departmentId = departmentId;
            this.ownerUserIds = ownerUserIds;
        }
    }

    /**
     * 快照汇总值对象，记录本次提交固化的商机数量和金额口径。
     */
    private static class SnapshotSummary {
        private final int snapshotCount;
        private final long openAmountCent;
        private final long forecastAmountCent;

        /**
         * 创建快照汇总，用于服务返回和后续接口展示。
         */
        private SnapshotSummary(int snapshotCount, long openAmountCent, long forecastAmountCent) {
            this.snapshotCount = snapshotCount;
            this.openAmountCent = openAmountCent;
            this.forecastAmountCent = forecastAmountCent;
        }
    }
}
