package com.aicode.saas.service;

import com.aicode.saas.module.audit.mapper.AuditLogMapper;
import com.aicode.saas.module.audit.model.AuditLog;
import com.aicode.saas.module.crm.mapper.ReportViewMapper;
import com.aicode.saas.module.crm.mapper.TenantBusinessConfigMapper;
import com.aicode.saas.module.crm.mapper.TenantDictionaryItemMapper;
import com.aicode.saas.module.crm.mapper.TenantInitializationStatusMapper;
import com.aicode.saas.module.crm.mapper.TenantNumberingRuleMapper;
import com.aicode.saas.module.crm.mapper.TenantStageConfigMapper;
import com.aicode.saas.module.crm.model.ReportView;
import com.aicode.saas.module.crm.model.TenantBusinessConfig;
import com.aicode.saas.module.crm.model.TenantDictionaryItem;
import com.aicode.saas.module.crm.model.TenantInitializationStatus;
import com.aicode.saas.module.crm.model.TenantNumberingRule;
import com.aicode.saas.module.crm.model.TenantStageConfig;
import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * 租户初始化模板服务，负责展示平台默认模板并幂等应用到新租户配置表。
 */
@Service
public class TenantInitializationTemplateService {
    private static final String TEMPLATE_VERSION = "v1";
    private static final Long SYSTEM_REPORT_VIEW_USER_ID = 0L;

    private final ObjectProvider<TenantDictionaryItemMapper> dictionaryMapperProvider;
    private final ObjectProvider<TenantStageConfigMapper> stageMapperProvider;
    private final ObjectProvider<TenantNumberingRuleMapper> numberingRuleMapperProvider;
    private final ObjectProvider<TenantBusinessConfigMapper> businessConfigMapperProvider;
    private final ObjectProvider<ReportViewMapper> reportViewMapperProvider;
    private final ObjectProvider<TenantInitializationStatusMapper> statusMapperProvider;
    private final ObjectProvider<AuditLogMapper> auditLogMapperProvider;

    /**
     * 注入初始化所需 Mapper，初始化写入按租户隔离并保留失败状态以便重试。
     */
    @Autowired
    public TenantInitializationTemplateService(ObjectProvider<TenantDictionaryItemMapper> dictionaryMapperProvider,
                                               ObjectProvider<TenantStageConfigMapper> stageMapperProvider,
                                               ObjectProvider<TenantNumberingRuleMapper> numberingRuleMapperProvider,
                                               ObjectProvider<TenantBusinessConfigMapper> businessConfigMapperProvider,
                                               ObjectProvider<ReportViewMapper> reportViewMapperProvider,
                                               ObjectProvider<TenantInitializationStatusMapper> statusMapperProvider,
                                               ObjectProvider<AuditLogMapper> auditLogMapperProvider) {
        this.dictionaryMapperProvider = dictionaryMapperProvider;
        this.stageMapperProvider = stageMapperProvider;
        this.numberingRuleMapperProvider = numberingRuleMapperProvider;
        this.businessConfigMapperProvider = businessConfigMapperProvider;
        this.reportViewMapperProvider = reportViewMapperProvider;
        this.statusMapperProvider = statusMapperProvider;
        this.auditLogMapperProvider = auditLogMapperProvider;
    }

    /**
     * 返回平台默认初始化模板，平台管理员可维护，租户管理员只能查看继承结果。
     */
    public Map<String, Object> defaultTemplate(String roleScope, String roleCode) {
        boolean maintainable = "platform".equals(roleScope) && "platform_admin".equals(roleCode);
        return row("templateVersion", TEMPLATE_VERSION,
                "source", "platform",
                "maintainable", maintainable,
                "dictionaryItems", dictionaryRows(),
                "stageConfigs", stageRows(),
                "numberingRules", numberingRows(),
                "businessRules", businessRuleRows(),
                "reportViews", reportViewRows());
    }

    /**
     * 查询租户初始化状态，状态不存在时返回 pending，便于前端显示可初始化入口。
     */
    public Map<String, Object> initializationStatus(Long tenantId) {
        TenantInitializationStatusMapper mapper = statusMapper();
        TenantInitializationStatus status = mapper == null ? null : mapper.selectOne(new QueryWrapper<TenantInitializationStatus>()
                .eq("tenant_id", tenantId));
        if (status == null) {
            return row("tenantId", tenantId, "templateVersion", TEMPLATE_VERSION, "status", "pending",
                    "createdCount", 0, "skippedCount", 0, "lastError", null, "reason", null,
                    "initializedAt", null);
        }
        return statusRow(status);
    }

    /**
     * 幂等应用平台默认模板，已有租户配置只跳过不覆盖，失败时记录 failed 状态。
     */
    @Transactional
    public Map<String, Object> applyDefaultTemplate(Long tenantId, Long actorUserId, String reason) {
        String applyReason = optionalString(reason, "应用平台默认初始化模板");
        int createdCount = 0;
        int skippedCount = 0;
        try {
            ApplyCounter dictionaryCounter = applyDictionaries(tenantId);
            createdCount += dictionaryCounter.created;
            skippedCount += dictionaryCounter.skipped;
            ApplyCounter stageCounter = applyStages(tenantId);
            createdCount += stageCounter.created;
            skippedCount += stageCounter.skipped;
            ApplyCounter numberingCounter = applyNumberingRules(tenantId);
            createdCount += numberingCounter.created;
            skippedCount += numberingCounter.skipped;
            ApplyCounter businessRuleCounter = applyBusinessRules(tenantId);
            createdCount += businessRuleCounter.created;
            skippedCount += businessRuleCounter.skipped;
            ApplyCounter reportViewCounter = applyReportViews(tenantId);
            createdCount += reportViewCounter.created;
            skippedCount += reportViewCounter.skipped;
            TenantInitializationStatus status = upsertStatus(tenantId, "success", createdCount, skippedCount,
                    null, applyReason);
            writeAudit(tenantId, actorUserId, "tenant_initialization.applied",
                    "应用默认模板 " + TEMPLATE_VERSION + "，创建=" + createdCount + "，跳过=" + skippedCount);
            return statusRow(status);
        } catch (RuntimeException ex) {
            String safeError = safeError(ex);
            upsertStatus(tenantId, "failed", 0, 0, safeError, applyReason);
            writeAudit(tenantId, actorUserId, "tenant_initialization.failed",
                    "应用默认模板 " + TEMPLATE_VERSION + " 失败，原因=" + safeError);
            throw new IllegalStateException("租户初始化失败：" + safeError, ex);
        }
    }

    /**
     * 应用默认字典项，按租户、字典类型和编码判断是否已存在。
     */
    private ApplyCounter applyDictionaries(Long tenantId) {
        TenantDictionaryItemMapper mapper = requireDictionaryMapper();
        ApplyCounter counter = new ApplyCounter();
        for (Map<String, Object> row : dictionaryRows()) {
            TenantDictionaryItem existing = mapper.selectOne(new QueryWrapper<TenantDictionaryItem>()
                    .eq("tenant_id", tenantId)
                    .eq("dictionary_type", row.get("dictionaryType"))
                    .eq("item_code", row.get("itemCode")));
            if (existing != null) {
                counter.skipped++;
                continue;
            }
            mapper.insert(new TenantDictionaryItem(null, tenantId, string(row.get("dictionaryType")),
                    string(row.get("itemCode")), string(row.get("itemName")),
                    intValue(row.get("sortOrder")), booleanValue(row.get("enabled")), true));
            counter.created++;
        }
        return counter;
    }

    /**
     * 应用默认阶段配置，按租户、阶段组和阶段编码判断是否已存在。
     */
    private ApplyCounter applyStages(Long tenantId) {
        TenantStageConfigMapper mapper = requireStageMapper();
        ApplyCounter counter = new ApplyCounter();
        for (Map<String, Object> row : stageRows()) {
            TenantStageConfig existing = mapper.selectOne(new QueryWrapper<TenantStageConfig>()
                    .eq("tenant_id", tenantId)
                    .eq("stage_group", row.get("stageGroup"))
                    .eq("stage_code", row.get("stageCode")));
            if (existing != null) {
                counter.skipped++;
                continue;
            }
            mapper.insert(new TenantStageConfig(null, tenantId, string(row.get("stageGroup")),
                    string(row.get("stageCode")), string(row.get("stageName")), string(row.get("stageType")),
                    intValue(row.get("sortOrder")), booleanValue(row.get("defaultStage")),
                    booleanValue(row.get("enabled")), true));
            counter.created++;
        }
        return counter;
    }

    /**
     * 应用默认编号规则，已有租户编号规则不覆盖，避免序列号回退导致重复。
     */
    private ApplyCounter applyNumberingRules(Long tenantId) {
        TenantNumberingRuleMapper mapper = requireNumberingRuleMapper();
        ApplyCounter counter = new ApplyCounter();
        for (Map<String, Object> row : numberingRows()) {
            TenantNumberingRule existing = mapper.selectOne(new QueryWrapper<TenantNumberingRule>()
                    .eq("tenant_id", tenantId)
                    .eq("object_type", row.get("objectType")));
            if (existing != null) {
                counter.skipped++;
                continue;
            }
            mapper.insert(new TenantNumberingRule(null, tenantId, string(row.get("objectType")),
                    string(row.get("prefix")), string(row.get("datePattern")), 0,
                    intValue(row.get("minWidth")), booleanValue(row.get("enabled"))));
            counter.created++;
        }
        return counter;
    }

    /**
     * 应用默认业务规则配置，租户已有覆盖值不覆盖，避免改变后续计算口径。
     */
    private ApplyCounter applyBusinessRules(Long tenantId) {
        TenantBusinessConfigMapper mapper = requireBusinessConfigMapper();
        ApplyCounter counter = new ApplyCounter();
        for (Map<String, Object> row : businessRuleRows()) {
            TenantBusinessConfig existing = mapper.selectOne(new QueryWrapper<TenantBusinessConfig>()
                    .eq("tenant_id", tenantId)
                    .eq("config_category", "business_rule")
                    .eq("config_key", row.get("ruleKey")));
            if (existing != null) {
                counter.skipped++;
                continue;
            }
            mapper.insert(new TenantBusinessConfig(null, tenantId, "business_rule", string(row.get("ruleKey")),
                    string(row.get("defaultValue")), true, 1, "tenant"));
            counter.created++;
        }
        return counter;
    }

    /**
     * 应用默认报表视图，系统默认视图使用 userId=0 且 shared=true 表示租户共享。
     */
    private ApplyCounter applyReportViews(Long tenantId) {
        ReportViewMapper mapper = requireReportViewMapper();
        ApplyCounter counter = new ApplyCounter();
        for (Map<String, Object> row : reportViewRows()) {
            ReportView existing = mapper.selectOne(new QueryWrapper<ReportView>()
                    .eq("tenant_id", tenantId)
                    .eq("user_id", SYSTEM_REPORT_VIEW_USER_ID)
                    .eq("report_type", row.get("reportType"))
                    .eq("view_name", row.get("viewName")));
            if (existing != null) {
                counter.skipped++;
                continue;
            }
            mapper.insert(new ReportView(null, tenantId, SYSTEM_REPORT_VIEW_USER_ID,
                    string(row.get("viewName")), string(row.get("reportType")),
                    string(row.get("chartType")), string(row.get("filterConfig")),
                    string(row.get("groupConfig")), string(row.get("sortConfig")),
                    string(row.get("fieldConfig")), true));
            counter.created++;
        }
        return counter;
    }

    /**
     * 写入或更新初始化状态，成功和失败都复用同一租户状态行。
     */
    private TenantInitializationStatus upsertStatus(Long tenantId, String status, int createdCount, int skippedCount,
                                                    String lastError, String reason) {
        TenantInitializationStatusMapper mapper = requireStatusMapper();
        TenantInitializationStatus existing = mapper.selectOne(new QueryWrapper<TenantInitializationStatus>()
                .eq("tenant_id", tenantId));
        if (existing == null) {
            TenantInitializationStatus created = new TenantInitializationStatus(null, tenantId, TEMPLATE_VERSION,
                    status, createdCount, skippedCount, lastError, reason);
            mapper.insert(created);
            return created;
        }
        if ("success".equals(status)) {
            existing.markSuccess(TEMPLATE_VERSION, createdCount, skippedCount, reason);
        } else {
            existing.markFailed(TEMPLATE_VERSION, lastError, reason);
        }
        mapper.updateById(existing);
        return existing;
    }

    private List<Map<String, Object>> dictionaryRows() {
        List<Map<String, Object>> rows = new ArrayList<>();
        rows.add(row("dictionaryType", "customer_level", "itemCode", "normal", "itemName", "普通客户", "sortOrder", 10, "enabled", true));
        rows.add(row("dictionaryType", "customer_level", "itemCode", "vip", "itemName", "重点客户", "sortOrder", 20, "enabled", true));
        rows.add(row("dictionaryType", "customer_source", "itemCode", "manual", "itemName", "手工录入", "sortOrder", 10, "enabled", true));
        rows.add(row("dictionaryType", "customer_source", "itemCode", "web_form", "itemName", "公开表单", "sortOrder", 20, "enabled", true));
        rows.add(row("dictionaryType", "contract_type", "itemCode", "new_sale", "itemName", "新签合同", "sortOrder", 10, "enabled", true));
        rows.add(row("dictionaryType", "contract_type", "itemCode", "renewal", "itemName", "续费合同", "sortOrder", 20, "enabled", true));
        rows.add(row("dictionaryType", "ticket_type", "itemCode", "after_sale", "itemName", "售后问题", "sortOrder", 10, "enabled", true));
        rows.add(row("dictionaryType", "ticket_type", "itemCode", "implementation", "itemName", "实施支持", "sortOrder", 20, "enabled", true));
        rows.add(row("dictionaryType", "visit_type", "itemCode", "onsite", "itemName", "上门拜访", "sortOrder", 10, "enabled", true));
        rows.add(row("dictionaryType", "visit_type", "itemCode", "remote", "itemName", "远程沟通", "sortOrder", 20, "enabled", true));
        return rows;
    }

    private List<Map<String, Object>> stageRows() {
        List<Map<String, Object>> rows = new ArrayList<>();
        rows.add(row("stageGroup", "opportunity_stage", "stageCode", "qualified", "stageName", "需求确认", "stageType", "open", "sortOrder", 10, "defaultStage", true, "enabled", true));
        rows.add(row("stageGroup", "opportunity_stage", "stageCode", "proposal", "stageName", "方案报价", "stageType", "open", "sortOrder", 20, "defaultStage", false, "enabled", true));
        rows.add(row("stageGroup", "opportunity_stage", "stageCode", "won", "stageName", "赢单", "stageType", "won", "sortOrder", 40, "defaultStage", false, "enabled", true));
        rows.add(row("stageGroup", "opportunity_stage", "stageCode", "lost", "stageName", "输单", "stageType", "lost", "sortOrder", 50, "defaultStage", false, "enabled", true));
        rows.add(row("stageGroup", "customer_lifecycle", "stageCode", "new", "stageName", "新客户", "stageType", "open", "sortOrder", 10, "defaultStage", true, "enabled", true));
        rows.add(row("stageGroup", "customer_lifecycle", "stageCode", "active", "stageName", "活跃客户", "stageType", "open", "sortOrder", 20, "defaultStage", false, "enabled", true));
        rows.add(row("stageGroup", "customer_lifecycle", "stageCode", "sleeping", "stageName", "沉睡客户", "stageType", "closed", "sortOrder", 30, "defaultStage", false, "enabled", true));
        rows.add(row("stageGroup", "contract_status", "stageCode", "draft", "stageName", "草稿", "stageType", "open", "sortOrder", 10, "defaultStage", true, "enabled", true));
        rows.add(row("stageGroup", "contract_status", "stageCode", "active", "stageName", "执行中", "stageType", "open", "sortOrder", 20, "defaultStage", false, "enabled", true));
        rows.add(row("stageGroup", "ticket_status", "stageCode", "open", "stageName", "待处理", "stageType", "open", "sortOrder", 10, "defaultStage", true, "enabled", true));
        rows.add(row("stageGroup", "ticket_status", "stageCode", "closed", "stageName", "已关闭", "stageType", "closed", "sortOrder", 40, "defaultStage", false, "enabled", true));
        return rows;
    }

    private List<Map<String, Object>> numberingRows() {
        List<Map<String, Object>> rows = new ArrayList<>();
        rows.add(row("objectType", "customer", "prefix", "CUST", "datePattern", "yyyyMMdd", "minWidth", 4, "enabled", true));
        rows.add(row("objectType", "contract", "prefix", "HT", "datePattern", "yyyyMM", "minWidth", 4, "enabled", true));
        rows.add(row("objectType", "ticket", "prefix", "TICKET", "datePattern", "yyyyMMdd", "minWidth", 4, "enabled", true));
        rows.add(row("objectType", "visit_plan", "prefix", "VISIT", "datePattern", "yyyyMMdd", "minWidth", 4, "enabled", true));
        return rows;
    }

    private List<Map<String, Object>> businessRuleRows() {
        List<Map<String, Object>> rows = new ArrayList<>();
        rows.add(row("ruleKey", "public_pool_recycle_days", "defaultValue", "15", "description", "公海回收天数"));
        rows.add(row("ruleKey", "public_pool_retain_days", "defaultValue", "7", "description", "公海保留天数"));
        rows.add(row("ruleKey", "public_pool_claim_limit", "defaultValue", "50", "description", "公海领取上限"));
        rows.add(row("ruleKey", "public_pool_owner_protect_days", "defaultValue", "30", "description", "历史负责人保护天数"));
        rows.add(row("ruleKey", "renewal_reminder_days", "defaultValue", "30", "description", "续约提醒提前天数"));
        rows.add(row("ruleKey", "customer_sleep_days", "defaultValue", "60", "description", "客户沉睡天数"));
        rows.add(row("ruleKey", "single_file_limit_mb", "defaultValue", "10", "description", "单文件上传限制"));
        rows.add(row("ruleKey", "default_goal_period", "defaultValue", "month", "description", "经营目标默认周期"));
        return rows;
    }

    private List<Map<String, Object>> reportViewRows() {
        List<Map<String, Object>> rows = new ArrayList<>();
        rows.add(row("viewName", "销售漏斗默认视图", "reportType", "sales", "chartType", "bar",
                "filterConfig", "{}", "groupConfig", "{stage=true}", "sortConfig", "{amount=desc}",
                "fieldConfig", "{fields=[stage,amount,owner]}", "shared", true));
        rows.add(row("viewName", "续约风险默认视图", "reportType", "renewal", "chartType", "line",
                "filterConfig", "{riskLevel=high}", "groupConfig", "{expireMonth=true}", "sortConfig", "{expireDate=asc}",
                "fieldConfig", "{fields=[customer,riskLevel,expireDate]}", "shared", true));
        return rows;
    }

    private Map<String, Object> statusRow(TenantInitializationStatus status) {
        return row("tenantId", status.getTenantId(), "templateVersion", status.getTemplateVersion(),
                "status", status.getStatus(), "createdCount", status.getCreatedCount(),
                "skippedCount", status.getSkippedCount(), "lastError", status.getLastError(),
                "reason", status.getReason(), "initializedAt", status.getInitializedAt());
    }

    private void writeAudit(Long tenantId, Long actorUserId, String action, String detail) {
        AuditLogMapper mapper = auditLogMapper();
        if (mapper != null) {
            mapper.insert(new AuditLog(null, tenantId, actorUserId, action, detail));
        }
    }

    private TenantDictionaryItemMapper requireDictionaryMapper() {
        TenantDictionaryItemMapper mapper = dictionaryMapperProvider == null ? null : dictionaryMapperProvider.getIfAvailable();
        if (mapper == null) {
            throw new IllegalStateException("字典初始化组件不可用");
        }
        return mapper;
    }

    private TenantStageConfigMapper requireStageMapper() {
        TenantStageConfigMapper mapper = stageMapperProvider == null ? null : stageMapperProvider.getIfAvailable();
        if (mapper == null) {
            throw new IllegalStateException("阶段初始化组件不可用");
        }
        return mapper;
    }

    private TenantNumberingRuleMapper requireNumberingRuleMapper() {
        TenantNumberingRuleMapper mapper = numberingRuleMapperProvider == null ? null : numberingRuleMapperProvider.getIfAvailable();
        if (mapper == null) {
            throw new IllegalStateException("编号初始化组件不可用");
        }
        return mapper;
    }

    private TenantBusinessConfigMapper requireBusinessConfigMapper() {
        TenantBusinessConfigMapper mapper = businessConfigMapperProvider == null ? null : businessConfigMapperProvider.getIfAvailable();
        if (mapper == null) {
            throw new IllegalStateException("业务规则初始化组件不可用");
        }
        return mapper;
    }

    private ReportViewMapper requireReportViewMapper() {
        ReportViewMapper mapper = reportViewMapperProvider == null ? null : reportViewMapperProvider.getIfAvailable();
        if (mapper == null) {
            throw new IllegalStateException("报表视图初始化组件不可用");
        }
        return mapper;
    }

    private TenantInitializationStatusMapper requireStatusMapper() {
        TenantInitializationStatusMapper mapper = statusMapper();
        if (mapper == null) {
            throw new IllegalStateException("初始化状态组件不可用");
        }
        return mapper;
    }

    private TenantInitializationStatusMapper statusMapper() {
        return statusMapperProvider == null ? null : statusMapperProvider.getIfAvailable();
    }

    private AuditLogMapper auditLogMapper() {
        return auditLogMapperProvider == null ? null : auditLogMapperProvider.getIfAvailable();
    }

    private String safeError(Exception ex) {
        String message = ex.getMessage() == null ? ex.getClass().getSimpleName() : ex.getMessage();
        return message.length() > 200 ? message.substring(0, 200) : message;
    }

    private String optionalString(Object value, String defaultValue) {
        if (value == null || String.valueOf(value).trim().isEmpty()) {
            return defaultValue;
        }
        return String.valueOf(value).trim();
    }

    private String string(Object value) {
        return value == null ? "" : String.valueOf(value);
    }

    private int intValue(Object value) {
        return value instanceof Number ? ((Number) value).intValue() : Integer.parseInt(String.valueOf(value));
    }

    private boolean booleanValue(Object value) {
        return value instanceof Boolean ? (Boolean) value : Boolean.parseBoolean(String.valueOf(value));
    }

    private Map<String, Object> row(Object... values) {
        Map<String, Object> data = new LinkedHashMap<>();
        for (int i = 0; i < values.length; i += 2) {
            data.put(String.valueOf(values[i]), values[i + 1]);
        }
        return data;
    }

    /**
     * 初始化计数器，区分本次创建和幂等跳过的配置数量。
     */
    private static class ApplyCounter {
        private int created;
        private int skipped;
    }
}
