package com.aicode.saas;

import com.aicode.saas.module.audit.mapper.AuditLogMapper;
import com.aicode.saas.module.crm.mapper.CustomerMapper;
import com.aicode.saas.module.crm.mapper.VisitPlanMapper;
import com.aicode.saas.module.crm.model.Customer;
import com.aicode.saas.module.crm.model.VisitPlan;
import com.aicode.saas.service.TenantActivitySyncService;
import com.aicode.saas.service.TenantNumberingRuleService;
import com.aicode.saas.service.TenantCustomerObjectAccessService;
import com.aicode.saas.service.TenantVisitPlanService;
import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.ObjectProvider;

import java.time.LocalDateTime;
import java.util.Collections;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.never;

/**
 * 拜访计划服务测试，验证计划创建、客户边界和今日计划查询。
 */
class TenantVisitPlanServiceTest {

    /**
     * 客户不可读时不得查询其拜访计划，避免猜测 customerId 横向读取。
     */
    @Test
    void shouldRejectCustomerPlansOutsideReadableScope() {
        VisitPlanMapper visitPlanMapper = mock(VisitPlanMapper.class);
        TenantCustomerObjectAccessService accessService = mock(TenantCustomerObjectAccessService.class);
        doThrow(new IllegalArgumentException("客户不存在或无权访问"))
                .when(accessService).requireReadableCustomer(88L, 30L, "member", 501L);
        TenantVisitPlanService service = new TenantVisitPlanService(missingProvider(),
                provider(visitPlanMapper), missingProvider());
        service.setCustomerObjectAccessService(accessService);

        org.junit.jupiter.api.Assertions.assertThrows(IllegalArgumentException.class,
                () -> service.customerPlans(88L, 30L, "member", 501L));

        verify(visitPlanMapper, never()).selectList(any(QueryWrapper.class));
    }

    /**
     * 验证从客户详情创建拜访计划时校验租户客户并写入审计。
     */
    @Test
    @SuppressWarnings("unchecked")
    void shouldCreateVisitPlanForTenantCustomer() throws Exception {
        CustomerMapper customerMapper = mock(CustomerMapper.class);
        VisitPlanMapper visitPlanMapper = mock(VisitPlanMapper.class);
        AuditLogMapper auditLogMapper = mock(AuditLogMapper.class);
        TenantNumberingRuleService numberingRuleService = mock(TenantNumberingRuleService.class);
        TenantActivitySyncService activitySyncService = mock(TenantActivitySyncService.class);
        when(numberingRuleService.nextNumber(org.mockito.Mockito.eq(88L), org.mockito.Mockito.eq("visit_plan"), any()))
                .thenReturn("VISIT202606070001");
        when(customerMapper.selectOne(any(QueryWrapper.class))).thenReturn(new Customer(501L, 88L, "拜访客户", 10L, null, "陈总"));
        when(visitPlanMapper.insert(any(VisitPlan.class))).thenAnswer(invocation -> {
            setId(invocation.getArgument(0), 801L);
            return 1;
        });
        TenantVisitPlanService service = new TenantVisitPlanService(provider(customerMapper),
                provider(visitPlanMapper), provider(auditLogMapper));
        service.setTenantNumberingRuleService(numberingRuleService);
        service.setTenantActivitySyncService(activitySyncService);

        Map<String, Object> row = service.createPlan(88L, 10L, "tenant_admin", map(
                "customerId", 501L, "contactId", 301L, "plannedAt", "2026-06-02T09:30:00",
                "purpose", "续约沟通", "ownerUserId", 10L));

        assertEquals(801L, row.get("id"));
        assertEquals("VISIT202606070001", row.get("visitNo"));
        assertEquals("planned", row.get("visitStatus"));
        verify(auditLogMapper).insert(any());
        verify(activitySyncService).syncVisitPlan(any(VisitPlan.class));
    }

    /**
     * 验证今日拜访计划只返回当前租户和当前负责人的记录。
     */
    @Test
    @SuppressWarnings("unchecked")
    void shouldListTodayPlansWithinTenantAndOwner() {
        VisitPlanMapper visitPlanMapper = mock(VisitPlanMapper.class);
        when(visitPlanMapper.selectList(any(QueryWrapper.class))).thenReturn(Collections.singletonList(
                new VisitPlan(801L, 88L, 501L, 301L, 10L,
                        LocalDateTime.of(2026, 6, 2, 9, 30), "续约沟通", "planned", 10L)
        ));
        TenantVisitPlanService service = new TenantVisitPlanService(missingProvider(),
                provider(visitPlanMapper), missingProvider());

        List<Map<String, Object>> rows = service.todayPlans(88L, 10L, "member",
                LocalDateTime.of(2026, 6, 2, 8, 0));

        assertEquals(1, rows.size());
        assertEquals(501L, rows.get(0).get("customerId"));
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
