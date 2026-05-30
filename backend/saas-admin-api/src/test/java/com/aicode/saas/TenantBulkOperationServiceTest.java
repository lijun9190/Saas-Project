package com.aicode.saas;

import com.aicode.saas.module.crm.mapper.CustomerMapper;
import com.aicode.saas.module.crm.mapper.LeadMapper;
import com.aicode.saas.module.crm.model.Customer;
import com.aicode.saas.module.crm.model.Lead;
import com.aicode.saas.service.TenantBulkOperationService;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.beans.factory.ObjectProvider;

import java.util.Arrays;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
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
        when(customerMapper.selectById(301L)).thenReturn(new Customer(301L, 88L, "A客户", 20L, null, "张三"));
        when(customerMapper.selectById(302L)).thenReturn(new Customer(302L, 89L, "B客户", 21L, null, "李四"));
        TenantBulkOperationService service = new TenantBulkOperationService(provider(customerMapper), provider(leadMapper));

        Map<String, Object> result = service.batchAssignCustomers(88L, Arrays.asList(301L, 302L), 30L);

        assertEquals(1, result.get("successCount"));
        assertEquals(1, result.get("failureCount"));
        List<Map<String, Object>> rows = (List<Map<String, Object>>) result.get("results");
        assertEquals(false, rows.get(1).get("success"));
        ArgumentCaptor<Customer> captor = ArgumentCaptor.forClass(Customer.class);
        verify(customerMapper).updateById(captor.capture());
        assertEquals(30L, captor.getValue().getOwnerUserId());
    }

    /**
     * 验证批量线索状态更新只更新当前租户线索，并逐条保留失败信息。
     */
    @Test
    @SuppressWarnings("unchecked")
    void shouldBatchUpdateLeadStatusWithinTenant() {
        CustomerMapper customerMapper = mock(CustomerMapper.class);
        LeadMapper leadMapper = mock(LeadMapper.class);
        when(leadMapper.selectById(401L)).thenReturn(new Lead(401L, 88L, "A线索", "官网", 20L));
        when(leadMapper.selectById(402L)).thenReturn(new Lead(402L, 89L, "B线索", "官网", 21L));
        TenantBulkOperationService service = new TenantBulkOperationService(provider(customerMapper), provider(leadMapper));

        Map<String, Object> result = service.batchUpdateLeadStatus(88L, Arrays.asList(401L, 402L), "qualified");

        assertEquals(1, result.get("successCount"));
        List<Map<String, Object>> rows = (List<Map<String, Object>>) result.get("results");
        assertEquals("线索不存在或不属于当前租户", rows.get(1).get("reason"));
        ArgumentCaptor<Lead> captor = ArgumentCaptor.forClass(Lead.class);
        verify(leadMapper).updateById(captor.capture());
        assertEquals("qualified", captor.getValue().getStatus());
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
        when(customerMapper.selectById(301L)).thenReturn(customer);
        TenantBulkOperationService service = new TenantBulkOperationService(provider(customerMapper), provider(leadMapper));

        Map<String, Object> result = service.batchCleanCustomers(88L, Arrays.asList(301L));

        assertEquals(1, result.get("successCount"));
        ArgumentCaptor<Customer> captor = ArgumentCaptor.forClass(Customer.class);
        verify(customerMapper).updateById(captor.capture());
        assertEquals("A客户", captor.getValue().getName());
        assertEquals("张 三", captor.getValue().getContactName());
        assertEquals("normal", captor.getValue().getPriority());
    }

    @SuppressWarnings("unchecked")
    private <T> ObjectProvider<T> provider(T value) {
        ObjectProvider<T> provider = mock(ObjectProvider.class);
        when(provider.getIfAvailable()).thenReturn(value);
        return provider;
    }
}
