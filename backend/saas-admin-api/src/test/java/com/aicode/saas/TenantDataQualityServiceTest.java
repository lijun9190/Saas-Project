package com.aicode.saas;

import com.aicode.saas.module.crm.mapper.CustomerMapper;
import com.aicode.saas.module.crm.mapper.FollowTaskMapper;
import com.aicode.saas.module.crm.mapper.LeadMapper;
import com.aicode.saas.module.crm.mapper.OpportunityMapper;
import com.aicode.saas.module.crm.model.Customer;
import com.aicode.saas.module.crm.model.FollowTask;
import com.aicode.saas.module.crm.model.Lead;
import com.aicode.saas.module.crm.model.Opportunity;
import com.aicode.saas.service.TenantDataQualityService;
import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.ObjectProvider;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.Arrays;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

/**
 * 数据质量仪表盘服务测试，验证质量指标只统计当前租户和当前角色可见范围。
 */
class TenantDataQualityServiceTest {

    /**
     * 验证重复、缺联系人、长期未跟进、无负责人和无下次跟进指标都会返回可跳转治理入口。
     */
    @Test
    @SuppressWarnings("unchecked")
    void shouldBuildDataQualityMetricsWithinTenantAndOwnerScope() {
        LeadMapper leadMapper = mock(LeadMapper.class);
        CustomerMapper customerMapper = mock(CustomerMapper.class);
        OpportunityMapper opportunityMapper = mock(OpportunityMapper.class);
        FollowTaskMapper followTaskMapper = mock(FollowTaskMapper.class);
        Lead duplicatedLead = new Lead(101L, 88L, "重复线索", "官网", 20L);
        Lead duplicatedLead2 = new Lead(102L, 88L, "重复线索", "官网", 20L);
        Lead otherOwnerLead = new Lead(103L, 88L, "重复线索", "官网", 21L);
        when(leadMapper.selectList(any(QueryWrapper.class))).thenReturn(Arrays.asList(duplicatedLead,
                duplicatedLead2, otherOwnerLead));
        Customer noContact = new Customer(201L, 88L, "缺联系人客户", 20L, null, "");
        Customer duplicateCustomer = new Customer(202L, 88L, "重复客户", 20L, null, "王总");
        Customer duplicateCustomer2 = new Customer(203L, 88L, "重复客户", 20L, null, "李总");
        Customer otherTenant = new Customer(204L, 99L, "重复客户", 20L, null, "");
        when(customerMapper.selectList(any(QueryWrapper.class))).thenReturn(Arrays.asList(noContact,
                duplicateCustomer, duplicateCustomer2, otherTenant));
        Opportunity noNextFollow = new Opportunity(301L, 88L, 201L, "无下次跟进商机", 20L,
                100000, "proposal", LocalDate.now().plusDays(7), null);
        Opportunity noOwner = new Opportunity(302L, 88L, 202L, "无负责人商机", null,
                200000, "qualified", LocalDate.now().plusDays(3), LocalDateTime.now().plusDays(1));
        when(opportunityMapper.selectList(any(QueryWrapper.class))).thenReturn(Arrays.asList(noNextFollow, noOwner));
        when(followTaskMapper.selectList(any(QueryWrapper.class))).thenReturn(Arrays.asList(
                new FollowTask(401L, 88L, 20L, "customer", 202L, "近期跟进", "", LocalDateTime.now().minusDays(2))
        ));
        TenantDataQualityService service = new TenantDataQualityService(provider(leadMapper), provider(customerMapper),
                provider(opportunityMapper), provider(followTaskMapper));

        Map<String, Object> result = service.tenantDataQualityDashboard(88L, 20L, "member");

        assertEquals(1, result.get("duplicateLeadGroupCount"));
        assertEquals(1, result.get("duplicateCustomerGroupCount"));
        assertEquals(1, result.get("noContactCustomerCount"));
        assertEquals(1, result.get("noNextFollowOpportunityCount"));
        assertEquals(1, result.get("unassignedObjectCount"));
        assertTrue(String.valueOf(result.get("qualityActions")).contains("生成治理任务"));
    }

    @SuppressWarnings("unchecked")
    private <T> ObjectProvider<T> provider(T value) {
        ObjectProvider<T> provider = mock(ObjectProvider.class);
        when(provider.getIfAvailable()).thenReturn(value);
        return provider;
    }
}
