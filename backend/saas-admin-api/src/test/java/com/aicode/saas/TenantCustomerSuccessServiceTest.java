package com.aicode.saas;

import com.aicode.saas.module.audit.mapper.AuditLogMapper;
import com.aicode.saas.module.crm.mapper.ContractMapper;
import com.aicode.saas.module.crm.mapper.CustomerMapper;
import com.aicode.saas.module.crm.mapper.CustomerSuccessVisitMapper;
import com.aicode.saas.module.crm.mapper.TicketMapper;
import com.aicode.saas.module.crm.model.Contract;
import com.aicode.saas.module.crm.model.Customer;
import com.aicode.saas.module.crm.model.CustomerSuccessVisit;
import com.aicode.saas.module.crm.model.Ticket;
import com.aicode.saas.service.TenantCustomerSuccessService;
import com.aicode.saas.service.TenantCustomerObjectAccessService;
import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.ObjectProvider;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.Arrays;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.never;

/**
 * 客户成功回访服务测试，验证回访记录租户边界、满意度趋势和目标对象校验。
 */
class TenantCustomerSuccessServiceTest {

    /**
     * 客户不可读时不得查询回访记录和满意度数据。
     */
    @Test
    void shouldRejectSuccessVisitsOutsideReadableScope() {
        CustomerSuccessVisitMapper visitMapper = mock(CustomerSuccessVisitMapper.class);
        TenantCustomerObjectAccessService accessService = mock(TenantCustomerObjectAccessService.class);
        doThrow(new IllegalArgumentException("客户不存在或无权访问"))
                .when(accessService).requireReadableCustomer(88L, 30L, "member", 501L);
        TenantCustomerSuccessService service = new TenantCustomerSuccessService(missingProvider(),
                missingProvider(), missingProvider(), provider(visitMapper), missingProvider());
        service.setCustomerObjectAccessService(accessService);

        assertThrows(IllegalArgumentException.class,
                () -> service.customerVisits(88L, 30L, "member", 501L));

        verify(visitMapper, never()).selectList(any(QueryWrapper.class));
    }

    /**
     * 验证创建客户回访时写入满意度、下一步动作和内部审计。
     */
    @Test
    @SuppressWarnings("unchecked")
    void shouldCreateCustomerVisitWithinTenant() throws Exception {
        CustomerMapper customerMapper = mock(CustomerMapper.class);
        CustomerSuccessVisitMapper visitMapper = mock(CustomerSuccessVisitMapper.class);
        AuditLogMapper auditLogMapper = mock(AuditLogMapper.class);
        when(customerMapper.selectOne(any(QueryWrapper.class))).thenReturn(
                new Customer(501L, 88L, "回访客户", 20L, null, "陈总"));
        when(visitMapper.insert(any(CustomerSuccessVisit.class))).thenAnswer(invocation -> {
            setId(invocation.getArgument(0), 900L);
            return 1;
        });
        TenantCustomerSuccessService service = new TenantCustomerSuccessService(provider(customerMapper),
                missingProvider(), missingProvider(), provider(visitMapper), provider(auditLogMapper));

        Map<String, Object> row = service.createVisit(88L, 10L, "tenant_admin", map(
                "customerId", 501L, "targetType", "customer", "targetId", 501L,
                "satisfactionScore", 4, "issueSummary", "交付响应良好",
                "nextAction", "下周确认续费", "visitorUserId", 10L));

        assertEquals(900L, row.get("id"));
        assertEquals(4, row.get("satisfactionScore"));
        assertEquals("下周确认续费", row.get("nextAction"));
        verify(auditLogMapper).insert(any());
    }

    /**
     * 验证合同或工单回访必须归属同租户客户，避免跨租户对象被挂入客户 360。
     */
    @Test
    @SuppressWarnings("unchecked")
    void shouldRejectCrossTenantTargetVisit() {
        CustomerMapper customerMapper = mock(CustomerMapper.class);
        ContractMapper contractMapper = mock(ContractMapper.class);
        when(customerMapper.selectOne(any(QueryWrapper.class))).thenReturn(
                new Customer(501L, 88L, "回访客户", 20L, null, "陈总"));
        when(contractMapper.selectOne(any(QueryWrapper.class))).thenReturn(null);
        TenantCustomerSuccessService service = new TenantCustomerSuccessService(provider(customerMapper),
                provider(contractMapper), missingProvider(), missingProvider(), missingProvider());

        assertThrows(IllegalArgumentException.class, () -> service.createVisit(88L, 10L, "tenant_admin", map(
                "customerId", 501L, "targetType", "contract", "targetId", 701L,
                "satisfactionScore", 3, "issueSummary", "合同回访", "nextAction", "继续跟进")));
    }

    /**
     * 验证客户 360 回访列表和满意度趋势只聚合当前租户当前客户数据。
     */
    @Test
    @SuppressWarnings("unchecked")
    void shouldListRecentVisitsAndSatisfactionTrendWithinTenant() {
        CustomerMapper customerMapper = mock(CustomerMapper.class);
        CustomerSuccessVisitMapper visitMapper = mock(CustomerSuccessVisitMapper.class);
        when(customerMapper.selectOne(any(QueryWrapper.class))).thenReturn(
                new Customer(501L, 88L, "回访客户", 20L, null, "陈总"));
        when(visitMapper.selectList(any(QueryWrapper.class))).thenReturn(Arrays.asList(
                new CustomerSuccessVisit(1L, 88L, 501L, "customer", 501L, 5, "上线顺利",
                        "邀请复盘", 10L, LocalDateTime.now().minusDays(1)),
                new CustomerSuccessVisit(2L, 99L, 501L, "customer", 501L, 1, "外部数据",
                        "忽略", 11L, LocalDateTime.now())
        ));
        TenantCustomerSuccessService service = new TenantCustomerSuccessService(provider(customerMapper),
                missingProvider(), missingProvider(), provider(visitMapper), missingProvider());

        List<Map<String, Object>> rows = service.customerVisits(88L, 10L, "tenant_admin", 501L);
        Map<String, Object> trend = service.satisfactionTrend(88L, 10L, "tenant_admin", 501L);

        assertEquals(1, rows.size());
        assertEquals("上线顺利", rows.get(0).get("issueSummary"));
        assertEquals(5, trend.get("latestScore"));
        assertEquals(5, trend.get("averageScore"));
    }

    /**
     * 验证工单回访必须确认工单属于当前客户和租户。
     */
    @Test
    @SuppressWarnings("unchecked")
    void shouldAllowTicketTargetOnlyWhenTicketBelongsToCustomer() throws Exception {
        CustomerMapper customerMapper = mock(CustomerMapper.class);
        TicketMapper ticketMapper = mock(TicketMapper.class);
        CustomerSuccessVisitMapper visitMapper = mock(CustomerSuccessVisitMapper.class);
        when(customerMapper.selectOne(any(QueryWrapper.class))).thenReturn(
                new Customer(501L, 88L, "回访客户", 20L, null, "陈总"));
        when(ticketMapper.selectOne(any(QueryWrapper.class))).thenReturn(
                new Ticket(901L, 88L, 501L, null, "服务工单", "service", "normal", "closed", 20L,
                        LocalDateTime.now().plusDays(1), "manual", 10L));
        when(visitMapper.insert(any(CustomerSuccessVisit.class))).thenAnswer(invocation -> {
            setId(invocation.getArgument(0), 902L);
            return 1;
        });
        TenantCustomerSuccessService service = new TenantCustomerSuccessService(provider(customerMapper),
                missingProvider(), provider(ticketMapper), provider(visitMapper), missingProvider());

        Map<String, Object> row = service.createVisit(88L, 10L, "tenant_admin", map(
                "customerId", 501L, "targetType", "ticket", "targetId", 901L,
                "satisfactionScore", 5, "issueSummary", "工单关闭回访", "nextAction", "持续观察"));

        assertEquals(902L, row.get("id"));
        assertEquals("ticket", row.get("targetType"));
    }

    @SuppressWarnings("unused")
    private Contract contract() {
        return new Contract(701L, 88L, 501L, 601L, 801L, "HT-1", "服务合同", 10000L,
                LocalDate.now(), LocalDate.now(), LocalDate.now().plusMonths(1), "active", 10L);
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
}
