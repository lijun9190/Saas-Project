package com.aicode.saas;

import com.aicode.saas.module.crm.mapper.CustomerMapper;
import com.aicode.saas.module.crm.mapper.LeadMapper;
import com.aicode.saas.module.crm.model.Customer;
import com.aicode.saas.module.crm.model.Lead;
import com.aicode.saas.service.TenantBulkOperationService;
import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import com.baomidou.mybatisplus.core.conditions.update.UpdateWrapper;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.beans.factory.ObjectProvider;

import java.util.Arrays;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * 租户批量操作服务测试，验证批量更新逐条返回结果并坚持租户边界。
 */
class TenantBulkOperationServiceTest {

    /**
     * 验证批量客户负责人更新会对跨租户客户返回失败原因，不中断其他客户。
     */
    @Test
    @SuppressWarnings("unchecked")
    void shouldBatchAssignCustomersWithPerRowResult() {
        CustomerMapper customerMapper = mock(CustomerMapper.class);
        LeadMapper leadMapper = mock(LeadMapper.class);
        when(customerMapper.selectOne(any(QueryWrapper.class)))
                .thenReturn(new Customer(301L, 88L, "A客户", 20L, null, "张三"))
                .thenReturn(null);
        when(customerMapper.update(any(), any(UpdateWrapper.class))).thenReturn(1);
        TenantBulkOperationService service = new TenantBulkOperationService(provider(customerMapper), provider(leadMapper));

        Map<String, Object> result = service.batchAssignCustomers(88L, Arrays.asList(301L, 302L), 30L);

        assertEquals(1, result.get("successCount"));
        assertEquals(1, result.get("failureCount"));
        List<Map<String, Object>> rows = (List<Map<String, Object>>) result.get("results");
        assertEquals(false, rows.get(1).get("success"));
        ArgumentCaptor<UpdateWrapper<Customer>> captor = ArgumentCaptor.forClass(UpdateWrapper.class);
        verify(customerMapper).update(any(), captor.capture());
        assertEquals(true, captor.getValue().getSqlSegment().contains("tenant_id"));
        assertEquals(true, captor.getValue().getSqlSegment().contains("id"));
        assertEquals(true, captor.getValue().getSqlSet().contains("owner_user_id"));
    }

    /**
     * 验证批量线索状态更新只更新当前租户线索，并逐条保留失败信息。
     */
    @Test
    @SuppressWarnings("unchecked")
    void shouldBatchUpdateLeadStatusWithinTenant() {
        CustomerMapper customerMapper = mock(CustomerMapper.class);
        LeadMapper leadMapper = mock(LeadMapper.class);
        when(leadMapper.selectOne(any(QueryWrapper.class)))
                .thenReturn(new Lead(401L, 88L, "A线索", "官网", 20L))
                .thenReturn(null);
        when(leadMapper.update(any(), any(UpdateWrapper.class))).thenReturn(1);
        TenantBulkOperationService service = new TenantBulkOperationService(provider(customerMapper), provider(leadMapper));

        Map<String, Object> result = service.batchUpdateLeadStatus(88L, Arrays.asList(401L, 402L), "qualified");

        assertEquals(1, result.get("successCount"));
        List<Map<String, Object>> rows = (List<Map<String, Object>>) result.get("results");
        assertEquals("线索不存在或不属于当前租户", rows.get(1).get("reason"));
        ArgumentCaptor<UpdateWrapper<Lead>> captor = ArgumentCaptor.forClass(UpdateWrapper.class);
        verify(leadMapper).update(any(), captor.capture());
        assertEquals(true, captor.getValue().getSqlSegment().contains("tenant_id"));
        assertEquals(true, captor.getValue().getSqlSet().contains("status"));
    }

    /**
     * 验证批量清洗会统一客户联系人空白、手机号分隔符和优先级字段。
     */
    @Test
    @SuppressWarnings("unchecked")
    void shouldBatchCleanCustomerContactFields() {
        CustomerMapper customerMapper = mock(CustomerMapper.class);
        LeadMapper leadMapper = mock(LeadMapper.class);
        Customer customer = new Customer(301L, 88L, " A客户 ", 20L, null, " 张 三 ");
        customer.updatePriority("unknown");
        when(customerMapper.selectOne(any(QueryWrapper.class))).thenReturn(customer);
        when(customerMapper.update(any(), any(UpdateWrapper.class))).thenReturn(1);
        TenantBulkOperationService service = new TenantBulkOperationService(provider(customerMapper), provider(leadMapper));

        Map<String, Object> result = service.batchCleanCustomers(88L, Arrays.asList(301L));

        assertEquals(1, result.get("successCount"));
        ArgumentCaptor<UpdateWrapper<Customer>> captor = ArgumentCaptor.forClass(UpdateWrapper.class);
        verify(customerMapper).update(any(), captor.capture());
        assertEquals(true, captor.getValue().getSqlSet().contains("name"));
        assertEquals(true, captor.getValue().getSqlSet().contains("contact_name"));
        assertEquals(true, captor.getValue().getSqlSet().contains("priority"));
    }

    @SuppressWarnings("unchecked")
    private <T> ObjectProvider<T> provider(T value) {
        ObjectProvider<T> provider = mock(ObjectProvider.class);
        when(provider.getIfAvailable()).thenReturn(value);
        return provider;
    }
}
