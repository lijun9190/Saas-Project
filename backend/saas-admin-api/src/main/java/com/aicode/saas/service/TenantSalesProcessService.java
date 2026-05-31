package com.aicode.saas.service;

import com.aicode.saas.module.audit.mapper.AuditLogMapper;
import com.aicode.saas.module.audit.model.AuditLog;
import com.aicode.saas.module.crm.mapper.LossReasonMapper;
import com.aicode.saas.module.crm.mapper.SalesPipelineMapper;
import com.aicode.saas.module.crm.mapper.SalesStageMapper;
import com.aicode.saas.module.crm.model.LossReason;
import com.aicode.saas.module.crm.model.SalesPipeline;
import com.aicode.saas.module.crm.model.SalesStage;
import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * 租户销售流程配置服务，负责销售管道、阶段和输单原因的租户级读取与保存。
 */
@Service
public class TenantSalesProcessService {
    private static final String DEFAULT_PIPELINE_CODE = "default";
    private static final int DEFAULT_STAY_LIMIT_DAYS = 14;

    private final ObjectProvider<SalesPipelineMapper> pipelineMapperProvider;
    private final ObjectProvider<SalesStageMapper> stageMapperProvider;
    private final ObjectProvider<LossReasonMapper> lossReasonMapperProvider;
    private final ObjectProvider<AuditLogMapper> auditLogMapperProvider;

    /**
     * 注入销售流程配置依赖，Mapper 缺失时读取路径会回退到内置默认流程。
     */
    @Autowired
    public TenantSalesProcessService(ObjectProvider<SalesPipelineMapper> pipelineMapperProvider,
                                     ObjectProvider<SalesStageMapper> stageMapperProvider,
                                     ObjectProvider<LossReasonMapper> lossReasonMapperProvider,
                                     ObjectProvider<AuditLogMapper> auditLogMapperProvider) {
        this.pipelineMapperProvider = pipelineMapperProvider;
        this.stageMapperProvider = stageMapperProvider;
        this.lossReasonMapperProvider = lossReasonMapperProvider;
        this.auditLogMapperProvider = auditLogMapperProvider;
    }

    /**
     * 查询当前租户销售流程配置，未配置时返回默认管道和标准五阶段。
     */
    public Map<String, Object> tenantSalesProcess(Long tenantId) {
        List<Map<String, Object>> pipelines = pipelineRows(tenantId);
        List<SalesStage> stages = tenantStages(tenantId, DEFAULT_PIPELINE_CODE);
        List<LossReason> lossReasons = tenantLossReasons(tenantId);
        Map<String, Object> data = row(
                "defaultPipelineCode", DEFAULT_PIPELINE_CODE,
                "pipelineName", pipelineName(tenantId),
                "pipelines", pipelines,
                "stages", stageRows(stages),
                "lossReasons", lossReasonRows(lossReasons)
        );
        return data;
    }

    /**
     * 保存当前租户销售流程，采用租户内重建方式保证排序、停用和删除语义清晰。
     */
    public Map<String, Object> saveTenantSalesProcess(Long tenantId, Long actorUserId, Map<String, Object> body) {
        SalesPipelineMapper pipelineMapper = requirePipelineMapper();
        SalesStageMapper stageMapper = requireStageMapper();
        LossReasonMapper lossReasonMapper = requireLossReasonMapper();
        List<Map<String, Object>> pipelineBodies = pipelineBodies(body);
        List<Map<String, Object>> lossReasonBodies = optionalList(body.get("lossReasons"));

        stageMapper.delete(new QueryWrapper<SalesStage>().eq("tenant_id", tenantId));
        lossReasonMapper.delete(tenantLossReasonQuery(tenantId));
        pipelineMapper.delete(tenantPipelineQuery(tenantId));
        for (Map<String, Object> pipelineBody : pipelineBodies) {
            String pipelineCode = normalizePipelineCode(pipelineBody.get("pipelineCode"));
            String pipelineName = requiredString(pipelineBody.get("pipelineName"), "销售管道名称不能为空");
            pipelineMapper.insert(new SalesPipeline(null, tenantId, pipelineCode, pipelineName, "active"));
            List<Map<String, Object>> stageBodies = requiredList(pipelineBody.get("stages"), "销售阶段不能为空");
            for (Map<String, Object> stageBody : stageBodies) {
                stageMapper.insert(new SalesStage(null, tenantId, pipelineCode,
                        requiredString(stageBody.get("stageCode"), "阶段编码不能为空"),
                        requiredString(stageBody.get("stageName"), "阶段名称不能为空"),
                        normalizeStageType(stageBody.get("stageType")),
                        boundedInt(stageBody.get("winProbability"), 0, 100, "阶段赢率必须在 0 到 100 之间"),
                        boundedInt(stageBody.get("stayLimitDays"), 0, 365, "建议停留天数必须在 0 到 365 之间", DEFAULT_STAY_LIMIT_DAYS),
                        requiredFieldsText(stageBody.get("requiredFields")),
                        optionalInt(stageBody.get("sortOrder"), 0),
                        "active"));
            }
        }
        for (Map<String, Object> reasonBody : lossReasonBodies) {
            lossReasonMapper.insert(new LossReason(null, tenantId,
                    requiredString(reasonBody.get("reasonCode"), "输单原因编码不能为空"),
                    requiredString(reasonBody.get("reasonName"), "输单原因名称不能为空"),
                    optionalInt(reasonBody.get("sortOrder"), 0),
                    "active"));
        }
        writeTenantAuditLog(tenantId, actorUserId, "sales_process.updated", "更新销售流程配置");
        return tenantSalesProcess(tenantId);
    }

    /**
     * 返回默认管道编码，商机未显式选择管道时统一落入默认销售流程。
     */
    public String defaultPipelineCode() {
        return DEFAULT_PIPELINE_CODE;
    }

    /**
     * 规范化销售管道编码，空值回落到默认管道，避免旧前端和旧数据写入空管道。
     */
    public String normalizePipelineCode(Object value) {
        String pipelineCode = optionalString(value);
        return pipelineCode == null ? DEFAULT_PIPELINE_CODE : pipelineCode;
    }

    /**
     * 校验并返回当前租户指定销售阶段定义，阶段不存在或停用时抛出业务异常。
     */
    public SalesStageDefinition normalizeStage(Long tenantId, String pipelineCode, Object value) {
        String stageCode = optionalString(value);
        if (stageCode == null) {
            stageCode = defaultStageCode(tenantId, pipelineCode);
        }
        SalesStageDefinition definition = stageDefinition(tenantId, pipelineCode, stageCode);
        if (definition == null) {
            throw new IllegalArgumentException("商机阶段不属于当前销售流程");
        }
        return definition;
    }

    /**
     * 查询当前租户指定阶段定义，未配置销售流程时从默认阶段中查找。
     */
    public SalesStageDefinition stageDefinition(Long tenantId, String pipelineCode, String stageCode) {
        String effectivePipelineCode = normalizePipelineCode(pipelineCode);
        for (SalesStage stage : tenantStages(tenantId, effectivePipelineCode)) {
            if (stageCode.equals(stage.getStageCode()) && "active".equals(stage.getStatus())) {
                return new SalesStageDefinition(stage.getStageCode(), stage.getStageName(), stage.getStageType(),
                        requiredFieldsList(stage.getRequiredFields()));
            }
        }
        return null;
    }

    /**
     * 返回指定管道的默认阶段，租户配置存在时取排序第一阶段，旧默认管道保持 qualified 兼容。
     */
    public String defaultStageCode(Long tenantId, String pipelineCode) {
        String effectivePipelineCode = normalizePipelineCode(pipelineCode);
        List<SalesStage> stages = tenantStages(tenantId, effectivePipelineCode);
        if (!stages.isEmpty()) {
            return stages.get(0).getStageCode();
        }
        return "qualified";
    }

    /**
     * 根据阶段编码返回展示名称，未知阶段保留旧口径返回“未知阶段”。
     */
    public String stageName(Long tenantId, String pipelineCode, String stageCode) {
        SalesStageDefinition definition = stageDefinition(tenantId, pipelineCode, stageCode);
        return definition == null ? "未知阶段" : definition.getStageName();
    }

    /**
     * 返回阶段建议停留天数，阶段未配置时按 0 处理表示不参与超期判断。
     */
    public int stageStayLimitDays(Long tenantId, String pipelineCode, String stageCode) {
        String effectivePipelineCode = normalizePipelineCode(pipelineCode);
        for (SalesStage stage : tenantStages(tenantId, effectivePipelineCode)) {
            if (stageCode != null && stageCode.equals(stage.getStageCode()) && "active".equals(stage.getStatus())) {
                return stage.getStayLimitDays() == null ? 0 : stage.getStayLimitDays();
            }
        }
        return 0;
    }

    /**
     * 按服务端阶段赢率计算预测金额，报表和工作台共用该口径防止前端伪造预测值。
     */
    public long forecastAmountCent(Long tenantId, String pipelineCode, String stageCode, long amountCent) {
        String effectivePipelineCode = normalizePipelineCode(pipelineCode);
        for (SalesStage stage : tenantStages(tenantId, effectivePipelineCode)) {
            if (stageCode != null && stageCode.equals(stage.getStageCode()) && "active".equals(stage.getStatus())) {
                int probability = stage.getWinProbability() == null ? 0 : stage.getWinProbability();
                return amountCent * probability / 100;
            }
        }
        return 0L;
    }

    /**
     * 根据阶段定义推导商机状态，只有赢单和输单阶段会关闭商机。
     */
    public String stageStatus(SalesStageDefinition definition) {
        if (definition == null) {
            return "open";
        }
        if ("won".equals(definition.getStageType())) {
            return "won";
        }
        if ("lost".equals(definition.getStageType())) {
            return "lost";
        }
        return "open";
    }

    /**
     * 读取租户阶段列表，租户尚未配置时返回内置默认五阶段。
     */
    private List<SalesStage> tenantStages(Long tenantId, String pipelineCode) {
        SalesStageMapper stageMapper = stageMapperProvider.getIfAvailable();
        if (stageMapper == null) {
            return DEFAULT_PIPELINE_CODE.equals(pipelineCode) ? defaultStages(tenantId, pipelineCode) : new ArrayList<>();
        }
        List<SalesStage> stages = stageMapper.selectList(tenantStageQuery(tenantId, pipelineCode)
                .eq("status", "active")
                .orderByAsc("sort_order"));
        if (stages == null || stages.isEmpty()) {
            return DEFAULT_PIPELINE_CODE.equals(pipelineCode) ? defaultStages(tenantId, pipelineCode) : new ArrayList<>();
        }
        stages.sort(Comparator.comparing(stage -> stage.getSortOrder() == null ? 0 : stage.getSortOrder()));
        return stages;
    }

    /**
     * 读取租户销售管道列表，未配置时返回默认管道，保证旧租户可以直接进入商机流程。
     */
    private List<SalesPipeline> tenantPipelines(Long tenantId) {
        SalesPipelineMapper pipelineMapper = pipelineMapperProvider.getIfAvailable();
        if (pipelineMapper == null) {
            return defaultPipelines(tenantId);
        }
        List<SalesPipeline> pipelines = pipelineMapper.selectList(tenantPipelineQuery(tenantId)
                .eq("status", "active")
                .orderByAsc("id"));
        if (pipelines == null || pipelines.isEmpty()) {
            return defaultPipelines(tenantId);
        }
        return pipelines;
    }

    /**
     * 读取租户输单原因列表，未配置时返回空列表，保持输单原因可选。
     */
    private List<LossReason> tenantLossReasons(Long tenantId) {
        LossReasonMapper lossReasonMapper = lossReasonMapperProvider.getIfAvailable();
        if (lossReasonMapper == null) {
            return new ArrayList<>();
        }
        List<LossReason> reasons = lossReasonMapper.selectList(tenantLossReasonQuery(tenantId)
                .eq("status", "active")
                .orderByAsc("sort_order"));
        if (reasons == null) {
            return new ArrayList<>();
        }
        reasons.sort(Comparator.comparing(reason -> reason.getSortOrder() == null ? 0 : reason.getSortOrder()));
        return reasons;
    }

    /**
     * 读取管道名称，未配置时返回默认销售流程名称。
     */
    private String pipelineName(Long tenantId) {
        SalesPipelineMapper pipelineMapper = pipelineMapperProvider.getIfAvailable();
        if (pipelineMapper == null) {
            return "默认销售流程";
        }
        SalesPipeline pipeline = pipelineMapper.selectOne(tenantPipelineQuery(tenantId)
                .eq("pipeline_code", DEFAULT_PIPELINE_CODE)
                .eq("status", "active"));
        return pipeline == null ? "默认销售流程" : pipeline.getPipelineName();
    }

    /**
     * 构造默认销售阶段，保证老租户和旧商机阶段无需迁移即可继续使用。
     */
    private List<SalesStage> defaultStages(Long tenantId, String pipelineCode) {
        return Arrays.asList(
                new SalesStage(null, tenantId, pipelineCode, "qualified", "需求确认", "open", 10, DEFAULT_STAY_LIMIT_DAYS, 10, "active"),
                new SalesStage(null, tenantId, pipelineCode, "proposal", "报价方案", "open", 40, DEFAULT_STAY_LIMIT_DAYS, 20, "active"),
                new SalesStage(null, tenantId, pipelineCode, "negotiation", "谈判推进", "open", 70, DEFAULT_STAY_LIMIT_DAYS, 30, "active"),
                new SalesStage(null, tenantId, pipelineCode, "won", "赢单", "won", 100, 0, 40, "active"),
                new SalesStage(null, tenantId, pipelineCode, "lost", "输单", "lost", 0, 0, 50, "active")
        );
    }

    /**
     * 构造默认销售管道，承接未配置多管道的旧租户。
     */
    private List<SalesPipeline> defaultPipelines(Long tenantId) {
        return Arrays.asList(new SalesPipeline(null, tenantId, DEFAULT_PIPELINE_CODE, "默认销售流程", "active"));
    }

    /**
     * 构造销售管道响应行，每个管道内嵌自己的阶段，前端可按管道切换阶段下拉。
     */
    private List<Map<String, Object>> pipelineRows(Long tenantId) {
        List<Map<String, Object>> rows = new ArrayList<>();
        for (SalesPipeline pipeline : tenantPipelines(tenantId)) {
            rows.add(row("pipelineCode", pipeline.getPipelineCode(),
                    "pipelineName", pipeline.getPipelineName(),
                    "status", pipeline.getStatus(),
                    "stages", stageRows(tenantStages(tenantId, pipeline.getPipelineCode()))));
        }
        return rows;
    }

    /**
     * 兼容旧单管道提交格式，同时支持新的多管道提交格式。
     */
    private List<Map<String, Object>> pipelineBodies(Map<String, Object> body) {
        List<Map<String, Object>> pipelines = optionalList(body.get("pipelines"));
        if (!pipelines.isEmpty()) {
            return pipelines;
        }
        String pipelineName = optionalString(body.get("pipelineName"));
        if (pipelineName == null) {
            pipelineName = "默认销售流程";
        }
        Map<String, Object> defaultPipeline = row(
                "pipelineCode", DEFAULT_PIPELINE_CODE,
                "pipelineName", pipelineName,
                "stages", requiredList(body.get("stages"), "销售阶段不能为空")
        );
        return Arrays.asList(defaultPipeline);
    }

    private List<Map<String, Object>> stageRows(List<SalesStage> stages) {
        List<Map<String, Object>> rows = new ArrayList<>();
        for (SalesStage stage : stages) {
            rows.add(row("stageCode", stage.getStageCode(), "stageName", stage.getStageName(),
                    "stageType", stage.getStageType(), "winProbability", stage.getWinProbability(),
                    "stayLimitDays", stage.getStayLimitDays() == null ? DEFAULT_STAY_LIMIT_DAYS : stage.getStayLimitDays(),
                    "requiredFields", requiredFieldsList(stage.getRequiredFields()),
                    "sortOrder", stage.getSortOrder(), "status", stage.getStatus()));
        }
        return rows;
    }

    private List<Map<String, Object>> lossReasonRows(List<LossReason> reasons) {
        List<Map<String, Object>> rows = new ArrayList<>();
        for (LossReason reason : reasons) {
            rows.add(row("reasonCode", reason.getReasonCode(), "reasonName", reason.getReasonName(),
                    "sortOrder", reason.getSortOrder(), "status", reason.getStatus()));
        }
        return rows;
    }

    private QueryWrapper<SalesPipeline> tenantPipelineQuery(Long tenantId) {
        return new QueryWrapper<SalesPipeline>().eq("tenant_id", tenantId);
    }

    private QueryWrapper<SalesStage> tenantStageQuery(Long tenantId, String pipelineCode) {
        return new QueryWrapper<SalesStage>().eq("tenant_id", tenantId).eq("pipeline_code", pipelineCode);
    }

    private QueryWrapper<LossReason> tenantLossReasonQuery(Long tenantId) {
        return new QueryWrapper<LossReason>().eq("tenant_id", tenantId);
    }

    private SalesPipelineMapper requirePipelineMapper() {
        SalesPipelineMapper mapper = pipelineMapperProvider.getIfAvailable();
        if (mapper == null) {
            throw new IllegalStateException("销售管道组件不可用");
        }
        return mapper;
    }

    private SalesStageMapper requireStageMapper() {
        SalesStageMapper mapper = stageMapperProvider.getIfAvailable();
        if (mapper == null) {
            throw new IllegalStateException("销售阶段组件不可用");
        }
        return mapper;
    }

    private LossReasonMapper requireLossReasonMapper() {
        LossReasonMapper mapper = lossReasonMapperProvider.getIfAvailable();
        if (mapper == null) {
            throw new IllegalStateException("输单原因组件不可用");
        }
        return mapper;
    }

    private void writeTenantAuditLog(Long tenantId, Long actorUserId, String action, String detail) {
        AuditLogMapper auditLogMapper = auditLogMapperProvider.getIfAvailable();
        if (auditLogMapper == null) {
            return;
        }
        auditLogMapper.insert(new AuditLog(null, tenantId, actorUserId, action, detail));
    }

    private String requiredString(Object value, String message) {
        String text = optionalString(value);
        if (text == null) {
            throw new IllegalArgumentException(message);
        }
        return text;
    }

    private String optionalString(Object value) {
        if (value == null || String.valueOf(value).trim().isEmpty()) {
            return null;
        }
        return String.valueOf(value).trim();
    }

    private String normalizeStageType(Object value) {
        String stageType = optionalString(value);
        if (stageType == null) {
            return "open";
        }
        if ("open".equals(stageType) || "won".equals(stageType) || "lost".equals(stageType)) {
            return stageType;
        }
        throw new IllegalArgumentException("阶段类型只能是 open、won 或 lost");
    }

    private int boundedInt(Object value, int min, int max, String message) {
        return boundedInt(value, min, max, message, 0);
    }

    private int boundedInt(Object value, int min, int max, String message, int defaultValue) {
        int parsed = optionalInt(value, defaultValue);
        if (parsed < min || parsed > max) {
            throw new IllegalArgumentException(message);
        }
        return parsed;
    }

    private int optionalInt(Object value, int defaultValue) {
        if (value == null || String.valueOf(value).trim().isEmpty()) {
            return defaultValue;
        }
        try {
            return Integer.parseInt(String.valueOf(value).trim());
        } catch (NumberFormatException ex) {
            throw new IllegalArgumentException("数字格式无效");
        }
    }

    @SuppressWarnings("unchecked")
    private List<Map<String, Object>> requiredList(Object value, String message) {
        List<Map<String, Object>> rows = optionalList(value);
        if (rows.isEmpty()) {
            throw new IllegalArgumentException(message);
        }
        return rows;
    }

    @SuppressWarnings("unchecked")
    private List<Map<String, Object>> optionalList(Object value) {
        if (value == null) {
            return new ArrayList<>();
        }
        if (!(value instanceof List)) {
            throw new IllegalArgumentException("列表格式无效");
        }
        return (List<Map<String, Object>>) value;
    }

    private String requiredFieldsText(Object value) {
        if (value == null) {
            return "";
        }
        if (value instanceof List) {
            List<?> values = (List<?>) value;
            List<String> fields = new ArrayList<>();
            for (Object item : values) {
                String field = normalizeRequiredField(item);
                if (field != null && !fields.contains(field)) {
                    fields.add(field);
                }
            }
            return String.join(",", fields);
        }
        String text = optionalString(value);
        if (text == null) {
            return "";
        }
        return String.join(",", requiredFieldsList(text));
    }

    private List<String> requiredFieldsList(String value) {
        List<String> fields = new ArrayList<>();
        String text = optionalString(value);
        if (text == null) {
            return fields;
        }
        for (String item : text.split(",")) {
            String field = normalizeRequiredField(item);
            if (field != null && !fields.contains(field)) {
                fields.add(field);
            }
        }
        return fields;
    }

    private String normalizeRequiredField(Object value) {
        String field = optionalString(value);
        if (field == null) {
            return null;
        }
        if ("lossReason".equals(field) || "expectedCloseDate".equals(field) || "nextFollowAt".equals(field)) {
            return field;
        }
        throw new IllegalArgumentException("阶段必填字段只能是 lossReason、expectedCloseDate 或 nextFollowAt");
    }

    private Map<String, Object> row(Object... values) {
        Map<String, Object> data = new LinkedHashMap<>();
        for (int i = 0; i < values.length; i += 2) {
            data.put(String.valueOf(values[i]), values[i + 1]);
        }
        return data;
    }

    /**
     * 销售阶段定义值对象，用于商机服务在不暴露持久化模型细节的情况下解析阶段语义。
     */
    public static class SalesStageDefinition {
        private final String stageCode;
        private final String stageName;
        private final String stageType;
        private final List<String> requiredFields;

        /**
         * 创建阶段定义快照，后续商机状态映射只依赖该不可变信息。
         */
        public SalesStageDefinition(String stageCode, String stageName, String stageType) {
            this(stageCode, stageName, stageType, new ArrayList<>());
        }

        /**
         * 创建带必填字段规则的阶段定义快照，商机推进校验只依赖该不可变信息。
         */
        public SalesStageDefinition(String stageCode, String stageName, String stageType, List<String> requiredFields) {
            this.stageCode = stageCode;
            this.stageName = stageName;
            this.stageType = stageType;
            this.requiredFields = requiredFields == null ? new ArrayList<>() : new ArrayList<>(requiredFields);
        }

        public String getStageCode() { return stageCode; }
        public String getStageName() { return stageName; }
        public String getStageType() { return stageType; }
        public List<String> getRequiredFields() { return new ArrayList<>(requiredFields); }
    }
}
