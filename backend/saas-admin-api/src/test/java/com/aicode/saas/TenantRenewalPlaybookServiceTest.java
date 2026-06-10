package com.aicode.saas;

import com.aicode.saas.module.audit.mapper.AuditLogMapper;
import com.aicode.saas.module.crm.mapper.CustomerLifecycleHistoryMapper;
import com.aicode.saas.module.crm.mapper.CustomerMapper;
import com.aicode.saas.module.crm.mapper.FollowTaskMapper;
import com.aicode.saas.module.crm.model.Customer;
import com.aicode.saas.module.crm.model.FollowTask;
import com.aicode.saas.service.TenantRenewalPlaybookService;
import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import com.baomidou.mybatisplus.core.conditions.update.UpdateWrapper;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.ObjectProvider;

import java.util.Arrays;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * 续约 playbook 服务测试，验证阶段推进、动作清单、批量任务和时间线写入。
 */
class TenantRenewalPlaybookServiceTest {

    /**
     * 验证按风险客户生成续约动作清单并批量创建站内待办。
     */
    @Test
    @SuppressWarnings("unchecked")
    void shouldCreateRenewalPlaybookTasksForRiskCustomers() {
        CustomerMapper customerMapper = mock(CustomerMapper.class);
        FollowTaskMapper followTaskMapper = mock(FollowTaskMapper.class);
        when(customerMapper.selectList(any(QueryWrapper.class))).thenReturn(Arrays.asList(
                customer(501L, 88L, 20L, "risk"),
                customer(502L, 88L, 21L, "active"),
                customer(503L, 99L, 20L, "risk")
        ));
        when(followTaskMapper.insert(any(FollowTask.class))).thenReturn(1);
        TenantRenewalPlaybookService service = new TenantRenewalPlaybookService(provider(customerMapper),
                provider(followTaskMapper), missingProvider(), missingProvider());

        Map<String, Object> result = service.createPlaybookTasks(88L, 10L, "tenant_admin",
                map("riskLevel", "high", "ownerUserId", 20L));

        assertEquals(1, result.get("createdTaskCount"));
        assertEquals(4, ((List<?>) result.get("actionChecklist")).size());
        verify(followTaskMapper, times(4)).insert(any(FollowTask.class));
    }

    /**
     * 验证客户成功阶段推进会更新客户生命周期并写入时间线和审计。
     */
    @Test
    @SuppressWarnings("unchecked")
    void shouldAdvanceCustomerSuccessStageWithTimeline() {
        CustomerMapper customerMapper = mock(CustomerMapper.class);
        CustomerLifecycleHistoryMapper lifecycleHistoryMapper = mock(CustomerLifecycleHistoryMapper.class);
        AuditLogMapper auditLogMapper = mock(AuditLogMapper.class);
        when(customerMapper.selectOne(any(QueryWrapper.class))).thenReturn(customer(501L, 88L, 20L, "active"));
        when(customerMapper.update(isNull(), any(UpdateWrapper.class))).thenReturn(1);
        TenantRenewalPlaybookService service = new TenantRenewalPlaybookService(provider(customerMapper),
                missingProvider(), provider(lifecycleHistoryMapper), provider(auditLogMapper));

        Map<String, Object> result = service.advanceSuccessStage(88L, 10L, "tenant_admin", 501L,
                "renewal_review", "续约风险复盘");

        assertEquals("renewal_review", result.get("lifecycleStage"));
        verify(lifecycleHistoryMapper).insert(any());
        verify(auditLogMapper).insert(any());
    }

    private Customer customer(Long id, Long tenantId, Long ownerUserId, String lifecycleStage) {
        Customer customer = new Customer(id, tenantId, "客户" + id, ownerUserId, null, "联系人");
        customer.updateProfile("软件", "华东", "100人", "enterprise", lifecycleStage,
                "manual", null, "unknown");
        return customer;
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
