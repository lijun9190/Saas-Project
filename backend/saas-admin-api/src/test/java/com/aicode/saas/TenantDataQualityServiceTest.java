package com.aicode.saas;

import com.aicode.saas.module.crm.mapper.ContactMapper;
import com.aicode.saas.module.crm.mapper.CustomerMapper;
import com.aicode.saas.module.crm.mapper.FollowTaskMapper;
import com.aicode.saas.module.crm.mapper.LeadMapper;
import com.aicode.saas.module.crm.mapper.OpportunityMapper;
import com.aicode.saas.module.crm.model.Contact;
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
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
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
                provider(opportunityMapper), provider(followTaskMapper), provider(mock(ContactMapper.class)));

        Map<String, Object> result = service.tenantDataQualityDashboard(88L, 20L, "member");

        assertEquals(1, result.get("duplicateLeadGroupCount"));
        assertEquals(1, result.get("duplicateCustomerGroupCount"));
        assertEquals(1, result.get("noContactCustomerCount"));
        assertEquals(1, result.get("noNextFollowOpportunityCount"));
        assertEquals(1, result.get("unassignedObjectCount"));
        assertTrue(String.valueOf(result.get("qualityActions")).contains("生成治理任务"));
    }

    /**
     * 验证重复数据检测输出候选、原因、建议和影响范围，并且只检测不自动合并。
     */
    @Test
    @SuppressWarnings("unchecked")
    void shouldDetectDuplicateCandidatesWithinTenantWithoutAutoMerge() {
        LeadMapper leadMapper = mock(LeadMapper.class);
        CustomerMapper customerMapper = mock(CustomerMapper.class);
        OpportunityMapper opportunityMapper = mock(OpportunityMapper.class);
        FollowTaskMapper followTaskMapper = mock(FollowTaskMapper.class);
        ContactMapper contactMapper = mock(ContactMapper.class);
        Customer duplicatedCustomer = new Customer(501L, 88L, "C-001", "明光科技", 10L, null, "王敏");
        Customer duplicatedCustomer2 = new Customer(502L, 88L, "C-002", "明光科技", 11L, null, "李然");
        Customer otherTenantCustomer = new Customer(503L, 99L, "C-003", "明光科技", 12L, null, "越界");
        when(customerMapper.selectList(any(QueryWrapper.class))).thenReturn(Arrays.asList(
                duplicatedCustomer, duplicatedCustomer2, otherTenantCustomer));
        Contact duplicateContact = new Contact(701L, 88L, 501L, "王敏", null, "138-0000-0001", "same@example.com", true);
        Contact duplicateContact2 = new Contact(702L, 88L, 501L, "王敏二", null, "13800000001", "other@example.com", false);
        Contact otherCustomerContact = new Contact(703L, 88L, 502L, "跨客户同号", null, "13800000001", "cross@example.com", false);
        Contact otherTenantContact = new Contact(704L, 99L, 501L, "越界联系人", null, "13800000001", "tenant99@example.com", false);
        when(contactMapper.selectList(any(QueryWrapper.class))).thenReturn(Arrays.asList(
                duplicateContact, duplicateContact2, otherCustomerContact, otherTenantContact));
        Lead duplicatedLead = new Lead(801L, 88L, "线索一", "官网", 10L);
        duplicatedLead.updateContactInfo("13900000001", "lead@example.com");
        Lead duplicatedLead2 = new Lead(802L, 88L, "线索二", "展会", 11L);
        duplicatedLead2.updateContactInfo("13900000002", "LEAD@example.com");
        Lead otherTenantLead = new Lead(803L, 99L, "越界线索", "官网", 12L);
        otherTenantLead.updateContactInfo("13900000003", "lead@example.com");
        when(leadMapper.selectList(any(QueryWrapper.class))).thenReturn(Arrays.asList(
                duplicatedLead, duplicatedLead2, otherTenantLead));
        TenantDataQualityService service = new TenantDataQualityService(provider(leadMapper), provider(customerMapper),
                provider(opportunityMapper), provider(followTaskMapper), provider(contactMapper));

        Map<String, Object> result = service.detectDuplicateRecords(88L);
        List<Map<String, Object>> groups = (List<Map<String, Object>>) result.get("groups");
        Map<String, Object> customerNameGroup = findGroup(groups, "customer", "name", "明光科技");
        Map<String, Object> contactPhoneGroup = findGroup(groups, "contact", "phone", "501:13800000001");
        Map<String, Object> leadEmailGroup = findGroup(groups, "lead", "email", "lead@example.com");

        assertEquals(true, result.get("detectionOnly"));
        assertEquals(false, result.get("autoMerged"));
        assertEquals(3, result.get("duplicateGroupCount"));
        assertEquals("客户名称重复", customerNameGroup.get("reason"));
        assertTrue(String.valueOf(customerNameGroup.get("suggestion")).contains("人工确认"));
        assertEquals("customer:2", customerNameGroup.get("impactScope"));
        assertEquals(2, ((List<Map<String, Object>>) customerNameGroup.get("candidates")).size());
        assertEquals("同一客户下联系人手机号重复", contactPhoneGroup.get("reason"));
        assertEquals(2, ((List<Map<String, Object>>) contactPhoneGroup.get("candidates")).size());
        assertEquals("线索邮箱重复", leadEmailGroup.get("reason"));
        verify(customerMapper, never()).delete(any(QueryWrapper.class));
        verify(contactMapper, never()).delete(any(QueryWrapper.class));
        verify(leadMapper, never()).delete(any(QueryWrapper.class));
    }

    /**
     * 在重复候选组中按对象类型、重复类型和键查找目标分组。
     */
    private Map<String, Object> findGroup(List<Map<String, Object>> groups, String objectType,
                                          String duplicateType, String duplicateKey) {
        for (Map<String, Object> group : groups) {
            if (objectType.equals(group.get("objectType"))
                    && duplicateType.equals(group.get("duplicateType"))
                    && duplicateKey.equals(group.get("duplicateKey"))) {
                return group;
            }
        }
        throw new AssertionError("未找到重复候选组：" + objectType + "/" + duplicateType + "/" + duplicateKey);
    }

    @SuppressWarnings("unchecked")
    private <T> ObjectProvider<T> provider(T value) {
        ObjectProvider<T> provider = mock(ObjectProvider.class);
        when(provider.getIfAvailable()).thenReturn(value);
        return provider;
    }
}
