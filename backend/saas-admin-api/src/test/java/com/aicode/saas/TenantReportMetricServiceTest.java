package com.aicode.saas;

import com.aicode.saas.module.audit.mapper.AuditLogMapper;
import com.aicode.saas.module.crm.mapper.ReportMetricMapper;
import com.aicode.saas.module.crm.model.ReportMetric;
import com.aicode.saas.service.TenantReportMetricService;
import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.ObjectProvider;

import java.util.Arrays;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * 自定义报表指标服务测试，验证指标白名单和租户边界。
 */
class TenantReportMetricServiceTest {

    /**
     * 验证报表中心核心指标口径以稳定编码暴露给后续查询、看板和导出复用。
     */
    @Test
    void shouldReturnCoreMetricDefinitions() {
        TenantReportMetricService service = new TenantReportMetricService(missingProvider(), missingProvider());

        List<Map<String, Object>> definitions = service.coreMetricDefinitions();

        assertEquals(12, definitions.size());
        Set<String> metricCodes = new LinkedHashSet<>();
        for (Map<String, Object> definition : definitions) {
            metricCodes.add(String.valueOf(definition.get("metricCode")));
        }
        assertEquals(new LinkedHashSet<>(Arrays.asList(
                "sales_funnel_conversion",
                "customer_health_score",
                "renewal_risk_customers",
                "contract_receivable_amount",
                "ticket_sla_compliance",
                "visit_coverage_rate",
                "follow_completion_rate",
                "stage_stay_duration",
                "activity_completion_rate",
                "lead_response_duration",
                "quote_approval_rate",
                "renewal_progress_rate"
        )), metricCodes);

        Map<String, Object> salesFunnel = findDefinition(definitions, "sales_funnel_conversion");
        assertEquals("销售漏斗转化率", salesFunnel.get("displayName"));
        assertEquals(Arrays.asList("timeRange", "departmentId", "ownerUserId", "leadSource", "opportunityStage"),
                salesFunnel.get("filterDimensions"));
        assertEquals(Arrays.asList("crm.report.view", "crm.opportunity.view"),
                salesFunnel.get("permissionRequirements"));
        assertEquals("基于 crm_lead 与 crm_opportunity 的租户内线索、商机阶段数据，按阶段人数和金额计算阶段转化率。",
                salesFunnel.get("calculationRule"));

        Map<String, Object> receivable = findDefinition(definitions, "contract_receivable_amount");
        assertEquals("合同应收回款金额", receivable.get("displayName"));
        assertEquals(Arrays.asList("crm_contract"), receivable.get("dataSources"));
        assertEquals(Arrays.asList("crm.report.view", "crm.contract.view", "crm.metrics.amount.view"),
                receivable.get("permissionRequirements"));
        assertEquals("基于 crm_contract 的已签约合同金额统计当前应收规模，金额字段按动作权限控制；真实回款表接入前不计算已回款差额。",
                receivable.get("calculationRule"));

        Map<String, Object> stageStay = findDefinition(definitions, "stage_stay_duration");
        assertEquals("阶段停留时长", stageStay.get("displayName"));
        assertEquals(Arrays.asList("crm_opportunity", "crm_opportunity_stage_history"),
                stageStay.get("dataSources"));
        assertEquals(Arrays.asList("timeRange", "departmentId", "ownerUserId", "opportunityStage"),
                stageStay.get("filterDimensions"));
        assertEquals(Arrays.asList("crm.report.view", "crm.opportunity.view"),
                stageStay.get("permissionRequirements"));

        Map<String, Object> leadResponse = findDefinition(definitions, "lead_response_duration");
        assertEquals("线索响应时长", leadResponse.get("displayName"));
        assertEquals(Arrays.asList("crm_lead"), leadResponse.get("dataSources"));
        assertEquals(Arrays.asList("crm.report.view", "crm.lead.view"),
                leadResponse.get("permissionRequirements"));
    }

    /**
     * 验证保存合同金额求和指标时限制对象、计算类型和字段白名单。
     */
    @Test
    @SuppressWarnings("unchecked")
    void shouldSaveWhitelistedMetric() throws Exception {
        ReportMetricMapper mapper = mock(ReportMetricMapper.class);
        AuditLogMapper auditLogMapper = mock(AuditLogMapper.class);
        when(mapper.insert(any(ReportMetric.class))).thenAnswer(invocation -> {
            setId(invocation.getArgument(0), 801L);
            return 1;
        });
        TenantReportMetricService service = new TenantReportMetricService(provider(mapper), provider(auditLogMapper));

        Map<String, Object> row = service.saveMetric(88L, 10L, map(
                "metricName", "合同金额", "objectType", "contract", "calcType", "sum",
                "fieldCode", "amountCent", "filterConfig", "{}"));

        assertEquals(801L, row.get("id"));
        assertEquals("sum", row.get("calcType"));
        verify(auditLogMapper).insert(any());
    }

    /**
     * 验证任意 SQL 字段不能作为指标字段保存。
     */
    @Test
    void shouldRejectUnsafeMetricField() {
        TenantReportMetricService service = new TenantReportMetricService(missingProvider(), missingProvider());

        assertThrows(IllegalArgumentException.class, () -> service.saveMetric(88L, 10L, map(
                "metricName", "危险指标", "objectType", "customer", "calcType", "sum",
                "fieldCode", "password from user")));
    }

    /**
     * 验证指标查询只返回当前租户配置。
     */
    @Test
    @SuppressWarnings("unchecked")
    void shouldListMetricsWithinTenant() {
        ReportMetricMapper mapper = mock(ReportMetricMapper.class);
        when(mapper.selectList(any(QueryWrapper.class))).thenReturn(Arrays.asList(
                new ReportMetric(1L, 88L, "客户数", "customer", "count", "id", "{}"),
                new ReportMetric(2L, 99L, "外部指标", "customer", "count", "id", "{}")
        ));
        TenantReportMetricService service = new TenantReportMetricService(provider(mapper), missingProvider());

        List<Map<String, Object>> rows = service.metrics(88L, "customer");

        assertEquals(1, rows.size());
        assertEquals("客户数", rows.get(0).get("metricName"));
    }

    private void setId(Object target, Long value) throws Exception {
        java.lang.reflect.Field field = target.getClass().getDeclaredField("id");
        field.setAccessible(true);
        field.set(target, value);
    }

    @SuppressWarnings("unchecked")
    private <T> ObjectProvider<T> provider(T value) {
        ObjectProvider<T> provider = mock(ObjectProvider.class);
        when(provider.getIfAvailable()).thenReturn(value);
        return provider;
    }

    @SuppressWarnings("unchecked")
    private <T> ObjectProvider<T> missingProvider() {
        ObjectProvider<T> provider = mock(ObjectProvider.class);
        when(provider.getIfAvailable()).thenReturn(null);
        return provider;
    }

    private Map<String, Object> map(Object... values) {
        Map<String, Object> data = new java.util.LinkedHashMap<>();
        for (int i = 0; i < values.length; i += 2) {
            data.put(String.valueOf(values[i]), values[i + 1]);
        }
        return data;
    }

    private Map<String, Object> findDefinition(List<Map<String, Object>> definitions, String metricCode) {
        for (Map<String, Object> definition : definitions) {
            if (metricCode.equals(definition.get("metricCode"))) {
                return definition;
            }
        }
        throw new AssertionError("未找到指标口径：" + metricCode);
    }
}
