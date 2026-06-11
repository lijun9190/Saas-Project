package com.aicode.saas.service;

import com.aicode.saas.module.audit.mapper.AuditLogMapper;
import com.aicode.saas.module.audit.model.AuditLog;
import com.aicode.saas.module.crm.mapper.ReportMetricMapper;
import com.aicode.saas.module.crm.model.ReportMetric;
import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * 租户自定义报表指标服务，负责指标白名单校验和配置保存。
 */
@Service
public class TenantReportMetricService {
    private final ObjectProvider<ReportMetricMapper> reportMetricMapperProvider;
    private final ObjectProvider<AuditLogMapper> auditLogMapperProvider;

    /**
     * 注入指标配置依赖，指标字段必须通过服务端白名单。
     */
    @Autowired
    public TenantReportMetricService(ObjectProvider<ReportMetricMapper> reportMetricMapperProvider,
                                     ObjectProvider<AuditLogMapper> auditLogMapperProvider) {
        this.reportMetricMapperProvider = reportMetricMapperProvider;
        this.auditLogMapperProvider = auditLogMapperProvider;
    }

    /**
     * 保存自定义指标，禁止任意 SQL 字段进入计算配置。
     */
    public Map<String, Object> saveMetric(Long tenantId, Long actorUserId, Map<String, Object> body) {
        String objectType = normalizeObjectType(body.get("objectType"));
        String calcType = normalizeCalcType(body.get("calcType"));
        String fieldCode = normalizeFieldCode(objectType, body.get("fieldCode"));
        ReportMetric metric = new ReportMetric(null, tenantId,
                requiredString(body.get("metricName"), "指标名称不能为空"),
                objectType, calcType, fieldCode, optionalString(body.get("filterConfig"), "{}"));
        requireReportMetricMapper().insert(metric);
        writeAudit(tenantId, actorUserId, "report_metric.saved", "保存报表指标 " + metric.getMetricName());
        return metricRow(metric);
    }

    /**
     * 查询当前租户自定义指标，可按对象类型过滤。
     */
    public List<Map<String, Object>> metrics(Long tenantId, String objectType) {
        String normalizedObjectType = objectType == null || objectType.trim().isEmpty() ? null : normalizeObjectType(objectType);
        QueryWrapper<ReportMetric> query = new QueryWrapper<ReportMetric>().eq("tenant_id", tenantId);
        if (normalizedObjectType != null) {
            query.eq("object_type", normalizedObjectType);
        }
        List<ReportMetric> rows = requireReportMetricMapper().selectList(query);
        List<Map<String, Object>> result = new ArrayList<>();
        if (rows == null) {
            return result;
        }
        for (ReportMetric metric : rows) {
            if (metric != null && tenantId.equals(metric.getTenantId())
                    && (normalizedObjectType == null || normalizedObjectType.equals(metric.getObjectType()))) {
                result.add(metricRow(metric));
            }
        }
        return result;
    }

    /**
     * 返回报表中心第一版核心指标口径，后续查询、看板和导出都以 metricCode 作为稳定契约。
     */
    public List<Map<String, Object>> coreMetricDefinitions() {
        List<Map<String, Object>> definitions = new ArrayList<>();
        definitions.add(coreMetric("sales_funnel_conversion", "销售漏斗转化率",
                "基于 crm_lead 与 crm_opportunity 的租户内线索、商机阶段数据，按阶段人数和金额计算阶段转化率。",
                fields("crm_lead", "crm_opportunity"),
                fields("timeRange", "departmentId", "ownerUserId", "leadSource", "opportunityStage"),
                fields("crm.report.view", "crm.opportunity.view")));
        definitions.add(coreMetric("customer_health_score", "客户健康评分",
                "基于客户健康度读模型的活跃度、合同状态、工单、拜访和跟进数据，按租户统一规则输出健康等级和评分。",
                fields("crm_customer", "crm_contract", "crm_ticket", "crm_visit_plan", "crm_follow_task"),
                fields("timeRange", "departmentId", "ownerUserId", "customerLevel", "healthLevel"),
                fields("crm.report.view", "crm.customer.view")));
        definitions.add(coreMetric("renewal_risk_customers", "续约风险客户数",
                "基于续约风险服务识别的临期合同、高风险健康等级和未处理风险记录，统计当前筛选范围内风险客户数量。",
                fields("crm_customer", "crm_contract", "crm_renewal_risk_record"),
                fields("timeRange", "departmentId", "ownerUserId", "customerLevel", "riskLevel"),
                fields("crm.report.view", "crm.customer.view", "crm.contract.view")));
        definitions.add(coreMetric("contract_receivable_amount", "合同应收回款金额",
                "基于 crm_contract 的已签约合同金额统计当前应收规模，金额字段按动作权限控制；真实回款表接入前不计算已回款差额。",
                fields("crm_contract"),
                fields("timeRange", "departmentId", "ownerUserId", "customerLevel", "contractStatus"),
                fields("crm.report.view", "crm.contract.view", "crm.metrics.amount.view")));
        definitions.add(coreMetric("ticket_sla_compliance", "工单 SLA 达标率",
                "基于租户工单 SLA 规则和工单响应、解决时间，统计按期响应、按期解决和逾期工单占比。",
                fields("crm_ticket", "crm_ticket_sla_rule"),
                fields("timeRange", "departmentId", "ownerUserId", "ticketStatus", "priority"),
                fields("crm.report.view", "crm.ticket.view")));
        definitions.add(coreMetric("visit_coverage_rate", "拜访覆盖率",
                "基于拜访计划、签到和客户负责人数据，计算筛选范围内已拜访客户数占应覆盖客户数的比例。",
                fields("crm_customer", "crm_visit_plan", "crm_visit_checkin"),
                fields("timeRange", "departmentId", "ownerUserId", "customerLevel", "visitStatus"),
                fields("crm.report.view", "crm.visit.view")));
        definitions.add(coreMetric("follow_completion_rate", "跟进完成率",
                "基于跟进任务计划完成时间和实际完成状态，统计筛选范围内已完成任务占应完成任务的比例。",
                fields("crm_follow_task"),
                fields("timeRange", "departmentId", "ownerUserId", "customerLevel", "followStatus"),
                fields("crm.report.view", "crm.follow.view")));
        definitions.add(coreMetric("stage_stay_duration", "阶段停留时长",
                "基于商机当前阶段和阶段历史，统计当前筛选范围内商机在当前阶段的平均停留天数。",
                fields("crm_opportunity", "crm_opportunity_stage_history"),
                fields("timeRange", "departmentId", "ownerUserId", "opportunityStage"),
                fields("crm.report.view", "crm.opportunity.view")));
        definitions.add(coreMetric("activity_completion_rate", "活动完成率",
                "基于统一活动读模型的活动状态，统计筛选范围内已完成活动占全部应处理活动的比例。",
                fields("crm_activity"),
                fields("timeRange", "departmentId", "ownerUserId", "activityStatus"),
                fields("crm.report.view", "crm.follow.view")));
        definitions.add(coreMetric("lead_response_duration", "线索响应时长",
                "基于线索创建时间和首次响应时间，统计当前筛选范围内已响应线索的平均响应分钟数。",
                fields("crm_lead"),
                fields("timeRange", "departmentId", "ownerUserId", "leadSource"),
                fields("crm.report.view", "crm.lead.view")));
        definitions.add(coreMetric("quote_approval_rate", "报价通过率",
                "基于报价单状态，统计当前筛选范围内已确认报价占全部报价的比例。",
                fields("crm_quote"),
                fields("timeRange", "departmentId", "ownerUserId", "opportunityStage"),
                fields("crm.report.view", "crm.quote.view")));
        definitions.add(coreMetric("renewal_progress_rate", "续约推进率",
                "基于续约商机来源合同和当前阶段，统计已离开续约核查阶段的续约商机占比。",
                fields("crm_opportunity", "crm_contract"),
                fields("timeRange", "departmentId", "ownerUserId", "opportunityStage"),
                fields("crm.report.view", "crm.contract.view", "crm.opportunity.view")));
        return definitions;
    }

    private String normalizeObjectType(Object value) {
        String objectType = requiredString(value, "指标对象不能为空");
        if (Arrays.asList("lead", "customer", "opportunity", "contract", "ticket").contains(objectType)) {
            return objectType;
        }
        throw new IllegalArgumentException("指标对象不支持");
    }

    private String normalizeCalcType(Object value) {
        String calcType = requiredString(value, "计算类型不能为空");
        if (Arrays.asList("count", "sum", "avg", "conversion_rate").contains(calcType)) {
            return calcType;
        }
        throw new IllegalArgumentException("计算类型不支持");
    }

    private String normalizeFieldCode(String objectType, Object value) {
        String fieldCode = requiredString(value, "指标字段不能为空");
        List<String> allowed = allowedFields(objectType);
        if (!allowed.contains(fieldCode)) {
            throw new IllegalArgumentException("指标字段不在白名单内");
        }
        return fieldCode;
    }

    private List<String> allowedFields(String objectType) {
        if ("contract".equals(objectType)) {
            return Arrays.asList("id", "amountCent", "contractStatus");
        }
        if ("opportunity".equals(objectType)) {
            return Arrays.asList("id", "amountCent", "stage", "status");
        }
        if ("ticket".equals(objectType)) {
            return Arrays.asList("id", "ticketStatus", "priority");
        }
        return Arrays.asList("id", "source", "priority", "lifecycleStage");
    }

    private Map<String, Object> metricRow(ReportMetric metric) {
        return row("id", metric.getId(), "tenantId", metric.getTenantId(), "metricName", metric.getMetricName(),
                "objectType", metric.getObjectType(), "calcType", metric.getCalcType(),
                "fieldCode", metric.getFieldCode(), "filterConfig", metric.getFilterConfig());
    }

    private Map<String, Object> coreMetric(String metricCode, String displayName, String calculationRule,
                                           List<String> dataSources,
                                           List<String> filterDimensions, List<String> permissionRequirements) {
        return row("metricCode", metricCode, "displayName", displayName, "calculationRule", calculationRule,
                "dataSources", dataSources, "filterDimensions", filterDimensions,
                "permissionRequirements", permissionRequirements);
    }

    private List<String> fields(String... values) {
        return Arrays.asList(values);
    }

    private String requiredString(Object value, String message) {
        String text = optionalString(value, null);
        if (text == null) {
            throw new IllegalArgumentException(message);
        }
        return text;
    }

    private String optionalString(Object value, String fallback) {
        if (value == null || String.valueOf(value).trim().isEmpty()) {
            return fallback;
        }
        return String.valueOf(value).trim();
    }

    private void writeAudit(Long tenantId, Long actorUserId, String action, String detail) {
        AuditLogMapper mapper = auditLogMapperProvider == null ? null : auditLogMapperProvider.getIfAvailable();
        if (mapper != null) {
            mapper.insert(new AuditLog(null, tenantId, actorUserId, action, detail));
        }
    }

    private ReportMetricMapper requireReportMetricMapper() {
        ReportMetricMapper mapper = reportMetricMapperProvider == null ? null : reportMetricMapperProvider.getIfAvailable();
        if (mapper == null) {
            throw new IllegalStateException("报表指标组件不可用");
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
