package com.aicode.saas;

import com.aicode.saas.module.crm.mapper.ContractMapper;
import com.aicode.saas.module.crm.mapper.CustomerAttachmentMapper;
import com.aicode.saas.module.crm.mapper.CustomerMapper;
import com.aicode.saas.module.crm.mapper.FollowTaskMapper;
import com.aicode.saas.module.crm.mapper.OpportunityMapper;
import com.aicode.saas.module.crm.mapper.TicketMapper;
import com.aicode.saas.module.crm.mapper.VisitCheckinMapper;
import com.aicode.saas.module.crm.mapper.VisitPlanMapper;
import com.aicode.saas.module.crm.model.Contract;
import com.aicode.saas.module.crm.model.Customer;
import com.aicode.saas.module.crm.model.CustomerAttachment;
import com.aicode.saas.module.crm.model.FollowTask;
import com.aicode.saas.module.crm.model.Opportunity;
import com.aicode.saas.module.crm.model.Ticket;
import com.aicode.saas.module.crm.model.VisitCheckin;
import com.aicode.saas.module.crm.model.VisitPlan;
import com.aicode.saas.service.TenantCustomerHealthService;
import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.ObjectProvider;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.Arrays;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

/**
 * 客户健康度服务测试，验证客户经营聚合、健康评分和续约风险识别的租户边界。
 */
class TenantCustomerHealthServiceTest {

    /**
     * 验证客户健康聚合汇总当前可见客户的合同、商机、工单、拜访、任务和附件元数据。
     */
    @Test
    @SuppressWarnings("unchecked")
    void shouldAggregateCustomerHealthBaseDataWithinVisibleScope() {
        CustomerMapper customerMapper = mock(CustomerMapper.class);
        ContractMapper contractMapper = mock(ContractMapper.class);
        OpportunityMapper opportunityMapper = mock(OpportunityMapper.class);
        TicketMapper ticketMapper = mock(TicketMapper.class);
        VisitPlanMapper visitPlanMapper = mock(VisitPlanMapper.class);
        VisitCheckinMapper visitCheckinMapper = mock(VisitCheckinMapper.class);
        FollowTaskMapper followTaskMapper = mock(FollowTaskMapper.class);
        CustomerAttachmentMapper attachmentMapper = mock(CustomerAttachmentMapper.class);
        when(customerMapper.selectPage(any(Page.class), any(QueryWrapper.class))).thenAnswer(invocation -> {
            Page<Customer> page = invocation.getArgument(0);
            page.setRecords(Arrays.asList(
                    customer(501L, 88L, 10L, "未来科技", "active"),
                    customer(502L, 88L, 11L, "外部负责人", "active"),
                    customer(503L, 99L, 10L, "外部租户", "active")
            ));
            page.setTotal(3);
            return page;
        });
        when(contractMapper.selectList(any(QueryWrapper.class))).thenReturn(Arrays.asList(
                contract(701L, 88L, 501L, 200000L, LocalDate.now().plusDays(20), "active"),
                contract(702L, 99L, 501L, 900000L, LocalDate.now().plusDays(20), "active")
        ));
        when(opportunityMapper.selectList(any(QueryWrapper.class))).thenReturn(Arrays.asList(
                opportunity(801L, 88L, 501L, 10L, "renewal", "open", 180000, LocalDate.now().plusDays(18)),
                opportunity(802L, 88L, 502L, 11L, "proposal", "open", 120000, LocalDate.now().plusDays(18))
        ));
        when(ticketMapper.selectList(any(QueryWrapper.class))).thenReturn(Arrays.asList(
                ticket(901L, 88L, 501L, 10L, "high", "open"),
                ticket(902L, 88L, 501L, 10L, "normal", "closed")
        ));
        when(visitPlanMapper.selectList(any(QueryWrapper.class))).thenReturn(Arrays.asList(
                visitPlan(601L, 88L, 501L, 10L, LocalDateTime.now().minusDays(5), "completed")
        ));
        when(visitCheckinMapper.selectList(any(QueryWrapper.class))).thenReturn(Arrays.asList(
                visitCheckin(611L, 88L, 501L, LocalDateTime.now().minusDays(4))
        ));
        when(followTaskMapper.selectList(any(QueryWrapper.class))).thenReturn(Arrays.asList(
                followTask(1001L, 88L, 10L, 501L, "pending", LocalDateTime.now().plusDays(1))
        ));
        when(attachmentMapper.selectList(any(QueryWrapper.class))).thenReturn(Arrays.asList(
                new CustomerAttachment(1101L, 88L, 501L, "合同.pdf", "application/pdf", 1024L,
                        "local://secret/path", 10L)
        ));
        TenantCustomerHealthService service = service(customerMapper, contractMapper, opportunityMapper,
                ticketMapper, visitPlanMapper, visitCheckinMapper, followTaskMapper, attachmentMapper);

        Map<String, Object> result = service.customerHealthPage(88L, 10L, "member", map(), 1, 10);

        List<Map<String, Object>> records = (List<Map<String, Object>>) result.get("records");
        assertEquals(1, records.size());
        Map<String, Object> row = records.get(0);
        assertEquals(501L, row.get("customerId"));
        assertEquals(1, row.get("activeContractCount"));
        assertEquals(1, row.get("openOpportunityCount"));
        assertEquals(1, row.get("openTicketCount"));
        assertEquals(1, row.get("pendingTaskCount"));
        assertEquals(1, row.get("attachmentCount"));
        assertNotNull(row.get("lastActivityAt"));
        assertFalse(row.containsKey("storageKey"));
        assertFalse(row.toString().contains("local://secret/path"));
    }

    /**
     * 验证健康分根据合同、工单、跟进、拜访、续约商机和附件完整度返回解释原因。
     */
    @Test
    @SuppressWarnings("unchecked")
    void shouldCalculateExplainableHealthScoreAndLevel() {
        CustomerMapper customerMapper = mock(CustomerMapper.class);
        ContractMapper contractMapper = mock(ContractMapper.class);
        OpportunityMapper opportunityMapper = mock(OpportunityMapper.class);
        TicketMapper ticketMapper = mock(TicketMapper.class);
        VisitPlanMapper visitPlanMapper = mock(VisitPlanMapper.class);
        FollowTaskMapper followTaskMapper = mock(FollowTaskMapper.class);
        CustomerAttachmentMapper attachmentMapper = mock(CustomerAttachmentMapper.class);
        when(customerMapper.selectOne(any(QueryWrapper.class))).thenReturn(customer(501L, 88L, 10L, "风险客户", "active"));
        when(contractMapper.selectList(any(QueryWrapper.class))).thenReturn(Arrays.asList(
                contract(701L, 88L, 501L, 300000L, LocalDate.now().plusDays(10), "active")
        ));
        when(opportunityMapper.selectList(any(QueryWrapper.class))).thenReturn(Arrays.asList(
                opportunity(802L, 88L, 501L, 10L, "proposal", "lost", 120000, LocalDate.now().plusDays(18))
        ));
        when(ticketMapper.selectList(any(QueryWrapper.class))).thenReturn(Arrays.asList(
                ticket(901L, 88L, 501L, 10L, "urgent", "open")
        ));
        when(visitPlanMapper.selectList(any(QueryWrapper.class))).thenReturn(Arrays.asList(
                visitPlan(601L, 88L, 501L, 10L, LocalDateTime.now().minusDays(75), "completed")
        ));
        when(followTaskMapper.selectList(any(QueryWrapper.class))).thenReturn(Arrays.asList(
                followTask(1001L, 88L, 10L, 501L, "pending", LocalDateTime.now().minusDays(8))
        ));
        when(attachmentMapper.selectList(any(QueryWrapper.class))).thenReturn(Arrays.asList());
        TenantCustomerHealthService service = service(customerMapper, contractMapper, opportunityMapper,
                ticketMapper, visitPlanMapper, missingMapper(), followTaskMapper, attachmentMapper);

        Map<String, Object> detail = service.customerHealthDetail(88L, 10L, "member", 501L);

        assertEquals("high_risk", detail.get("healthLevel"));
        assertTrue((Integer) detail.get("healthScore") < 60);
        List<Map<String, Object>> reasons = (List<Map<String, Object>>) detail.get("healthReasons");
        assertTrue(reasons.stream().anyMatch(reason -> "contract_expiring".equals(reason.get("code"))
                && "contract".equals(reason.get("objectType")) && Long.valueOf(701L).equals(reason.get("objectId"))));
        assertTrue(reasons.stream().anyMatch(reason -> "open_high_priority_ticket".equals(reason.get("code"))));
        assertTrue(reasons.stream().anyMatch(reason -> "renewal_opportunity_missing".equals(reason.get("code"))));
        assertTrue(reasons.stream().anyMatch(reason -> "profile_attachment_missing".equals(reason.get("code"))));
    }

    /**
     * 验证续约风险识别输出风险等级、风险金额、原因和建议动作。
     */
    @Test
    @SuppressWarnings("unchecked")
    void shouldIdentifyRenewalRiskWithAmountReasonsAndActions() {
        CustomerMapper customerMapper = mock(CustomerMapper.class);
        ContractMapper contractMapper = mock(ContractMapper.class);
        OpportunityMapper opportunityMapper = mock(OpportunityMapper.class);
        TicketMapper ticketMapper = mock(TicketMapper.class);
        VisitPlanMapper visitPlanMapper = mock(VisitPlanMapper.class);
        when(customerMapper.selectList(any(QueryWrapper.class))).thenReturn(Arrays.asList(
                customer(501L, 88L, 10L, "续约客户", "active")
        ));
        when(contractMapper.selectList(any(QueryWrapper.class))).thenReturn(Arrays.asList(
                contract(701L, 88L, 501L, 500000L, LocalDate.now().minusDays(2), "active")
        ));
        when(opportunityMapper.selectList(any(QueryWrapper.class))).thenReturn(Arrays.asList(
                opportunity(801L, 88L, 501L, 10L, "renewal", "open", 480000, LocalDate.now().minusDays(20))
        ));
        when(ticketMapper.selectList(any(QueryWrapper.class))).thenReturn(Arrays.asList(
                ticket(901L, 88L, 501L, 10L, "urgent", "open")
        ));
        when(visitPlanMapper.selectList(any(QueryWrapper.class))).thenReturn(Arrays.asList());
        TenantCustomerHealthService service = service(customerMapper, contractMapper, opportunityMapper,
                ticketMapper, visitPlanMapper, missingMapper(), missingMapper(), missingMapper());

        List<Map<String, Object>> risks = service.renewalRisks(88L, 10L, "member", map());

        assertEquals(1, risks.size());
        Map<String, Object> risk = risks.get(0);
        assertEquals(501L, risk.get("customerId"));
        assertEquals("high", risk.get("riskLevel"));
        assertEquals(500000L, risk.get("riskAmountCent"));
        assertTrue(((List<Map<String, Object>>) risk.get("riskReasons")).stream()
                .anyMatch(reason -> "contract_expired".equals(reason.get("code"))));
        assertTrue(((List<Map<String, Object>>) risk.get("suggestedActions")).stream()
                .anyMatch(action -> "process_high_risk_ticket".equals(action.get("code"))));
    }

    private TenantCustomerHealthService service(CustomerMapper customerMapper, ContractMapper contractMapper,
                                                OpportunityMapper opportunityMapper, TicketMapper ticketMapper,
                                                VisitPlanMapper visitPlanMapper, VisitCheckinMapper visitCheckinMapper,
                                                FollowTaskMapper followTaskMapper,
                                                CustomerAttachmentMapper attachmentMapper) {
        return new TenantCustomerHealthService(provider(customerMapper), provider(contractMapper),
                provider(opportunityMapper), provider(ticketMapper), provider(visitPlanMapper),
                provider(visitCheckinMapper), provider(followTaskMapper), provider(attachmentMapper));
    }

    private Customer customer(Long id, Long tenantId, Long ownerUserId, String name, String lifecycleStage) {
        Customer customer = new Customer(id, tenantId, name, ownerUserId, null, "联系人");
        customer.updateProfile("软件", "华东", "100人", "enterprise", lifecycleStage, "manual",
                LocalDateTime.now().minusDays(20), "unknown");
        return customer;
    }

    private Contract contract(Long id, Long tenantId, Long customerId, Long amountCent,
                              LocalDate expireDate, String status) {
        return new Contract(id, tenantId, customerId, null, null, "HT-" + id, "合同" + id,
                amountCent, LocalDate.now().minusMonths(11), LocalDate.now().minusMonths(11),
                expireDate, status, 10L);
    }

    private Opportunity opportunity(Long id, Long tenantId, Long customerId, Long ownerUserId,
                                    String stage, String status, Integer amountCent, LocalDate expectedCloseDate) {
        Opportunity opportunity = new Opportunity(id, tenantId, customerId, "商机" + id, ownerUserId,
                amountCent, stage, expectedCloseDate, LocalDateTime.now().plusDays(3));
        opportunity.changeStage(stage, status);
        return opportunity;
    }

    private Ticket ticket(Long id, Long tenantId, Long customerId, Long ownerUserId, String priority, String status) {
        return new Ticket(id, tenantId, customerId, null, "工单" + id, "delivery", priority, status,
                ownerUserId, LocalDateTime.now().plusDays(1), "manual", ownerUserId);
    }

    private VisitPlan visitPlan(Long id, Long tenantId, Long customerId, Long ownerUserId,
                                LocalDateTime plannedAt, String status) {
        return new VisitPlan(id, tenantId, customerId, null, ownerUserId, plannedAt, "续约拜访", status, ownerUserId);
    }

    private VisitCheckin visitCheckin(Long id, Long tenantId, Long customerId, LocalDateTime checkedInAt) {
        return new VisitCheckin(id, tenantId, id - 10, customerId, 10L, "客户现场",
                null, null, "已沟通续约", null, checkedInAt);
    }

    private FollowTask followTask(Long id, Long tenantId, Long ownerUserId, Long customerId,
                                  String status, LocalDateTime dueAt) {
        FollowTask task = new FollowTask(id, tenantId, ownerUserId, "customer", customerId,
                "续约跟进", "确认续约计划", dueAt);
        if ("completed".equals(status)) {
            task.complete(dueAt);
        }
        return task;
    }

    @SuppressWarnings("unchecked")
    private <T> ObjectProvider<T> provider(T value) {
        ObjectProvider<T> provider = mock(ObjectProvider.class);
        when(provider.getIfAvailable()).thenReturn(value);
        return provider;
    }

    @SuppressWarnings("unchecked")
    private <T> T missingMapper() {
        return null;
    }

    private Map<String, Object> map(Object... values) {
        Map<String, Object> data = new java.util.LinkedHashMap<>();
        for (int i = 0; i < values.length; i += 2) {
            data.put(String.valueOf(values[i]), values[i + 1]);
        }
        return data;
    }
}
