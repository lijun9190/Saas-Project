package com.aicode.saas;

import com.aicode.saas.module.crm.mapper.CustomerMapper;
import com.aicode.saas.module.crm.mapper.FollowTaskMapper;
import com.aicode.saas.module.crm.mapper.OpportunityMapper;
import com.aicode.saas.module.crm.model.Customer;
import com.aicode.saas.module.crm.model.FollowTask;
import com.aicode.saas.module.crm.model.Opportunity;
import com.aicode.saas.service.TenantNotificationDigestService;
import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.test.util.ReflectionTestUtils;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.Arrays;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * 租户通知摘要服务测试，验证每日待办摘要只汇总当前租户当前用户可处理的数据。
 */
class TenantNotificationDigestServiceTest {

    /**
     * 验证每日摘要包含今日任务、逾期任务、重点客户和停滞商机数量，并过滤其他租户或其他负责人数据。
     */
    @Test
    @SuppressWarnings("unchecked")
    void shouldBuildCurrentUserDailyDigestWithinTenantAndOwner() {
        FollowTaskMapper followTaskMapper = mock(FollowTaskMapper.class);
        CustomerMapper customerMapper = mock(CustomerMapper.class);
        OpportunityMapper opportunityMapper = mock(OpportunityMapper.class);
        FollowTask today = new FollowTask(801L, 88L, 10L, "customer", 401L,
                "今日回访", "确认续费", LocalDate.now().atTime(18, 0));
        FollowTask overdue = new FollowTask(802L, 88L, 10L, "opportunity", 901L,
                "逾期报价", "补充方案", LocalDate.now().minusDays(1).atTime(9, 0));
        FollowTask tomorrow = new FollowTask(803L, 88L, 10L, "lead", 301L,
                "明日线索", "稍后处理", LocalDate.now().plusDays(1).atTime(9, 0));
        FollowTask otherOwner = new FollowTask(804L, 88L, 11L, "customer", 402L,
                "他人任务", "不可见", LocalDate.now().atTime(10, 0));
        FollowTask foreignTenant = new FollowTask(805L, 99L, 10L, "customer", 403L,
                "其他租户", "不可见", LocalDate.now().atTime(10, 0));
        when(followTaskMapper.selectList(any(QueryWrapper.class))).thenReturn(Arrays.asList(
                today, overdue, tomorrow, otherOwner, foreignTenant
        ));
        Customer vip = new Customer(401L, 88L, "重点客户", 10L, null, "陈总");
        vip.updatePriority("vip");
        Customer high = new Customer(402L, 88L, "高优客户", 10L, null, "李总");
        high.updatePriority("high");
        Customer normal = new Customer(403L, 88L, "普通客户", 10L, null, "王总");
        Customer otherOwnerCustomer = new Customer(404L, 88L, "他人客户", 11L, null, "赵总");
        otherOwnerCustomer.updatePriority("vip");
        when(customerMapper.selectList(any(QueryWrapper.class))).thenReturn(Arrays.asList(
                vip, high, normal, otherOwnerCustomer
        ));
        Opportunity stagnant = new Opportunity(901L, 88L, 401L, "停滞商机", 10L,
                100000, "proposal", LocalDate.now().plusDays(3), null);
        Opportunity fresh = new Opportunity(902L, 88L, 401L, "近期商机", 10L,
                200000, "proposal", LocalDate.now().plusDays(5), null);
        Opportunity otherOwnerOpportunity = new Opportunity(903L, 88L, 401L, "他人商机", 11L,
                300000, "proposal", LocalDate.now().plusDays(5), null);
        ReflectionTestUtils.setField(stagnant, "updatedAt", LocalDateTime.now().minusDays(10));
        ReflectionTestUtils.setField(fresh, "updatedAt", LocalDateTime.now().minusDays(2));
        ReflectionTestUtils.setField(otherOwnerOpportunity, "updatedAt", LocalDateTime.now().minusDays(10));
        when(opportunityMapper.selectList(any(QueryWrapper.class))).thenReturn(Arrays.asList(
                stagnant, fresh, otherOwnerOpportunity
        ));
        TenantNotificationDigestService service = new TenantNotificationDigestService(
                provider(followTaskMapper), provider(customerMapper), provider(opportunityMapper));

        Map<String, Object> result = service.currentUserDailyDigest(88L, 10L);

        assertEquals(2, result.get("todayTaskCount"));
        assertEquals(1, result.get("overdueTaskCount"));
        assertEquals(2, result.get("priorityCustomerCount"));
        assertEquals(1, result.get("staleOpportunityCount"));
        ArgumentCaptor<QueryWrapper> queryCaptor = ArgumentCaptor.forClass(QueryWrapper.class);
        verify(followTaskMapper).selectList(queryCaptor.capture());
        QueryWrapper<FollowTask> taskQuery = queryCaptor.getValue();
        assertTrue(taskQuery.getSqlSegment().contains("tenant_id"));
        assertTrue(taskQuery.getSqlSegment().contains("owner_user_id"));
    }

    @SuppressWarnings("unchecked")
    private <T> ObjectProvider<T> provider(T value) {
        ObjectProvider<T> provider = mock(ObjectProvider.class);
        when(provider.getIfAvailable()).thenReturn(value);
        return provider;
    }
}
