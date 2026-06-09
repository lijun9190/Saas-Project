package com.aicode.saas;

import com.aicode.saas.module.audit.mapper.AuditLogMapper;
import com.aicode.saas.module.crm.mapper.CustomerMapper;
import com.aicode.saas.module.crm.mapper.VisitCheckinMapper;
import com.aicode.saas.module.crm.mapper.VisitPlanMapper;
import com.aicode.saas.module.crm.model.Customer;
import com.aicode.saas.module.crm.model.VisitCheckin;
import com.aicode.saas.module.crm.model.VisitPlan;
import com.aicode.saas.service.TenantActivitySyncService;
import com.aicode.saas.service.TenantVisitCheckinService;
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

/**
 * 拜访签到服务测试，验证移动 Web 签到、附件元数据和客户时间线数据源。
 */
class TenantVisitCheckinServiceTest {

    /**
     * 验证签到必须归属当前租户客户和拜访计划，并写入审计。
     */
    @Test
    @SuppressWarnings("unchecked")
    void shouldCreateVisitCheckinForPlan() throws Exception {
        CustomerMapper customerMapper = mock(CustomerMapper.class);
        VisitPlanMapper visitPlanMapper = mock(VisitPlanMapper.class);
        VisitCheckinMapper checkinMapper = mock(VisitCheckinMapper.class);
        AuditLogMapper auditLogMapper = mock(AuditLogMapper.class);
        TenantActivitySyncService activitySyncService = mock(TenantActivitySyncService.class);
        when(customerMapper.selectOne(any(QueryWrapper.class))).thenReturn(new Customer(501L, 88L, "拜访客户", 10L, null, "陈总"));
        when(visitPlanMapper.selectOne(any(QueryWrapper.class))).thenReturn(new VisitPlan(801L, 88L, 501L, 301L,
                10L, LocalDateTime.now(), "续约沟通", "planned", 10L));
        when(checkinMapper.insert(any(VisitCheckin.class))).thenAnswer(invocation -> {
            setId(invocation.getArgument(0), 901L);
            return 1;
        });
        TenantVisitCheckinService service = new TenantVisitCheckinService(provider(customerMapper),
                provider(visitPlanMapper), provider(checkinMapper), provider(auditLogMapper));
        service.setTenantActivitySyncService(activitySyncService);

        Map<String, Object> row = service.checkin(88L, 10L, "member", map(
                "visitPlanId", 801L, "customerId", 501L, "locationText", "客户办公室",
                "longitude", "121.4737", "latitude", "31.2304", "remark", "已到达",
                "attachmentMeta", "[{\"name\":\"门头照.jpg\"}]"));

        assertEquals(901L, row.get("id"));
        assertEquals("客户办公室", row.get("locationText"));
        verify(auditLogMapper).insert(any());
        verify(activitySyncService).syncVisitCheckin(any(VisitPlan.class), any(VisitCheckin.class));
    }

    /**
     * 验证客户签到列表只返回当前租户和当前客户的记录，供客户时间线聚合。
     */
    @Test
    @SuppressWarnings("unchecked")
    void shouldListCustomerCheckinsWithinTenant() {
        VisitCheckinMapper checkinMapper = mock(VisitCheckinMapper.class);
        when(checkinMapper.selectList(any(QueryWrapper.class))).thenReturn(Collections.singletonList(
                new VisitCheckin(901L, 88L, 801L, 501L, 10L, "客户办公室",
                        "121.4737", "31.2304", "已到达", "[]", LocalDateTime.now())
        ));
        TenantVisitCheckinService service = new TenantVisitCheckinService(missingProvider(),
                missingProvider(), provider(checkinMapper), missingProvider());

        List<Map<String, Object>> rows = service.customerCheckins(88L, 501L);

        assertEquals(1, rows.size());
        assertEquals("已到达", rows.get(0).get("remark"));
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
