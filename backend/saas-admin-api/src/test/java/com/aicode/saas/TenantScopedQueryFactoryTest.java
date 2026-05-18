package com.aicode.saas;

import com.aicode.saas.module.crm.model.Customer;
import com.aicode.saas.module.crm.model.Lead;
import com.aicode.saas.module.crm.model.LeadFollowRecord;
import com.aicode.saas.service.TenantScopedQueryFactory;
import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * 租户查询封装测试，验证 CRM 查询条件默认携带 tenant_id 边界。
 */
class TenantScopedQueryFactoryTest {

    /**
     * 验证线索查询由统一工厂创建时会先绑定当前租户编号。
     */
    @Test
    void shouldCreateTenantScopedLeadQuery() {
        QueryWrapper<Lead> query = TenantScopedQueryFactory.forTenant(88L)
                .leadQuery()
                .eq("id", 301L);

        String sqlSegment = query.getSqlSegment();
        assertTrue(sqlSegment.contains("tenant_id"));
        assertTrue(sqlSegment.contains("id"));
        assertTrue(query.getParamNameValuePairs().containsValue(88L));
        assertTrue(query.getParamNameValuePairs().containsValue(301L));
    }

    /**
     * 验证客户查询由统一工厂创建时会先绑定当前租户编号。
     */
    @Test
    void shouldCreateTenantScopedCustomerQuery() {
        QueryWrapper<Customer> query = TenantScopedQueryFactory.forTenant(88L)
                .customerQuery()
                .like("name", "未来");

        String sqlSegment = query.getSqlSegment();
        assertTrue(sqlSegment.contains("tenant_id"));
        assertTrue(sqlSegment.contains("name"));
        assertTrue(query.getParamNameValuePairs().containsValue(88L));
        assertTrue(query.getParamNameValuePairs().values().stream()
                .anyMatch(value -> String.valueOf(value).contains("未来")));
    }

    /**
     * 验证跟进记录查询会同时绑定当前租户和线索编号，避免跨租户读取同编号跟进记录。
     */
    @Test
    void shouldCreateTenantScopedLeadFollowRecordQuery() {
        QueryWrapper<LeadFollowRecord> query = TenantScopedQueryFactory.forTenant(88L)
                .leadFollowRecordQuery(301L);

        String sqlSegment = query.getSqlSegment();
        assertTrue(sqlSegment.contains("tenant_id"));
        assertTrue(sqlSegment.contains("lead_id"));
        assertTrue(query.getParamNameValuePairs().containsValue(88L));
        assertTrue(query.getParamNameValuePairs().containsValue(301L));
    }
}
