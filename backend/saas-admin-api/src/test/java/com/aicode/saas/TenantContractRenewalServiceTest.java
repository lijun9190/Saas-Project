package com.aicode.saas;

import com.aicode.saas.module.audit.mapper.AuditLogMapper;
import com.aicode.saas.module.crm.mapper.ContractMapper;
import com.aicode.saas.module.crm.mapper.FollowTaskMapper;
import com.aicode.saas.module.crm.mapper.OpportunityMapper;
import com.aicode.saas.module.crm.mapper.TenantCrmSettingMapper;
import com.aicode.saas.module.crm.model.Contract;
import com.aicode.saas.module.crm.model.FollowTask;
import com.aicode.saas.module.crm.model.Opportunity;
import com.aicode.saas.module.crm.model.TenantCrmSetting;
import com.aicode.saas.service.TenantAutomationExecutionService;
import com.aicode.saas.service.TenantContractRenewalService;
import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.beans.factory.ObjectProvider;

import java.time.LocalDate;
import java.util.Arrays;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyMap;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * 合同续约服务测试，验证到期提醒和续约商机都限定在当前租户合同范围内。
 */
class TenantContractRenewalServiceTest {

    /**
     * 验证即将到期合同会生成跟进任务，并按租户续约提醒天数筛选。
     */
    @Test
    @SuppressWarnings("unchecked")
    void shouldCreateRenewalFollowTasksForExpiringContracts() {
        ContractMapper contractMapper = mock(ContractMapper.class);
        FollowTaskMapper followTaskMapper = mock(FollowTaskMapper.class);
        TenantCrmSettingMapper settingMapper = mock(TenantCrmSettingMapper.class);
        when(settingMapper.selectOne(any(QueryWrapper.class))).thenReturn(new TenantCrmSetting(1L, 88L, 30, 0L,
                24, 12, 65, 20, 35, 10L));
        Contract dueSoon = new Contract(301L, 88L, 501L, 901L, null, "HT-001", "年度服务合同",
                100000L, null, null, LocalDate.now().plusDays(6), "active", 10L);
        Contract farAway = new Contract(302L, 88L, 502L, 902L, null, "HT-002", "远期合同",
                200000L, null, null, LocalDate.now().plusDays(30), "active", 10L);
        Contract foreign = new Contract(303L, 99L, 503L, 903L, null, "HT-003", "其他租户",
                300000L, null, null, LocalDate.now().plusDays(3), "active", 10L);
        Contract terminated = new Contract(304L, 88L, 504L, 904L, null, "HT-004", "已终止合同",
                400000L, null, null, LocalDate.now().plusDays(2), "terminated", 10L);
        Contract voided = new Contract(305L, 88L, 505L, 905L, null, "HT-005", "已作废合同",
                500000L, null, null, LocalDate.now().plusDays(2), "voided", 10L);
        when(contractMapper.selectList(any(QueryWrapper.class))).thenReturn(Arrays.asList(dueSoon, farAway, foreign,
                terminated, voided));
        TenantContractRenewalService service = new TenantContractRenewalService(provider(contractMapper),
                provider(followTaskMapper), missingProvider(), provider(settingMapper), missingProvider());

        Map<String, Object> result = service.createRenewalFollowTasks(88L, 10L);

        assertEquals(1, result.get("createdCount"));
        ArgumentCaptor<FollowTask> captor = ArgumentCaptor.forClass(FollowTask.class);
        verify(followTaskMapper).insert(captor.capture());
        assertEquals("contract", captor.getValue().getSourceType());
        assertEquals(301L, captor.getValue().getSourceId());
        assertEquals(100000L, ((java.util.List<Map<String, Object>>) result.get("contracts")).get(0).get("amountCent"));
    }

    /**
     * 验证合同到期提醒入口会把到期合同作为可信对象事实触发自动化真实动作。
     */
    @Test
    @SuppressWarnings("unchecked")
    void shouldTriggerContractExpiringAutomationForExpiringContracts() {
        ContractMapper contractMapper = mock(ContractMapper.class);
        FollowTaskMapper followTaskMapper = mock(FollowTaskMapper.class);
        TenantAutomationExecutionService automationExecutionService = mock(TenantAutomationExecutionService.class);
        Contract dueSoon = new Contract(301L, 88L, 501L, 901L, null, "HT-001", "年度服务合同",
                100000L, null, null, LocalDate.now().plusDays(6), "active", 10L);
        when(contractMapper.selectList(any(QueryWrapper.class))).thenReturn(Arrays.asList(dueSoon));
        TenantContractRenewalService service = new TenantContractRenewalService(provider(contractMapper),
                provider(followTaskMapper), missingProvider(), missingProvider(), missingProvider());
        service.setAutomationExecutionService(automationExecutionService);

        service.createRenewalFollowTasks(88L, 10L);

        verify(automationExecutionService).executeObjectTriggeredRules(eq(88L), eq(10L),
                eq("contract_expiring"), eq("contract"), eq(301L), anyMap());
    }

    /**
     * 验证从合同创建续约商机时继承客户、金额和当前租户边界。
     */
    @Test
    @SuppressWarnings("unchecked")
    void shouldCreateRenewalOpportunityFromContract() {
        ContractMapper contractMapper = mock(ContractMapper.class);
        OpportunityMapper opportunityMapper = mock(OpportunityMapper.class);
        Contract contract = new Contract(301L, 88L, 501L, 901L, null, "HT-001", "年度服务合同",
                100000L, null, null, LocalDate.now().plusDays(6), "active", 10L);
        when(contractMapper.selectOne(any(QueryWrapper.class))).thenReturn(contract);
        TenantContractRenewalService service = new TenantContractRenewalService(provider(contractMapper),
                missingProvider(), provider(opportunityMapper), missingProvider(), missingProvider());

        Map<String, Object> result = service.createRenewalOpportunity(88L, 10L, 301L);

        assertEquals(301L, result.get("sourceContractId"));
        ArgumentCaptor<Opportunity> captor = ArgumentCaptor.forClass(Opportunity.class);
        verify(opportunityMapper).insert(captor.capture());
        assertEquals(88L, captor.getValue().getTenantId());
        assertEquals(501L, captor.getValue().getCustomerId());
        assertEquals(100000, captor.getValue().getAmountCent());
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
}
