package com.aicode.saas;

import com.aicode.saas.module.crm.mapper.OpportunityMapper;
import com.aicode.saas.module.crm.mapper.CrmActivityMapper;
import com.aicode.saas.module.crm.mapper.ContractMapper;
import com.aicode.saas.module.crm.mapper.CustomerMapper;
import com.aicode.saas.module.crm.mapper.FollowTaskMapper;
import com.aicode.saas.module.crm.mapper.LeadMapper;
import com.aicode.saas.module.crm.mapper.OpportunityStageHistoryMapper;
import com.aicode.saas.module.crm.mapper.QuoteMapper;
import com.aicode.saas.module.crm.mapper.TicketMapper;
import com.aicode.saas.module.crm.mapper.VisitCheckinMapper;
import com.aicode.saas.module.crm.mapper.VisitPlanMapper;
import com.aicode.saas.module.crm.mapper.SalesStageMapper;
import com.aicode.saas.module.crm.model.Contract;
import com.aicode.saas.module.crm.model.CrmActivity;
import com.aicode.saas.module.crm.model.Customer;
import com.aicode.saas.module.crm.model.FollowTask;
import com.aicode.saas.module.crm.model.Lead;
import com.aicode.saas.module.crm.model.Opportunity;
import com.aicode.saas.module.crm.model.OpportunityStageHistory;
import com.aicode.saas.module.crm.model.Quote;
import com.aicode.saas.module.crm.model.SalesStage;
import com.aicode.saas.module.crm.model.Ticket;
import com.aicode.saas.module.crm.model.VisitCheckin;
import com.aicode.saas.module.crm.model.VisitPlan;
import com.aicode.saas.service.TenantOpportunityForecastCalculationService;
import com.aicode.saas.service.RbacPermissionService;
import com.aicode.saas.service.TenantReportCenterService;
import com.aicode.saas.service.TenantReportFilterService;
import com.aicode.saas.service.TenantReportMetricService;
import com.aicode.saas.service.TenantSalesProcessService;
import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.test.util.ReflectionTestUtils;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.Arrays;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

/**
 * 报表中心查询服务测试，验证统一入口的报表类型、数据范围和动态字段白名单。
 */
class TenantReportCenterServiceTest {

    /**
     * 验证销售报表返回指标卡、趋势、分布和明细容器，并按普通成员收敛负责人范围。
     */
    @Test
    @SuppressWarnings("unchecked")
    void shouldBuildSalesReportWithinMemberScope() {
        OpportunityMapper opportunityMapper = mock(OpportunityMapper.class);
        SalesStageMapper salesStageMapper = mock(SalesStageMapper.class);
        when(opportunityMapper.selectList(any(QueryWrapper.class))).thenReturn(Arrays.asList(
                new Opportunity(901L, 88L, 501L, "需求商机", 20L, 100000, "qualified", LocalDate.now(), null),
                new Opportunity(902L, 88L, 502L, "方案商机", 20L, 200000, "proposal", LocalDate.now(), null),
                new Opportunity(903L, 88L, 503L, "他人商机", 21L, 300000, "proposal", LocalDate.now(), null)
        ));
        when(salesStageMapper.selectList(any(QueryWrapper.class))).thenReturn(Arrays.asList(
                new SalesStage(null, 88L, "default", "qualified", "需求确认", "open", 20, 10, "", 10, "active"),
                new SalesStage(null, 88L, "default", "proposal", "方案报价", "open", 80, 10, "", 20, "active")
        ));
        TenantSalesProcessService salesProcessService = new TenantSalesProcessService(missingProvider(),
                provider(salesStageMapper), missingProvider(), missingProvider());
        TenantReportCenterService service = new TenantReportCenterService(
                new TenantReportMetricService(null, null), new TenantReportFilterService());
        service.setOpportunityMapperProvider(provider(opportunityMapper));
        service.setForecastCalculationServiceProvider(provider(new TenantOpportunityForecastCalculationService(
                provider(salesProcessService))));

        Map<String, Object> report = service.queryReport(88L, 20L, "member", "sales", map(
                "sortField", "amountCent", "sortDirection", "desc"));

        assertEquals("sales", report.get("reportType"));
        assertEquals("amountCent", report.get("sortField"));
        assertEquals("desc", report.get("sortDirection"));
        assertEquals(20L, ((Map<String, Object>) report.get("filters")).get("ownerUserId"));
        assertEquals(Arrays.asList("sales_funnel_conversion"), metricCodes((List<Map<String, Object>>) report.get("metricCards")));
        assertEquals(2, ((Map<String, Object>) ((List<Map<String, Object>>) report.get("metricCards")).get(0)).get("count"));
        assertEquals(300000L, ((Map<String, Object>) ((List<Map<String, Object>>) report.get("metricCards")).get(0)).get("amountCent"));
        assertEquals(180000L, ((Map<String, Object>) ((List<Map<String, Object>>) report.get("metricCards")).get(0)).get("forecastAmountCent"));
        assertEquals(2, ((List<Map<String, Object>>) report.get("distributionRows")).size());
        assertEquals(20000L, ((List<Map<String, Object>>) report.get("distributionRows")).get(0).get("forecastAmountCent"));
        assertEquals(2, ((List<Map<String, Object>>) report.get("detailRows")).size());
        Map<String, Object> firstDetail = ((List<Map<String, Object>>) report.get("detailRows")).get(0);
        assertEquals("sales_funnel", firstDetail.get("detailType"));
        assertEquals("opportunity", firstDetail.get("objectType"));
        assertEquals(901L, firstDetail.get("objectId"));
        assertEquals(20, firstDetail.get("winProbability"));
        assertEquals(20000L, firstDetail.get("forecastAmountCent"));
        assertEquals("/tenant/crm/opportunities", firstDetail.get("path"));
        assertEquals("crm.metrics.amount.view", firstDetail.get("amountPermissionCode"));
    }

    /**
     * 验证非法报表类型和排序字段会在服务端拒绝，避免前端传入任意字段参与查询。
     */
    @Test
    void shouldRejectUnknownReportTypeAndUnsafeSortField() {
        TenantReportCenterService service = new TenantReportCenterService(
                new TenantReportMetricService(null, null), new TenantReportFilterService());

        assertThrows(IllegalArgumentException.class,
                () -> service.queryReport(88L, 10L, "admin", "unknown", map()));
        assertThrows(IllegalArgumentException.class,
                () -> service.queryReport(88L, 10L, "admin", "sales", map("sortField", "amount_cent desc")));
    }

    /**
     * 验证报表中心其他核心报表类型按当前用户范围返回可断言的经营指标。
     */
    @Test
    @SuppressWarnings("unchecked")
    void shouldBuildCustomerContractTicketAndVisitReports() {
        TenantReportCenterService service = reportCenterWithAllMappers();

        Map<String, Object> customerReport = service.queryReport(88L, 20L, "member", "customer_success", map());
        List<Map<String, Object>> customerCards = (List<Map<String, Object>>) customerReport.get("metricCards");
        assertEquals(2, customerCards.get(0).get("count"));
        assertEquals(1, customerCards.get(0).get("riskCount"));
        assertEquals(1, customerCards.get(1).get("riskCount"));

        Map<String, Object> contractReport = service.queryReport(88L, 20L, "member", "contract", map());
        Map<String, Object> contractCard = ((List<Map<String, Object>>) contractReport.get("metricCards")).get(0);
        assertEquals(2, contractCard.get("count"));
        assertEquals(300000L, contractCard.get("amountCent"));
        Map<String, Object> contractDetail = ((List<Map<String, Object>>) contractReport.get("detailRows")).get(0);
        assertEquals(2, ((List<Map<String, Object>>) contractReport.get("detailRows")).size());
        assertEquals("contract_receivable", contractDetail.get("detailType"));
        assertEquals("contract", contractDetail.get("objectType"));
        assertEquals("/tenant/crm/customers", contractDetail.get("path"));
        assertEquals("crm.metrics.amount.view", contractDetail.get("amountPermissionCode"));
        List<Map<String, Object>> contractDistribution = (List<Map<String, Object>>) contractReport.get("distributionRows");
        assertEquals(2, contractDistribution.size());
        assertEquals(100000L, contractDistribution.get(0).get("amountCent"));
        assertEquals(200000L, contractDistribution.get(1).get("amountCent"));

        Map<String, Object> ticketReport = service.queryReport(88L, 20L, "member", "ticket", map());
        Map<String, Object> ticketCard = ((List<Map<String, Object>>) ticketReport.get("metricCards")).get(0);
        assertEquals(2, ticketCard.get("count"));
        assertEquals(1, ticketCard.get("slaMetCount"));
        assertEquals(50, ticketCard.get("ratePercent"));
        Map<String, Object> ticketDetail = ((List<Map<String, Object>>) ticketReport.get("detailRows")).get(0);
        assertEquals("ticket_sla", ticketDetail.get("detailType"));
        assertEquals("ticket", ticketDetail.get("objectType"));

        Map<String, Object> visitReport = service.queryReport(88L, 20L, "member", "visit", map());
        List<Map<String, Object>> visitCards = (List<Map<String, Object>>) visitReport.get("metricCards");
        assertEquals(2, visitCards.get(0).get("plannedCount"));
        assertEquals(1, visitCards.get(0).get("checkedInCustomerCount"));
        assertEquals(50, visitCards.get(0).get("ratePercent"));
        assertEquals(2, visitCards.get(1).get("taskCount"));
        assertEquals(1, visitCards.get(1).get("completedCount"));
        assertEquals(50, visitCards.get(1).get("ratePercent"));
        Map<String, Object> visitDetail = ((List<Map<String, Object>>) visitReport.get("detailRows")).get(0);
        assertEquals("visit_coverage", visitDetail.get("detailType"));
        assertEquals("visit", visitDetail.get("objectType"));
        assertEquals("/tenant/crm/customers", visitDetail.get("path"));
    }

    /**
     * 验证销售过程报表统一输出阶段停留、活动完成、线索响应、报价通过和续约推进指标。
     */
    @Test
    @SuppressWarnings("unchecked")
    void shouldBuildSalesProcessMetricsWithScopedRows() {
        TenantReportCenterService service = reportCenterWithAllMappers();
        service.setOpportunityMapperProvider(provider(opportunityMapperForProcess()));
        service.setOpportunityStageHistoryMapperProvider(provider(opportunityStageHistoryMapper()));
        service.setCrmActivityMapperProvider(provider(crmActivityMapper()));
        service.setLeadMapperProvider(provider(leadMapper()));
        service.setQuoteMapperProvider(provider(quoteMapper()));

        Map<String, Object> report = service.queryReport(88L, 20L, "member", "sales_process", map());
        List<Map<String, Object>> cards = (List<Map<String, Object>>) report.get("metricCards");

        assertEquals(Arrays.asList("stage_stay_duration", "activity_completion_rate",
                "lead_response_duration", "quote_approval_rate", "renewal_progress_rate"), metricCodes(cards));
        assertEquals(4L, cards.get(0).get("avgStayDays"));
        assertEquals(50, cards.get(1).get("ratePercent"));
        assertEquals(60L, cards.get(2).get("avgResponseMinutes"));
        assertEquals(50, cards.get(3).get("ratePercent"));
        assertEquals(50, cards.get(4).get("ratePercent"));

        List<Map<String, Object>> distributions = (List<Map<String, Object>>) report.get("distributionRows");
        assertEquals("proposal", distributions.get(0).get("stage"));
        assertEquals(6L, distributions.get(0).get("avgStayDays"));
        List<Map<String, Object>> details = (List<Map<String, Object>>) report.get("detailRows");
        assertEquals(10, details.size());
        assertEquals("stage_stay", details.get(0).get("detailType"));
        assertEquals("sales_process", details.get(0).get("objectType"));
        assertEquals(6L, details.get(0).get("stayDays"));
        assertEquals("activity_completion", firstDetail(details, "activity_completion").get("detailType"));
        assertEquals("lead_response", firstDetail(details, "lead_response").get("detailType"));
        assertEquals("quote_approval", firstDetail(details, "quote_approval").get("detailType"));
        assertEquals("renewal_progress", firstDetail(details, "renewal_progress").get("detailType"));
    }

    /**
     * 验证销售过程指标钻取复用统一明细接口，按 detailType 上下文过滤且不返回其他过程指标。
     */
    @Test
    @SuppressWarnings("unchecked")
    void shouldDrillSalesProcessMetricByDetailType() {
        TenantReportCenterService service = reportCenterWithAllMappers();
        service.setOpportunityMapperProvider(provider(opportunityMapperForProcess()));
        service.setOpportunityStageHistoryMapperProvider(provider(opportunityStageHistoryMapper()));
        service.setCrmActivityMapperProvider(provider(crmActivityMapper()));
        service.setLeadMapperProvider(provider(leadMapper()));
        service.setQuoteMapperProvider(provider(quoteMapper()));

        Map<String, Object> result = service.drillDetail(88L, 20L, "member", "sales_process", map(
                "metricCode", "lead_response_duration",
                "objectType", "sales_process",
                "detailType", "lead_response"));

        assertEquals("sales_process", result.get("reportType"));
        assertEquals("lead_response_duration", result.get("metricCode"));
        assertEquals(1, result.get("total"));
        List<Map<String, Object>> rows = (List<Map<String, Object>>) result.get("rows");
        assertEquals("lead_response", rows.get(0).get("detailType"));
        assertEquals(60L, rows.get(0).get("responseMinutes"));
    }

    /**
     * 验证报表中心筛选维度会进入后端聚合，不能只停留在返回给前端的筛选摘要里。
     */
    @Test
    @SuppressWarnings("unchecked")
    void shouldApplyReportSpecificFiltersWhenAggregating() {
        TenantReportCenterService service = reportCenterWithAllMappers();
        service.setOpportunityMapperProvider(provider(opportunityMapperForSales()));

        Map<String, Object> salesReport = service.queryReport(88L, 20L, "member", "sales",
                map("opportunityStage", "proposal"));
        Map<String, Object> salesCard = ((List<Map<String, Object>>) salesReport.get("metricCards")).get(0);
        assertEquals(1, salesCard.get("count"));
        assertEquals(200000L, salesCard.get("amountCent"));

        Map<String, Object> customerReport = service.queryReport(88L, 20L, "member", "customer_success",
                map("healthLevel", "risk"));
        assertEquals(1, ((List<Map<String, Object>>) customerReport.get("metricCards")).get(0).get("count"));

        Map<String, Object> contractReport = service.queryReport(88L, 20L, "member", "contract",
                map("contractStatus", "active"));
        Map<String, Object> contractCard = ((List<Map<String, Object>>) contractReport.get("metricCards")).get(0);
        assertEquals(1, contractCard.get("count"));
        assertEquals(100000L, contractCard.get("amountCent"));
        List<Map<String, Object>> contractDistribution = (List<Map<String, Object>>) contractReport.get("distributionRows");
        assertEquals(1, contractDistribution.size());
        assertEquals("active", contractDistribution.get(0).get("contractStatus"));
        assertEquals(100000L, contractDistribution.get(0).get("amountCent"));
        assertEquals(1, ((List<Map<String, Object>>) contractReport.get("detailRows")).size());

        Map<String, Object> ticketReport = service.queryReport(88L, 20L, "member", "ticket",
                map("ticketStatus", "open"));
        Map<String, Object> ticketCard = ((List<Map<String, Object>>) ticketReport.get("metricCards")).get(0);
        assertEquals(1, ticketCard.get("count"));
        assertEquals(0, ticketCard.get("slaMetCount"));

        Map<String, Object> visitReport = service.queryReport(88L, 20L, "member", "visit",
                map("visitStatus", "checked_in", "followStatus", "completed"));
        List<Map<String, Object>> visitCards = (List<Map<String, Object>>) visitReport.get("metricCards");
        assertEquals(1, visitCards.get(0).get("plannedCount"));
        assertEquals(1, visitCards.get(0).get("checkedInCustomerCount"));
        assertEquals(1, visitCards.get(1).get("taskCount"));
        assertEquals(1, visitCards.get(1).get("completedCount"));
    }

    /**
     * 验证统一钻取明细保留指标、筛选、维度上下文和分页，并在无金额权限时脱敏金额字段。
     */
    @Test
    @SuppressWarnings("unchecked")
    void shouldBuildUnifiedDrillDetailWithContextPaginationAndAmountPermissionMarker() {
        RbacPermissionService permissionService = mock(RbacPermissionService.class);
        when(permissionService.permissionCodes("tenant", "member")).thenReturn(Arrays.asList("crm.report.view"));
        OpportunityMapper opportunityMapper = mock(OpportunityMapper.class);
        when(opportunityMapper.selectList(any(QueryWrapper.class))).thenReturn(Arrays.asList(
                new Opportunity(901L, 88L, 501L, "方案商机一", 20L, 100000, "proposal", LocalDate.now(), null),
                new Opportunity(902L, 88L, 502L, "方案商机二", 20L, 200000, "proposal", LocalDate.now(), null),
                new Opportunity(903L, 88L, 503L, "需求商机", 20L, 300000, "qualified", LocalDate.now(), null),
                new Opportunity(904L, 88L, 504L, "他人方案", 21L, 400000, "proposal", LocalDate.now(), null)
        ));
        TenantReportCenterService service = new TenantReportCenterService(
                new TenantReportMetricService(null, null), new TenantReportFilterService());
        service.setOpportunityMapperProvider(provider(opportunityMapper));
        service.setRbacPermissionService(permissionService);

        Map<String, Object> result = service.drillDetail(88L, 20L, "member", "sales", map(
                "metricCode", "sales_funnel_conversion",
                "dimensionKey", "stage",
                "dimensionValue", "proposal",
                "rowDimension", "stage",
                "rowValue", "proposal",
                "page", "1",
                "pageSize", "1"));

        assertEquals("sales", result.get("reportType"));
        assertEquals("sales_funnel_conversion", result.get("metricCode"));
        assertEquals("crm.metrics.amount.view", result.get("amountPermissionCode"));
        assertEquals(false, result.get("amountVisible"));
        assertEquals(1, result.get("page"));
        assertEquals(1, result.get("pageSize"));
        assertEquals(2, result.get("total"));
        assertEquals(20L, ((Map<String, Object>) result.get("filterConfig")).get("ownerUserId"));
        Map<String, Object> dimensionContext = (Map<String, Object>) result.get("dimensionContext");
        assertEquals("stage", dimensionContext.get("dimensionKey"));
        assertEquals("proposal", dimensionContext.get("dimensionValue"));
        assertEquals("stage", dimensionContext.get("rowDimension"));
        assertEquals("proposal", dimensionContext.get("rowValue"));
        List<Map<String, Object>> rows = (List<Map<String, Object>>) result.get("rows");
        assertEquals(1, rows.size());
        assertEquals(901L, rows.get(0).get("objectId"));
        assertEquals("proposal", rows.get(0).get("stage"));
        assertEquals(true, rows.get(0).get("amountMasked"));
        assertEquals("需金额权限", rows.get(0).get("amountText"));
        assertEquals(null, rows.get(0).get("amountCent"));
    }

    /**
     * 验证历史租户管理员角色钻取金额明细时仍可查看金额，不被成员级脱敏规则误伤。
     */
    @Test
    @SuppressWarnings("unchecked")
    void shouldKeepAmountVisibleForTenantAdminDrillDetail() {
        RbacPermissionService permissionService = mock(RbacPermissionService.class);
        when(permissionService.permissionCodes("tenant", "tenant_admin")).thenReturn(Arrays.asList("crm.manage"));
        TenantReportCenterService service = new TenantReportCenterService(
                new TenantReportMetricService(null, null), new TenantReportFilterService());
        service.setOpportunityMapperProvider(provider(opportunityMapperForSales()));
        service.setRbacPermissionService(permissionService);

        Map<String, Object> result = service.drillDetail(88L, 10L, "tenant_admin", "sales", map(
                "metricCode", "sales_funnel_conversion",
                "dimensionKey", "stage",
                "dimensionValue", "proposal"));

        assertEquals(true, result.get("amountVisible"));
        List<Map<String, Object>> rows = (List<Map<String, Object>>) result.get("rows");
        assertEquals(2, rows.size());
        assertEquals(false, rows.get(0).get("amountMasked"));
        assertEquals(200000L, rows.get(0).get("amountCent"));
    }

    /**
     * 验证钻取维度和分页上限继续由服务端控制，避免非法字段或大页查询绕过报表安全边界。
     */
    @Test
    @SuppressWarnings("unchecked")
    void shouldRejectUnsafeDrillDimensionAndClampPageSize() {
        TenantReportCenterService service = new TenantReportCenterService(
                new TenantReportMetricService(null, null), new TenantReportFilterService());
        service.setOpportunityMapperProvider(provider(opportunityMapperForSales()));

        assertThrows(IllegalArgumentException.class, () -> service.drillDetail(88L, 10L, "tenant_admin",
                "sales", map("metricCode", "sales_funnel_conversion",
                        "dimensionKey", "amount_cent desc", "dimensionValue", "proposal")));

        Map<String, Object> result = service.drillDetail(88L, 10L, "tenant_admin", "sales", map(
                "metricCode", "sales_funnel_conversion",
                "page", "-9",
                "pageSize", "9999"));

        assertEquals(1, result.get("page"));
        assertEquals(200, result.get("pageSize"));
        assertEquals(3, result.get("total"));
        assertEquals(3, ((List<Map<String, Object>>) result.get("rows")).size());
    }

    private List<String> metricCodes(List<Map<String, Object>> metrics) {
        java.util.List<String> codes = new java.util.ArrayList<>();
        for (Map<String, Object> metric : metrics) {
            codes.add(String.valueOf(metric.get("metricCode")));
        }
        return codes;
    }

    private Map<String, Object> firstDetail(List<Map<String, Object>> rows, String detailType) {
        for (Map<String, Object> row : rows) {
            if (detailType.equals(row.get("detailType"))) {
                return row;
            }
        }
        throw new AssertionError("未找到明细类型：" + detailType);
    }

    private Map<String, Object> map(Object... values) {
        Map<String, Object> data = new java.util.LinkedHashMap<>();
        for (int i = 0; i < values.length; i += 2) {
            data.put(String.valueOf(values[i]), values[i + 1]);
        }
        return data;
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

    private TenantReportCenterService reportCenterWithAllMappers() {
        TenantReportCenterService service = new TenantReportCenterService(
                new TenantReportMetricService(null, null), new TenantReportFilterService());
        service.setCustomerMapperProvider(provider(customerMapper()));
        service.setContractMapperProvider(provider(contractMapper()));
        service.setTicketMapperProvider(provider(ticketMapper()));
        service.setVisitPlanMapperProvider(provider(visitPlanMapper()));
        service.setVisitCheckinMapperProvider(provider(visitCheckinMapper()));
        service.setFollowTaskMapperProvider(provider(followTaskMapper()));
        return service;
    }

    private OpportunityMapper opportunityMapperForSales() {
        OpportunityMapper opportunityMapper = mock(OpportunityMapper.class);
        when(opportunityMapper.selectList(any(QueryWrapper.class))).thenReturn(Arrays.asList(
                new Opportunity(901L, 88L, 501L, "需求商机", 20L, 100000, "qualified", LocalDate.now(), null),
                new Opportunity(902L, 88L, 502L, "方案商机", 20L, 200000, "proposal", LocalDate.now(), null),
                new Opportunity(903L, 88L, 503L, "他人商机", 21L, 300000, "proposal", LocalDate.now(), null)
        ));
        return opportunityMapper;
    }

    private OpportunityMapper opportunityMapperForProcess() {
        OpportunityMapper opportunityMapper = mock(OpportunityMapper.class);
        Opportunity proposal = new Opportunity(1101L, 88L, 601L, "过程方案商机", 20L,
                100000, "proposal", LocalDate.now(), null);
        Opportunity renewalMoved = new Opportunity(1102L, 88L, 602L, "续约推进商机", 20L,
                200000, "contract", LocalDate.now(), null);
        renewalMoved.markRenewalSource(701L, 602L, "临期合同缺少续约商机");
        Opportunity renewalPending = new Opportunity(1103L, 88L, 603L, "续约待推进商机", 20L,
                300000, "renewal_check", LocalDate.now(), null);
        renewalPending.markRenewalSource(702L, 603L, "临期合同缺少续约商机");
        Opportunity otherOwner = new Opportunity(1104L, 88L, 604L, "他人过程商机", 21L,
                400000, "proposal", LocalDate.now(), null);
        when(opportunityMapper.selectList(any(QueryWrapper.class))).thenReturn(Arrays.asList(
                proposal, renewalMoved, renewalPending, otherOwner
        ));
        return opportunityMapper;
    }

    private OpportunityStageHistoryMapper opportunityStageHistoryMapper() {
        OpportunityStageHistoryMapper mapper = mock(OpportunityStageHistoryMapper.class);
        OpportunityStageHistory proposal = history(1L, 88L, 601L, 1101L, "qualified", "proposal",
                LocalDateTime.now().minusDays(6));
        OpportunityStageHistory renewalMoved = history(2L, 88L, 602L, 1102L, "renewal_check", "contract",
                LocalDateTime.now().minusDays(2));
        OpportunityStageHistory renewalPending = history(3L, 88L, 603L, 1103L, "qualified", "renewal_check",
                LocalDateTime.now().minusDays(4));
        OpportunityStageHistory otherOwner = history(4L, 88L, 604L, 1104L, "qualified", "proposal",
                LocalDateTime.now().minusDays(9));
        when(mapper.selectList(any(QueryWrapper.class))).thenReturn(Arrays.asList(
                proposal, renewalMoved, renewalPending, otherOwner
        ));
        return mapper;
    }

    private CrmActivityMapper crmActivityMapper() {
        CrmActivityMapper mapper = mock(CrmActivityMapper.class);
        when(mapper.selectList(any(QueryWrapper.class))).thenReturn(Arrays.asList(
                activity(1201L, 20L, "完成活动", "completed"),
                activity(1202L, 20L, "待办活动", "pending"),
                activity(1203L, 21L, "他人活动", "completed")
        ));
        return mapper;
    }

    private LeadMapper leadMapper() {
        LeadMapper mapper = mock(LeadMapper.class);
        Lead responded = new Lead(1301L, 88L, "已响应线索", "官网", 20L);
        ReflectionTestUtils.setField(responded, "createdAt", LocalDateTime.now().minusHours(2));
        responded.updateCampaignNurture(null, null, "nurturing", 30, null,
                LocalDateTime.now().minusHours(1), null);
        Lead pending = new Lead(1302L, 88L, "未响应线索", "官网", 20L);
        Lead otherOwner = new Lead(1303L, 88L, "他人线索", "官网", 21L);
        otherOwner.updateCampaignNurture(null, null, "nurturing", 30, null,
                LocalDateTime.now().minusMinutes(10), null);
        when(mapper.selectList(any(QueryWrapper.class))).thenReturn(Arrays.asList(responded, pending, otherOwner));
        return mapper;
    }

    private QuoteMapper quoteMapper() {
        QuoteMapper mapper = mock(QuoteMapper.class);
        when(mapper.selectList(any(QueryWrapper.class))).thenReturn(Arrays.asList(
                new Quote(1401L, 88L, 1101L, "Q-1", "已通过报价", "confirmed", 100000L, 20L),
                new Quote(1402L, 88L, 1101L, "Q-2", "待提交报价", "draft", 100000L, 20L),
                new Quote(1403L, 88L, 1104L, "Q-3", "他人报价", "confirmed", 100000L, 21L)
        ));
        return mapper;
    }

    private OpportunityStageHistory history(Long id, Long tenantId, Long customerId, Long opportunityId,
                                            String fromStage, String toStage, LocalDateTime changedAt) {
        OpportunityStageHistory history = new OpportunityStageHistory(id, tenantId, customerId, opportunityId,
                fromStage, toStage, 20L);
        ReflectionTestUtils.setField(history, "changedAt", changedAt);
        return history;
    }

    private CrmActivity activity(Long id, Long ownerUserId, String title, String status) {
        return new CrmActivity(id, 88L, "follow_up", "phone", title,
                "过程指标测试活动", null, "customer", 501L, 501L, null, null,
                ownerUserId, ownerUserId, LocalDateTime.now().minusDays(1), LocalDateTime.now(),
                status, "normal", "manual", id, "activity:" + id, ownerUserId, ownerUserId);
    }

    private CustomerMapper customerMapper() {
        CustomerMapper mapper = mock(CustomerMapper.class);
        Customer healthy = customer(501L, 20L, "healthy");
        Customer risk = customer(502L, 20L, "risk");
        Customer otherOwner = customer(503L, 21L, "risk");
        when(mapper.selectList(any(QueryWrapper.class))).thenReturn(Arrays.asList(healthy, risk, otherOwner));
        return mapper;
    }

    private Customer customer(Long id, Long ownerUserId, String healthStatus) {
        Customer customer = new Customer(id, 88L, "测试客户" + id, ownerUserId, null, "联系人");
        customer.updateProfile(null, null, null, "enterprise", null, null, null, healthStatus);
        return customer;
    }

    private ContractMapper contractMapper() {
        ContractMapper mapper = mock(ContractMapper.class);
        when(mapper.selectList(any(QueryWrapper.class))).thenReturn(Arrays.asList(
                new Contract(701L, 88L, 501L, null, null, "C-1", "合同1", 100000L,
                        LocalDate.now(), LocalDate.now(), LocalDate.now().plusMonths(1), "active", 20L),
                new Contract(702L, 88L, 502L, null, null, "C-2", "合同2", 200000L,
                        LocalDate.now(), LocalDate.now(), LocalDate.now().plusMonths(2), "pending", 20L),
                new Contract(703L, 88L, 503L, null, null, "C-3", "合同3", 300000L,
                        LocalDate.now(), LocalDate.now(), LocalDate.now().plusMonths(2), "active", 21L)
        ));
        return mapper;
    }

    private TicketMapper ticketMapper() {
        TicketMapper mapper = mock(TicketMapper.class);
        when(mapper.selectList(any(QueryWrapper.class))).thenReturn(Arrays.asList(
                new Ticket(801L, 88L, 501L, null, "已解决工单", "bug", "high", "closed", 20L,
                        LocalDateTime.now().minusDays(1), "manual", 20L),
                new Ticket(802L, 88L, 502L, null, "逾期工单", "bug", "high", "open", 20L,
                        LocalDateTime.now().minusDays(1), "manual", 20L),
                new Ticket(803L, 88L, 503L, null, "他人工单", "bug", "high", "open", 21L,
                        LocalDateTime.now().minusDays(1), "manual", 21L)
        ));
        return mapper;
    }

    private VisitPlanMapper visitPlanMapper() {
        VisitPlanMapper mapper = mock(VisitPlanMapper.class);
        when(mapper.selectList(any(QueryWrapper.class))).thenReturn(Arrays.asList(
                new VisitPlan(901L, 88L, 501L, null, 20L, LocalDateTime.now(), "巡访", "checked_in", 20L),
                new VisitPlan(902L, 88L, 502L, null, 20L, LocalDateTime.now(), "巡访", "planned", 20L),
                new VisitPlan(903L, 88L, 503L, null, 21L, LocalDateTime.now(), "巡访", "checked_in", 21L)
        ));
        return mapper;
    }

    private VisitCheckinMapper visitCheckinMapper() {
        VisitCheckinMapper mapper = mock(VisitCheckinMapper.class);
        when(mapper.selectList(any(QueryWrapper.class))).thenReturn(Arrays.asList(
                new VisitCheckin(911L, 88L, 901L, 501L, 20L, "门店", null, null, null, null, LocalDateTime.now()),
                new VisitCheckin(912L, 88L, 903L, 503L, 21L, "门店", null, null, null, null, LocalDateTime.now())
        ));
        return mapper;
    }

    private FollowTaskMapper followTaskMapper() {
        FollowTaskMapper mapper = mock(FollowTaskMapper.class);
        FollowTask completed = new FollowTask(1001L, 88L, 20L, "customer", 501L, "完成跟进", "", LocalDateTime.now());
        completed.complete(LocalDateTime.now());
        FollowTask pending = new FollowTask(1002L, 88L, 20L, "customer", 502L, "待跟进", "", LocalDateTime.now());
        FollowTask otherOwner = new FollowTask(1003L, 88L, 21L, "customer", 503L, "他人跟进", "", LocalDateTime.now());
        otherOwner.complete(LocalDateTime.now());
        when(mapper.selectList(any(QueryWrapper.class))).thenReturn(Arrays.asList(completed, pending, otherOwner));
        return mapper;
    }
}
