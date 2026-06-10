package com.aicode.saas;

import com.aicode.saas.module.crm.mapper.CustomerCollaboratorMapper;
import com.aicode.saas.module.crm.mapper.CustomerMapper;
import com.aicode.saas.module.crm.model.Customer;
import com.aicode.saas.module.crm.model.CustomerCollaborator;
import com.aicode.saas.service.TenantCustomerCollaboratorService;
import com.aicode.saas.service.TenantCustomerObjectAccessService;
import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.beans.factory.ObjectProvider;

import java.util.Collections;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.when;

/**
 * 租户客户协作人服务测试，验证负责人外的协作成员可被单独授权读取或跟进客户。
 */
class TenantCustomerCollaboratorServiceTest {

    /**
     * 无客户写权限时不得通过伪造 customerId 授予协作人。
     */
    @Test
    void shouldRejectCollaboratorWriteOutsideCustomerScope() {
        CustomerCollaboratorMapper collaboratorMapper = mock(CustomerCollaboratorMapper.class);
        TenantCustomerObjectAccessService accessService = mock(TenantCustomerObjectAccessService.class);
        doThrow(new IllegalArgumentException("客户不存在或无权操作"))
                .when(accessService).requireWritableCustomer(88L, 30L, "member", 501L);
        TenantCustomerCollaboratorService service = new TenantCustomerCollaboratorService(
                provider(mock(CustomerMapper.class)), provider(collaboratorMapper));
        service.setCustomerObjectAccessService(accessService);

        org.junit.jupiter.api.Assertions.assertThrows(IllegalArgumentException.class,
                () -> service.addCollaborator(88L, 30L, "member", 501L,
                        map("userId", 40L, "permission", "follow")));

        verify(collaboratorMapper, never()).insert(any(CustomerCollaborator.class));
    }

    /**
     * 验证新增客户协作人会校验客户租户归属，并写入只读/跟进权限而不是负责人权限。
     */
    @Test
    @SuppressWarnings("unchecked")
    void shouldAddCustomerCollaboratorWithinTenant() {
        CustomerMapper customerMapper = mock(CustomerMapper.class);
        CustomerCollaboratorMapper collaboratorMapper = mock(CustomerCollaboratorMapper.class);
        when(customerMapper.selectOne(any(QueryWrapper.class))).thenReturn(new Customer(501L, 88L,
                "上海样例客户", 20L, null, "张三"));
        when(collaboratorMapper.selectCount(any(QueryWrapper.class))).thenReturn(0L);
        TenantCustomerCollaboratorService service = new TenantCustomerCollaboratorService(
                provider(customerMapper), provider(collaboratorMapper));

        Map<String, Object> row = service.addCollaborator(88L, 10L, "tenant_admin", 501L, map(
                "userId", 30L,
                "permission", "follow"
        ));

        assertEquals(30L, row.get("userId"));
        assertEquals("follow", row.get("permission"));
        ArgumentCaptor<CustomerCollaborator> captor = ArgumentCaptor.forClass(CustomerCollaborator.class);
        verify(collaboratorMapper).insert(captor.capture());
        assertEquals(88L, captor.getValue().getTenantId());
        assertEquals(501L, captor.getValue().getCustomerId());
        assertEquals(30L, captor.getValue().getUserId());
    }

    /**
     * 验证客户协作人列表只返回当前客户下 active 协作关系，供客户详情展示协作成员。
     */
    @Test
    @SuppressWarnings("unchecked")
    void shouldListActiveCustomerCollaborators() {
        CustomerMapper customerMapper = mock(CustomerMapper.class);
        CustomerCollaboratorMapper collaboratorMapper = mock(CustomerCollaboratorMapper.class);
        when(customerMapper.selectOne(any(QueryWrapper.class))).thenReturn(new Customer(501L, 88L,
                "上海样例客户", 20L, null, "张三"));
        when(collaboratorMapper.selectList(any(QueryWrapper.class))).thenReturn(Collections.singletonList(
                new CustomerCollaborator(1L, 88L, 501L, 30L, "read", 10L)
        ));
        TenantCustomerCollaboratorService service = new TenantCustomerCollaboratorService(
                provider(customerMapper), provider(collaboratorMapper));

        List<Map<String, Object>> rows = service.customerCollaborators(88L, 10L, "tenant_admin", 501L);

        assertEquals(1, rows.size());
        assertEquals(30L, rows.get(0).get("userId"));
        assertEquals("read", rows.get(0).get("permission"));
    }

    @SuppressWarnings("unchecked")
    private <T> ObjectProvider<T> provider(T value) {
        ObjectProvider<T> provider = mock(ObjectProvider.class);
        when(provider.getIfAvailable()).thenReturn(value);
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
