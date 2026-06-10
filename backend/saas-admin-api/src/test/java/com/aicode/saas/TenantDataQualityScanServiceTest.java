package com.aicode.saas;

import com.aicode.saas.module.crm.mapper.ContactMapper;
import com.aicode.saas.module.crm.mapper.CrmActivityMapper;
import com.aicode.saas.module.crm.mapper.CrmDataQualityTaskMapper;
import com.aicode.saas.module.crm.mapper.CustomerMapper;
import com.aicode.saas.module.crm.mapper.LeadMapper;
import com.aicode.saas.module.crm.mapper.OpportunityMapper;
import com.aicode.saas.module.crm.model.Contact;
import com.aicode.saas.module.crm.model.CrmActivity;
import com.aicode.saas.module.crm.model.CrmDataQualityTask;
import com.aicode.saas.module.crm.model.Customer;
import com.aicode.saas.module.crm.model.Lead;
import com.aicode.saas.module.crm.model.Opportunity;
import com.aicode.saas.service.TenantDataQualityScanService;
import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.ObjectProvider;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.Arrays;
import java.util.Collections;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * 数据质量扫描服务测试，验证重复、缺失、金额异常、未关联联系人和长期无活动任务生成。
 */
class TenantDataQualityScanServiceTest {

    /**
     * 验证扫描会生成五类治理任务并跳过已存在任务键。
     */
    @Test
    @SuppressWarnings("unchecked")
    void shouldGenerateDataQualityTasksIdempotently() {
        LeadMapper leadMapper = mock(LeadMapper.class);
        CustomerMapper customerMapper = mock(CustomerMapper.class);
        ContactMapper contactMapper = mock(ContactMapper.class);
        OpportunityMapper opportunityMapper = mock(OpportunityMapper.class);
        CrmActivityMapper activityMapper = mock(CrmActivityMapper.class);
        CrmDataQualityTaskMapper taskMapper = mock(CrmDataQualityTaskMapper.class);
        Lead lead1 = new Lead(101L, 88L, "重复线索", "官网", 20L);
        lead1.updateContactInfo("13900000001", "dup@example.com");
        Lead lead2 = new Lead(102L, 88L, "重复线索", "官网", 21L);
        lead2.updateContactInfo("13900000002", "dup@example.com");
        when(leadMapper.selectList(any(QueryWrapper.class))).thenReturn(Arrays.asList(lead1, lead2));
        Customer noContact = new Customer(201L, 88L, "缺联系人客户", 20L, null, "");
        Customer stale = new Customer(202L, 88L, "长期无活动客户", 20L, null, "张总");
        when(customerMapper.selectList(any(QueryWrapper.class))).thenReturn(Arrays.asList(noContact, stale));
        when(contactMapper.selectList(any(QueryWrapper.class))).thenReturn(Collections.emptyList());
        Opportunity abnormalAmount = new Opportunity(301L, 88L, 201L, "异常金额商机", 20L,
                -100, "proposal", LocalDate.now().plusDays(7), LocalDateTime.now().plusDays(1));
        Opportunity missingCustomer = new Opportunity(302L, 88L, 999L, "未关联客户商机", 20L,
                1000, "proposal", LocalDate.now().plusDays(7), LocalDateTime.now().plusDays(1));
        when(opportunityMapper.selectList(any(QueryWrapper.class))).thenReturn(Arrays.asList(abnormalAmount, missingCustomer));
        when(activityMapper.selectList(any(QueryWrapper.class))).thenReturn(Arrays.asList(
                activity(88L, 201L, LocalDateTime.now().minusDays(2))
        ));
        when(taskMapper.selectList(any(QueryWrapper.class))).thenReturn(Collections.singletonList(
                new CrmDataQualityTask(1L, 88L, "duplicate:lead:email:dup@example.com", "duplicate",
                        "重复数据", "lead", 101L, 20L, "email", "已有重复任务",
                        "人工确认", "pending", "manual_scan", null, null, 10L)
        ));
        when(taskMapper.insert(any(CrmDataQualityTask.class))).thenReturn(1);
        TenantDataQualityScanService service = new TenantDataQualityScanService(provider(leadMapper),
                provider(customerMapper), provider(contactMapper), provider(opportunityMapper),
                provider(activityMapper), provider(taskMapper));

        Map<String, Object> result = service.scan(88L, 10L, "tenant_admin");

        assertEquals(4, result.get("createdCount"));
        assertEquals(5, result.get("candidateCount"));
        verify(taskMapper, org.mockito.Mockito.times(4)).insert(any(CrmDataQualityTask.class));
    }

    private CrmActivity activity(Long tenantId, Long customerId, LocalDateTime occurredAt) {
        return new CrmActivity(1L, tenantId, "follow", "manual", "近期活动", "", null,
                "customer", customerId, customerId, null, null, 20L, 20L, occurredAt, null,
                "completed", "normal", "manual", customerId, "manual:" + customerId, 20L, 20L);
    }

    @SuppressWarnings("unchecked")
    private <T> ObjectProvider<T> provider(T value) {
        ObjectProvider<T> provider = mock(ObjectProvider.class);
        when(provider.getIfAvailable()).thenReturn(value);
        return provider;
    }
}
