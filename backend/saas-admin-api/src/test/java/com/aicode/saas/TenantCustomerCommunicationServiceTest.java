package com.aicode.saas;

import com.aicode.saas.module.crm.mapper.CustomerCommunicationMapper;
import com.aicode.saas.module.crm.mapper.CustomerMapper;
import com.aicode.saas.module.crm.model.Customer;
import com.aicode.saas.module.crm.model.CustomerCommunication;
import com.aicode.saas.service.TenantActivitySyncService;
import com.aicode.saas.service.TenantCustomerCommunicationService;
import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.beans.factory.ObjectProvider;

import java.time.LocalDateTime;
import java.util.Arrays;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * 租户客户沟通记录服务测试，验证沟通记录按租户客户边界写入和读取。
 */
class TenantCustomerCommunicationServiceTest {

    /**
     * 验证新增沟通记录会校验客户范围，并写入服务端租户、客户和记录人。
     */
    @Test
    @SuppressWarnings("unchecked")
    void shouldCreateCustomerCommunicationWithinTenantCustomer() {
        CustomerMapper customerMapper = mock(CustomerMapper.class);
        CustomerCommunicationMapper communicationMapper = mock(CustomerCommunicationMapper.class);
        TenantActivitySyncService activitySyncService = mock(TenantActivitySyncService.class);
        when(customerMapper.selectOne(any(QueryWrapper.class)))
                .thenReturn(new Customer(501L, 88L, "未来客户", 10L, null, "陈总"));
        TenantCustomerCommunicationService service = new TenantCustomerCommunicationService(
                provider(customerMapper), provider(communicationMapper));
        service.setTenantActivitySyncService(activitySyncService);

        Map<String, Object> row = service.createCommunication(88L, 10L, "member", 501L, map(
                "communicationType", "phone",
                "content", "电话确认预算",
                "communicatedAt", "2026-05-30T10:30:00"
        ));

        assertEquals("phone", row.get("communicationType"));
        assertEquals("电话确认预算", row.get("content"));
        ArgumentCaptor<CustomerCommunication> captor = ArgumentCaptor.forClass(CustomerCommunication.class);
        verify(communicationMapper).insert(captor.capture());
        assertEquals(88L, captor.getValue().getTenantId());
        assertEquals(501L, captor.getValue().getCustomerId());
        assertEquals(10L, captor.getValue().getActorUserId());
        verify(activitySyncService).syncCustomerCommunication(any(Customer.class), any(CustomerCommunication.class));
    }

    /**
     * 验证沟通记录列表只返回当前租户当前客户记录，并按查询条件绑定租户和客户。
     */
    @Test
    @SuppressWarnings("unchecked")
    void shouldListCustomerCommunicationsWithinTenantCustomer() {
        CustomerMapper customerMapper = mock(CustomerMapper.class);
        CustomerCommunicationMapper communicationMapper = mock(CustomerCommunicationMapper.class);
        when(customerMapper.selectOne(any(QueryWrapper.class)))
                .thenReturn(new Customer(501L, 88L, "未来客户", 10L, null, "陈总"));
        CustomerCommunication valid = new CustomerCommunication(701L, 88L, 501L, "meeting",
                "会议确认合同", 10L, LocalDateTime.of(2026, 5, 30, 9, 0));
        CustomerCommunication foreign = new CustomerCommunication(702L, 99L, 501L, "phone",
                "跨租户沟通", 10L, LocalDateTime.of(2026, 5, 30, 10, 0));
        when(communicationMapper.selectList(any(QueryWrapper.class))).thenReturn(Arrays.asList(valid, foreign));
        TenantCustomerCommunicationService service = new TenantCustomerCommunicationService(
                provider(customerMapper), provider(communicationMapper));

        List<Map<String, Object>> rows = service.communications(88L, 10L, "member", 501L);

        assertEquals(1, rows.size());
        assertEquals("meeting", rows.get(0).get("communicationType"));
        assertTrue(!String.valueOf(rows).contains("跨租户沟通"));
        ArgumentCaptor<QueryWrapper> queryCaptor = ArgumentCaptor.forClass(QueryWrapper.class);
        verify(communicationMapper).selectList(queryCaptor.capture());
        String sql = queryCaptor.getValue().getSqlSegment();
        assertTrue(sql.contains("tenant_id"));
        assertTrue(sql.contains("customer_id"));
    }

    /**
     * 验证沟通类型只允许电话、邮件、会议、IM 和其他。
     */
    @Test
    void shouldRejectUnsupportedCommunicationType() {
        CustomerMapper customerMapper = mock(CustomerMapper.class);
        when(customerMapper.selectOne(any(QueryWrapper.class)))
                .thenReturn(new Customer(501L, 88L, "未来客户", 10L, null, "陈总"));
        TenantCustomerCommunicationService service = new TenantCustomerCommunicationService(
                provider(customerMapper), missingProvider());

        IllegalArgumentException exception = assertThrows(IllegalArgumentException.class,
                () -> service.createCommunication(88L, 10L, "member", 501L, map(
                        "communicationType", "fax",
                        "content", "错误类型"
                )));

        assertEquals("沟通类型只能是 phone、email、meeting、im 或 other", exception.getMessage());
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
        java.util.Map<String, Object> data = new java.util.LinkedHashMap<>();
        for (int i = 0; i < values.length; i += 2) {
            data.put(String.valueOf(values[i]), values[i + 1]);
        }
        return data;
    }
}
