package com.aicode.saas;

import com.aicode.saas.module.crm.model.Customer;
import com.aicode.saas.module.crm.model.Contact;
import com.aicode.saas.module.crm.model.Lead;
import com.aicode.saas.module.crm.model.LeadFollowRecord;
import com.aicode.saas.module.crm.model.MemberSalesTarget;
import com.aicode.saas.module.billing.model.Order;
import com.aicode.saas.module.billing.model.Subscription;
import com.aicode.saas.module.tenant.model.TenantMember;
import com.aicode.saas.service.TenantScopedQueryFactory;
import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import org.junit.jupiter.api.Test;

import java.util.Arrays;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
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
     * 验证联系人查询会同时绑定当前租户和客户编号，避免同编号客户跨租户串读联系人。
     */
    @Test
    void shouldCreateTenantScopedContactQuery() {
        QueryWrapper<Contact> query = TenantScopedQueryFactory.forTenant(88L)
                .contactQuery(901L);

        String sqlSegment = query.getSqlSegment();
        assertTrue(sqlSegment.contains("tenant_id"));
        assertTrue(sqlSegment.contains("customer_id"));
        assertTrue(query.getParamNameValuePairs().containsValue(88L));
        assertTrue(query.getParamNameValuePairs().containsValue(901L));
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

    /**
     * 验证成员查询由统一工厂创建时会先绑定当前租户编号。
     */
    @Test
    void shouldCreateTenantScopedMemberQuery() {
        QueryWrapper<TenantMember> query = TenantScopedQueryFactory.forTenant(88L)
                .tenantMemberQuery()
                .eq("user_id", 10L);

        String sqlSegment = query.getSqlSegment();
        assertTrue(sqlSegment.contains("tenant_id"));
        assertTrue(sqlSegment.contains("user_id"));
        assertTrue(query.getParamNameValuePairs().containsValue(88L));
        assertTrue(query.getParamNameValuePairs().containsValue(10L));
    }

    /**
     * 验证成员销售目标查询由统一工厂创建时会先绑定当前租户编号。
     */
    @Test
    void shouldCreateTenantScopedMemberSalesTargetQuery() {
        QueryWrapper<MemberSalesTarget> query = TenantScopedQueryFactory.forTenant(88L)
                .memberSalesTargetQuery()
                .eq("owner_user_id", 10L)
                .eq("target_month", "2026-05");

        String sqlSegment = query.getSqlSegment();
        assertTrue(sqlSegment.contains("tenant_id"));
        assertTrue(sqlSegment.contains("owner_user_id"));
        assertTrue(sqlSegment.contains("target_month"));
        assertTrue(query.getParamNameValuePairs().containsValue(88L));
        assertTrue(query.getParamNameValuePairs().containsValue(10L));
        assertTrue(query.getParamNameValuePairs().containsValue("2026-05"));
    }

    /**
     * 验证订单查询由统一工厂创建时会先绑定当前租户编号。
     */
    @Test
    void shouldCreateTenantScopedOrderQuery() {
        QueryWrapper<Order> query = TenantScopedQueryFactory.forTenant(88L)
                .orderQuery()
                .eq("order_no", "SO-1001");

        String sqlSegment = query.getSqlSegment();
        assertTrue(sqlSegment.contains("tenant_id"));
        assertTrue(sqlSegment.contains("order_no"));
        assertTrue(query.getParamNameValuePairs().containsValue(88L));
        assertTrue(query.getParamNameValuePairs().containsValue("SO-1001"));
    }

    /**
     * 验证订阅查询由统一工厂创建时会先绑定当前租户编号。
     */
    @Test
    void shouldCreateTenantScopedSubscriptionQuery() {
        QueryWrapper<Subscription> query = TenantScopedQueryFactory.forTenant(88L)
                .subscriptionQuery()
                .eq("status", "active");

        String sqlSegment = query.getSqlSegment();
        assertTrue(sqlSegment.contains("tenant_id"));
        assertTrue(sqlSegment.contains("status"));
        assertTrue(query.getParamNameValuePairs().containsValue(88L));
        assertTrue(query.getParamNameValuePairs().containsValue("active"));
    }

    /**
     * 验证租户编号必须以精确等值参数绑定，避免后续查询改成字符串包含或模糊匹配导致 88 误命中 889。
     */
    @Test
    void shouldBindTenantIdWithExactEqualityInsteadOfStringMatching() {
        QueryWrapper<Customer> query = TenantScopedQueryFactory.forTenant(88L)
                .customerQuery()
                .like("name", "tenantId=889 客户");

        String sqlSegment = query.getSqlSegment();
        assertTrue(sqlSegment.contains("tenant_id ="));
        assertFalse(sqlSegment.contains("tenant_id LIKE"));
        assertEquals(1, query.getParamNameValuePairs().values().stream()
                .filter(value -> Long.valueOf(88L).equals(value))
                .count());
        assertFalse(query.getParamNameValuePairs().containsValue(889L));
    }

    /**
     * 验证统一工厂可把服务端解析出的负责人集合追加为数据范围条件。
     */
    @Test
    void shouldApplyOwnerDataScopeWithMultipleOwners() {
        QueryWrapper<Customer> query = TenantScopedQueryFactory.forTenant(88L)
                .customerQueryWithOwners(Arrays.asList(10L, 11L, 12L));

        String sqlSegment = query.getSqlSegment();
        assertTrue(sqlSegment.contains("tenant_id"));
        assertTrue(sqlSegment.contains("owner_user_id"));
        assertTrue(sqlSegment.contains("IN"));
        assertTrue(query.getParamNameValuePairs().containsValue(88L));
        assertTrue(query.getParamNameValuePairs().containsValue(10L));
        assertTrue(query.getParamNameValuePairs().containsValue(11L));
        assertTrue(query.getParamNameValuePairs().containsValue(12L));
    }
}
