package com.aicode.saas;

import com.aicode.saas.module.crm.mapper.CustomerMapper;
import com.aicode.saas.module.crm.mapper.OpportunityMapper;
import com.aicode.saas.module.crm.model.Customer;
import com.aicode.saas.module.crm.model.Opportunity;
import com.aicode.saas.service.TenantPivotReportService;
import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.ObjectProvider;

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
 * 租户交叉分析服务测试，验证矩阵统计和字段白名单边界。
 */
class TenantPivotReportServiceTest {

    /**
     * 验证客户来源和生命周期可生成矩阵、行列合计和总计。
     */
    @Test
    @SuppressWarnings("unchecked")
    void shouldBuildCustomerSourceLifecyclePivot() {
        CustomerMapper customerMapper = mock(CustomerMapper.class);
        when(customerMapper.selectList(any(QueryWrapper.class))).thenReturn(Arrays.asList(
                customer(1L, 88L, "官网", "active"),
                customer(2L, 88L, "官网", "won"),
                customer(3L, 88L, "转介绍", "active"),
                customer(4L, 99L, "外部", "active")
        ));
        TenantPivotReportService service = new TenantPivotReportService(provider(customerMapper), missingProvider());

        Map<String, Object> pivot = service.pivot(88L, map(
                "objectType", "customer", "rowDimension", "source", "columnDimension", "lifecycleStage"));

        assertEquals(3, pivot.get("grandTotal"));
        assertEquals(2, ((Map<?, ?>) pivot.get("rowTotals")).get("官网"));
        assertEquals(2, ((Map<?, ?>) pivot.get("columnTotals")).get("active"));
    }

    /**
     * 验证交叉分析拒绝未在白名单中的字段，避免任意 SQL 字段进入统计。
     */
    @Test
    void shouldRejectUnsafePivotDimension() {
        TenantPivotReportService service = new TenantPivotReportService(missingProvider(), missingProvider());

        assertThrows(IllegalArgumentException.class, () -> service.pivot(88L, map(
                "objectType", "customer", "rowDimension", "name from user", "columnDimension", "source")));
    }

    /**
     * 验证商机交叉分析支持金额汇总、筛选、排序和明细钻取上下文。
     */
    @Test
    @SuppressWarnings("unchecked")
    void shouldBuildOpportunityAmountPivotWithFilterSortAndDrillContext() {
        OpportunityMapper opportunityMapper = mock(OpportunityMapper.class);
        Opportunity proposalA = opportunity(1L, 88L, 10L, 30000, "proposal", "open", "default");
        Opportunity proposalB = opportunity(2L, 88L, 10L, 20000, "proposal", "open", "default");
        Opportunity qualified = opportunity(3L, 88L, 20L, 10000, "qualified", "open", "default");
        Opportunity otherTenant = opportunity(4L, 99L, 10L, 99900, "proposal", "open", "default");
        when(opportunityMapper.selectList(any(QueryWrapper.class))).thenReturn(Arrays.asList(
                proposalA, proposalB, qualified, otherTenant
        ));
        TenantPivotReportService service = new TenantPivotReportService(missingProvider(), provider(opportunityMapper));

        Map<String, Object> pivot = service.pivot(88L, 10L, "member", map(
                "objectType", "opportunity",
                "rowDimension", "stage",
                "columnDimension", "status",
                "metricType", "sumAmount",
                "ownerUserId", 20L,
                "sortBy", "rowTotal",
                "sortDirection", "desc"));

        assertEquals("sumAmount", pivot.get("metricType"));
        assertEquals("金额汇总", pivot.get("metricLabel"));
        assertEquals(50000L, pivot.get("grandTotal"));
        assertEquals(Arrays.asList("proposal"), pivot.get("rows"));
        assertEquals(50000L, ((Map<?, ?>) pivot.get("rowTotals")).get("proposal"));
        List<Map<String, Object>> cells = (List<Map<String, Object>>) pivot.get("cells");
        assertEquals(1, cells.size());
        assertEquals(50000L, cells.get(0).get("value"));
        assertEquals(2, cells.get(0).get("recordCount"));
        assertEquals("opportunity", ((Map<?, ?>) cells.get(0).get("detailContext")).get("objectType"));
        assertEquals("proposal", ((Map<?, ?>) cells.get(0).get("detailContext")).get("stage"));
        assertEquals("open", ((Map<?, ?>) cells.get(0).get("detailContext")).get("status"));
    }

    /**
     * 验证交叉分析拒绝不在白名单内的指标和排序字段，避免前端传入任意计算口径。
     */
    @Test
    void shouldRejectUnsafeMetricAndSortForPivot() {
        TenantPivotReportService service = new TenantPivotReportService(missingProvider(), missingProvider());

        assertThrows(IllegalArgumentException.class, () -> service.pivot(88L, map(
                "objectType", "opportunity", "rowDimension", "stage", "columnDimension", "status",
                "metricType", "amountCent from crm_opportunity")));
        assertThrows(IllegalArgumentException.class, () -> service.pivot(88L, map(
                "objectType", "opportunity", "rowDimension", "stage", "columnDimension", "status",
                "sortBy", "updated_at desc")));
    }

    /**
     * 验证平均金额指标按单元格记录数计算，并保留原始记录数用于前端钻取。
     */
    @Test
    @SuppressWarnings("unchecked")
    void shouldBuildAverageAmountPivot() {
        OpportunityMapper opportunityMapper = mock(OpportunityMapper.class);
        when(opportunityMapper.selectList(any(QueryWrapper.class))).thenReturn(Arrays.asList(
                opportunity(1L, 88L, 10L, 30000, "proposal", "open", "default"),
                opportunity(2L, 88L, 10L, 10000, "proposal", "open", "default")
        ));
        TenantPivotReportService service = new TenantPivotReportService(missingProvider(), provider(opportunityMapper));

        Map<String, Object> pivot = service.pivot(88L, 10L, "tenant_admin", map(
                "objectType", "opportunity",
                "rowDimension", "stage",
                "columnDimension", "status",
                "metricType", "avgAmount"));

        List<Map<String, Object>> cells = (List<Map<String, Object>>) pivot.get("cells");
        assertEquals(20000L, cells.get(0).get("value"));
        assertEquals(2, cells.get(0).get("recordCount"));
        assertEquals(40000L, pivot.get("grandAmountCent"));
    }

    private Customer customer(Long id, Long tenantId, String source, String lifecycleStage) {
        Customer customer = new Customer(id, tenantId, "客户" + id, 10L, null, "联系人");
        customer.updateProfile("软件", "华东", "100人", "enterprise", lifecycleStage, source,
                LocalDateTime.now(), "healthy");
        return customer;
    }

    private Opportunity opportunity(Long id, Long tenantId, Long ownerUserId, Integer amountCent,
                                    String stage, String status, String pipelineCode) {
        Opportunity opportunity = new Opportunity(id, tenantId, 900L + id, "商机" + id,
                ownerUserId, amountCent, stage, java.time.LocalDate.now(), LocalDateTime.now());
        opportunity.changeStage(stage, status);
        opportunity.usePipeline(pipelineCode);
        return opportunity;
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
}
