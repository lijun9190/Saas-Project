package com.aicode.saas;

import com.aicode.saas.module.audit.mapper.AuditLogMapper;
import com.aicode.saas.module.crm.mapper.CustomerMapper;
import com.aicode.saas.module.crm.mapper.CustomerRelationshipMapper;
import com.aicode.saas.module.crm.model.Customer;
import com.aicode.saas.module.crm.model.CustomerRelationship;
import com.aicode.saas.service.TenantCustomerRelationshipImportService;
import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.ObjectProvider;

import java.util.Arrays;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * 客户关系导入服务测试，验证 CSV 预览、错误下载和审计写入。
 */
class TenantCustomerRelationshipImportServiceTest {

    /**
     * 验证导入预览能识别不存在客户和层级循环。
     */
    @Test
    @SuppressWarnings("unchecked")
    void shouldPreviewRelationshipCsvErrors() {
        CustomerMapper customerMapper = mock(CustomerMapper.class);
        when(customerMapper.selectList(any(QueryWrapper.class))).thenReturn(Arrays.asList(
                customer(1L, "集团"), customer(2L, "子公司")
        ));
        TenantCustomerRelationshipImportService service = new TenantCustomerRelationshipImportService(
                provider(customerMapper), missingProvider(), missingProvider());
        String csv = "类型,来源客户ID,目标客户ID,关系类型,备注\n"
                + "层级,1,2,parent,有效\n"
                + "关系,1,9,partner,缺失客户\n"
                + "层级,2,1,parent,循环";

        Map<String, Object> preview = service.preview(88L, csv);

        assertEquals(1, preview.get("validCount"));
        assertEquals(2, preview.get("errorCount"));
        assertTrue(service.errorCsv(preview).contains("引用客户不存在"));
        assertTrue(service.errorCsv(preview).contains("客户层级存在循环"));
    }

    /**
     * 验证确认导入会写入客户关系并记录租户审计。
     */
    @Test
    @SuppressWarnings("unchecked")
    void shouldImportValidRelationshipWithAudit() {
        CustomerMapper customerMapper = mock(CustomerMapper.class);
        CustomerRelationshipMapper relationshipMapper = mock(CustomerRelationshipMapper.class);
        AuditLogMapper auditLogMapper = mock(AuditLogMapper.class);
        when(customerMapper.selectList(any(QueryWrapper.class))).thenReturn(Arrays.asList(
                customer(1L, "集团"), customer(2L, "渠道")
        ));
        TenantCustomerRelationshipImportService service = new TenantCustomerRelationshipImportService(
                provider(customerMapper), provider(relationshipMapper), provider(auditLogMapper));

        Map<String, Object> result = service.importRelationships(88L, 10L,
                "类型,来源客户ID,目标客户ID,关系类型,备注\n关系,1,2,channel,渠道合作");

        assertEquals(1, result.get("importedCount"));
        verify(relationshipMapper).insert(any(CustomerRelationship.class));
        verify(auditLogMapper).insert(any());
    }

    private Customer customer(Long id, String name) {
        return new Customer(id, 88L, name, 10L, null, "联系人");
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
