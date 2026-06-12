package com.aicode.saas;

import com.aicode.saas.module.audit.mapper.AuditLogMapper;
import com.aicode.saas.module.crm.mapper.CustomerMapper;
import com.aicode.saas.module.crm.mapper.LeadMapper;
import com.aicode.saas.module.crm.mapper.OpportunityMapper;
import com.aicode.saas.module.crm.mapper.RecycleBinRecordMapper;
import com.aicode.saas.module.crm.model.Customer;
import com.aicode.saas.module.crm.model.Opportunity;
import com.aicode.saas.module.crm.model.RecycleBinRecord;
import com.aicode.saas.service.TenantRecycleBinService;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.beans.factory.ObjectProvider;

import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * 租户回收站服务测试，验证真实对象恢复、关联依赖和覆盖冲突。
 */
class TenantRecycleBinServiceTest {

    /**
     * 验证客户快照会重建客户主记录，再把回收站记录标记为已恢复。
     */
    @Test
    void shouldRestoreCustomerFromSnapshot() {
        RecycleBinRecordMapper recycleMapper = mock(RecycleBinRecordMapper.class);
        CustomerMapper customerMapper = mock(CustomerMapper.class);
        RecycleBinRecord record = new RecycleBinRecord(9L, 88L, "customer", 301L,
                "{\"customerNo\":\"C-301\",\"name\":\"示例客户\",\"ownerUserId\":20}", 20L);
        when(recycleMapper.selectOne(any())).thenReturn(record);
        when(customerMapper.selectById(301L)).thenReturn(null);
        when(customerMapper.insert(any(Customer.class))).thenReturn(1);
        TenantRecycleBinService service = service(recycleMapper, customerMapper,
                mock(LeadMapper.class), mock(OpportunityMapper.class));

        Map<String, Object> result = service.restore(88L, 30L, 9L);

        assertEquals(true, result.get("restored"));
        ArgumentCaptor<Customer> customerCaptor = ArgumentCaptor.forClass(Customer.class);
        verify(customerMapper).insert(customerCaptor.capture());
        assertEquals("C-301", customerCaptor.getValue().getCustomerNo());
        verify(recycleMapper).updateById(record);
    }

    /**
     * 验证同编号业务对象已存在时阻止覆盖，回收站记录保持待恢复。
     */
    @Test
    void shouldRejectExistingCustomerConflict() {
        RecycleBinRecordMapper recycleMapper = mock(RecycleBinRecordMapper.class);
        CustomerMapper customerMapper = mock(CustomerMapper.class);
        RecycleBinRecord record = new RecycleBinRecord(9L, 88L, "customer", 301L,
                "{\"customerNo\":\"C-301\",\"name\":\"示例客户\"}", 20L);
        when(recycleMapper.selectOne(any())).thenReturn(record);
        when(customerMapper.selectById(301L)).thenReturn(new Customer());
        TenantRecycleBinService service = service(recycleMapper, customerMapper,
                mock(LeadMapper.class), mock(OpportunityMapper.class));

        assertThrows(IllegalStateException.class, () -> service.restore(88L, 30L, 9L));
        verify(recycleMapper, never()).updateById(record);
    }

    /**
     * 验证商机恢复要求关联客户仍存在，避免生成无主商机。
     */
    @Test
    void shouldRejectOpportunityWhenCustomerMissing() {
        RecycleBinRecordMapper recycleMapper = mock(RecycleBinRecordMapper.class);
        CustomerMapper customerMapper = mock(CustomerMapper.class);
        OpportunityMapper opportunityMapper = mock(OpportunityMapper.class);
        RecycleBinRecord record = new RecycleBinRecord(10L, 88L, "opportunity", 501L,
                "{\"customerId\":301,\"name\":\"续费商机\",\"amountCent\":1000}", 20L);
        when(recycleMapper.selectOne(any())).thenReturn(record);
        when(opportunityMapper.selectById(501L)).thenReturn(null);
        when(customerMapper.selectOne(any())).thenReturn(null);
        TenantRecycleBinService service = service(recycleMapper, customerMapper,
                mock(LeadMapper.class), opportunityMapper);

        assertThrows(IllegalStateException.class, () -> service.restore(88L, 30L, 10L));
        verify(opportunityMapper, never()).insert(any(Opportunity.class));
    }

    private TenantRecycleBinService service(RecycleBinRecordMapper recycleMapper, CustomerMapper customerMapper,
                                            LeadMapper leadMapper, OpportunityMapper opportunityMapper) {
        return new TenantRecycleBinService(provider(recycleMapper), provider(customerMapper),
                provider(leadMapper), provider(opportunityMapper), provider(mock(AuditLogMapper.class)));
    }

    @SuppressWarnings("unchecked")
    private <T> ObjectProvider<T> provider(T value) {
        ObjectProvider<T> provider = mock(ObjectProvider.class);
        when(provider.getIfAvailable()).thenReturn(value);
        return provider;
    }
}
