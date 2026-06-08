package com.aicode.saas;

import com.aicode.saas.module.audit.mapper.AuditLogMapper;
import com.aicode.saas.module.audit.model.AuditLog;
import com.aicode.saas.module.billing.mapper.PlanMapper;
import com.aicode.saas.module.billing.mapper.SubscriptionMapper;
import com.aicode.saas.module.billing.mapper.EntitlementUsageMapper;
import com.aicode.saas.module.billing.model.EntitlementUsage;
import com.aicode.saas.module.billing.model.Plan;
import com.aicode.saas.module.billing.model.Subscription;
import com.aicode.saas.module.crm.mapper.CustomerMapper;
import com.aicode.saas.module.crm.mapper.LeadMapper;
import com.aicode.saas.module.tenant.mapper.TenantMemberMapper;
import com.aicode.saas.service.PlanEntitlementService;
import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.test.util.ReflectionTestUtils;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Paths;
import java.util.Arrays;
import java.time.LocalDateTime;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.argThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * 套餐权益服务测试，验证租户业务额度和功能开关优先来自真实订阅与套餐表。
 */
class PlanEntitlementServiceTest {

    /**
     * 验证套餐容量统计不再在服务内分散手写 tenant_id 查询条件，统一复用租户查询封装。
     */
    @Test
    void shouldCentralizeCapacityCountQueriesThroughTenantScopedFactory() throws Exception {
        String source = new String(Files.readAllBytes(Paths.get(
                "src/main/java/com/aicode/saas/service/PlanEntitlementService.java")),
                StandardCharsets.UTF_8);

        assertFalse(source.contains("new QueryWrapper<Customer>().eq(\"tenant_id\", tenantId)"));
        assertFalse(source.contains("new QueryWrapper<TenantMember>().eq(\"tenant_id\", tenantId)"));
        assertFalse(source.contains("new QueryWrapper<Lead>().eq(\"tenant_id\", tenantId)"));
        assertTrue(source.contains("TenantScopedQueryFactory.forTenant(tenantId)"));
    }

    /**
     * 验证服务按服务端传入的租户编号查询当前 active 订阅，并汇总套餐额度、客户用量和成员用量。
     */
    @Test
    @SuppressWarnings("unchecked")
    void shouldLoadCurrentTenantEntitlementFromSubscriptionAndPlanMappers() {
        SubscriptionMapper subscriptionMapper = mock(SubscriptionMapper.class);
        PlanMapper planMapper = mock(PlanMapper.class);
        CustomerMapper customerMapper = mock(CustomerMapper.class);
        LeadMapper leadMapper = mock(LeadMapper.class);
        TenantMemberMapper tenantMemberMapper = mock(TenantMemberMapper.class);
        when(subscriptionMapper.selectOne(any(QueryWrapper.class))).thenReturn(new Subscription(1L, 88L, "basic", "manual"));
        when(planMapper.selectById("basic")).thenReturn(new Plan("basic", "基础版", 9900, 20, 500, 2000,
                true, false, 20, 3, "basic"));
        when(customerMapper.selectCount(any(QueryWrapper.class))).thenReturn(19L);
        when(leadMapper.selectCount(any(QueryWrapper.class))).thenReturn(120L);
        when(tenantMemberMapper.selectCount(any(QueryWrapper.class))).thenReturn(3L);
        PlanEntitlementService service = new PlanEntitlementService(provider(subscriptionMapper), provider(planMapper),
                provider(customerMapper), provider(leadMapper), provider(tenantMemberMapper), null);

        PlanEntitlementService.PlanEntitlement entitlement = service.currentEntitlement(88L);

        assertEquals(88L, entitlement.getTenantId());
        assertEquals("basic", entitlement.getPlanCode());
        assertEquals("基础版", entitlement.getPlanName());
        assertEquals(500, entitlement.getCustomerLimit());
        assertEquals(19L, entitlement.getCustomerUsage());
        assertEquals(2000, entitlement.getLeadLimit());
        assertEquals(120L, entitlement.getLeadUsage());
        assertEquals(20, entitlement.getMonthlyExportLimit());
        assertEquals(3, entitlement.getAutomationRuleLimit());
        assertEquals("basic", entitlement.getReportLevel());
        assertEquals(20, entitlement.getMemberLimit());
        assertEquals(3L, entitlement.getMemberUsage());
        assertTrue(entitlement.isExportEnabled());
        assertFalse(entitlement.isAnalyticsEnabled());
    }

    /**
     * 验证套餐容量统计的客户、线索和成员用量都按当前租户精确统计，避免不同租户同名数据互相计数。
     */
    @Test
    @SuppressWarnings("unchecked")
    void shouldCountCapacityUsageWithTenantScopedQueries() {
        SubscriptionMapper subscriptionMapper = mock(SubscriptionMapper.class);
        PlanMapper planMapper = mock(PlanMapper.class);
        CustomerMapper customerMapper = mock(CustomerMapper.class);
        LeadMapper leadMapper = mock(LeadMapper.class);
        TenantMemberMapper tenantMemberMapper = mock(TenantMemberMapper.class);
        when(subscriptionMapper.selectOne(any(QueryWrapper.class))).thenReturn(new Subscription(1L, 88L, "basic", "manual"));
        when(planMapper.selectById("basic")).thenReturn(new Plan("basic", "基础版", 9900, 20, 500, 2000,
                true, false, 20, 3, "basic"));
        when(customerMapper.selectCount(any(QueryWrapper.class))).thenReturn(19L);
        when(leadMapper.selectCount(any(QueryWrapper.class))).thenReturn(120L);
        when(tenantMemberMapper.selectCount(any(QueryWrapper.class))).thenReturn(3L);
        PlanEntitlementService service = new PlanEntitlementService(provider(subscriptionMapper), provider(planMapper),
                provider(customerMapper), provider(leadMapper), provider(tenantMemberMapper), null);

        PlanEntitlementService.PlanEntitlement entitlement = service.currentEntitlement(88L);

        assertEquals(19L, entitlement.getCustomerUsage());
        assertEquals(120L, entitlement.getLeadUsage());
        assertEquals(3L, entitlement.getMemberUsage());
        ArgumentCaptor<QueryWrapper> customerQueryCaptor = ArgumentCaptor.forClass(QueryWrapper.class);
        ArgumentCaptor<QueryWrapper> leadQueryCaptor = ArgumentCaptor.forClass(QueryWrapper.class);
        ArgumentCaptor<QueryWrapper> memberQueryCaptor = ArgumentCaptor.forClass(QueryWrapper.class);
        verify(customerMapper).selectCount(customerQueryCaptor.capture());
        verify(leadMapper).selectCount(leadQueryCaptor.capture());
        verify(tenantMemberMapper).selectCount(memberQueryCaptor.capture());
        assertTenantScopedCountQuery(customerQueryCaptor.getValue(), 88L);
        assertTenantScopedCountQuery(leadQueryCaptor.getValue(), 88L);
        assertTenantScopedCountQuery(memberQueryCaptor.getValue(), 88L);
    }

    /**
     * 验证线索数量达到套餐上限时阻止新增或批量导入，避免线索池绕过套餐容量。
     */
    @Test
    @SuppressWarnings("unchecked")
    void shouldRejectLeadCreationWhenLeadLimitReached() {
        SubscriptionMapper subscriptionMapper = mock(SubscriptionMapper.class);
        PlanMapper planMapper = mock(PlanMapper.class);
        CustomerMapper customerMapper = mock(CustomerMapper.class);
        LeadMapper leadMapper = mock(LeadMapper.class);
        TenantMemberMapper tenantMemberMapper = mock(TenantMemberMapper.class);
        when(subscriptionMapper.selectOne(any(QueryWrapper.class))).thenReturn(new Subscription(12L, 66L, "free", "system_default"));
        when(planMapper.selectById("free")).thenReturn(new Plan("free", "免费版", 0, 3, 20, 50,
                false, false, 0, 0, "none"));
        when(customerMapper.selectCount(any(QueryWrapper.class))).thenReturn(10L);
        when(leadMapper.selectCount(any(QueryWrapper.class))).thenReturn(50L);
        when(tenantMemberMapper.selectCount(any(QueryWrapper.class))).thenReturn(2L);
        PlanEntitlementService service = new PlanEntitlementService(provider(subscriptionMapper), provider(planMapper),
                provider(customerMapper), provider(leadMapper), provider(tenantMemberMapper), null);

        IllegalStateException error = assertThrows(IllegalStateException.class,
                () -> service.ensureLeadCapacity(66L, 1));

        assertEquals("线索容量已达套餐上限", error.getMessage());
    }

    /**
     * 验证月导出次数达到套餐上限时阻止继续导出，并且不改写使用记录。
     */
    @Test
    @SuppressWarnings("unchecked")
    void shouldRejectMonthlyExportWhenExportLimitReached() {
        SubscriptionMapper subscriptionMapper = mock(SubscriptionMapper.class);
        PlanMapper planMapper = mock(PlanMapper.class);
        CustomerMapper customerMapper = mock(CustomerMapper.class);
        LeadMapper leadMapper = mock(LeadMapper.class);
        TenantMemberMapper tenantMemberMapper = mock(TenantMemberMapper.class);
        EntitlementUsageMapper usageMapper = mock(EntitlementUsageMapper.class);
        EntitlementUsage usage = new EntitlementUsage(null, 88L, "export", "2026-05", 20);
        when(subscriptionMapper.selectOne(any(QueryWrapper.class))).thenReturn(new Subscription(13L, 88L, "basic", "manual"));
        when(planMapper.selectById("basic")).thenReturn(new Plan("basic", "基础版", 9900, 20, 500, 2000,
                true, false, 20, 3, "basic"));
        when(customerMapper.selectCount(any(QueryWrapper.class))).thenReturn(18L);
        when(leadMapper.selectCount(any(QueryWrapper.class))).thenReturn(120L);
        when(tenantMemberMapper.selectCount(any(QueryWrapper.class))).thenReturn(4L);
        when(usageMapper.selectOne(any(QueryWrapper.class))).thenReturn(usage);
        PlanEntitlementService service = new PlanEntitlementService(provider(subscriptionMapper), provider(planMapper),
                provider(customerMapper), provider(leadMapper), provider(tenantMemberMapper), null, provider(usageMapper));

        IllegalStateException error = assertThrows(IllegalStateException.class,
                () -> service.consumeMonthlyExportQuota(88L));

        assertEquals("本月导出次数已用完", error.getMessage());
        verify(usageMapper, never()).updateById(any(EntitlementUsage.class));
        verify(usageMapper, never()).insert(any(EntitlementUsage.class));
    }

    /**
     * 验证基础报表套餐不能访问高级报表，老板看板等团队敏感统计必须要求高级等级。
     */
    @Test
    @SuppressWarnings("unchecked")
    void shouldRejectAdvancedReportWhenReportLevelIsBasic() {
        SubscriptionMapper subscriptionMapper = mock(SubscriptionMapper.class);
        PlanMapper planMapper = mock(PlanMapper.class);
        CustomerMapper customerMapper = mock(CustomerMapper.class);
        LeadMapper leadMapper = mock(LeadMapper.class);
        TenantMemberMapper tenantMemberMapper = mock(TenantMemberMapper.class);
        when(subscriptionMapper.selectOne(any(QueryWrapper.class))).thenReturn(new Subscription(14L, 88L, "basic", "manual"));
        when(planMapper.selectById("basic")).thenReturn(new Plan("basic", "基础版", 9900, 20, 500, 2000,
                true, true, 20, 3, "basic"));
        when(customerMapper.selectCount(any(QueryWrapper.class))).thenReturn(18L);
        when(leadMapper.selectCount(any(QueryWrapper.class))).thenReturn(120L);
        when(tenantMemberMapper.selectCount(any(QueryWrapper.class))).thenReturn(4L);
        PlanEntitlementService service = new PlanEntitlementService(provider(subscriptionMapper), provider(planMapper),
                provider(customerMapper), provider(leadMapper), provider(tenantMemberMapper), null, null);

        IllegalStateException error = assertThrows(IllegalStateException.class,
                () -> service.ensureReportAccess(88L, "advanced"));

        assertEquals("当前套餐未开通高级报表", error.getMessage());
    }

    /**
     * 验证客户数达到套餐上限时阻止继续新增，避免 CRM 写入绕过套餐容量控制。
     */
    @Test
    @SuppressWarnings("unchecked")
    void shouldRejectCustomerCreationWhenCustomerLimitReached() {
        SubscriptionMapper subscriptionMapper = mock(SubscriptionMapper.class);
        PlanMapper planMapper = mock(PlanMapper.class);
        CustomerMapper customerMapper = mock(CustomerMapper.class);
        TenantMemberMapper tenantMemberMapper = mock(TenantMemberMapper.class);
        when(subscriptionMapper.selectOne(any(QueryWrapper.class))).thenReturn(new Subscription(2L, 66L, "free", "system_default"));
        when(planMapper.selectById("free")).thenReturn(new Plan("free", "免费版", 0, 3, 20, false, false));
        when(customerMapper.selectCount(any(QueryWrapper.class))).thenReturn(20L);
        when(tenantMemberMapper.selectCount(any(QueryWrapper.class))).thenReturn(2L);
        PlanEntitlementService service = new PlanEntitlementService(provider(subscriptionMapper), provider(planMapper),
                provider(customerMapper), provider(tenantMemberMapper));

        IllegalStateException error = assertThrows(IllegalStateException.class, () -> service.ensureCustomerCapacity(66L));

        assertEquals("客户容量已达套餐上限", error.getMessage());
    }

    /**
     * 验证功能开关由套餐定义控制，后续导出和看板接口可统一复用该校验。
     */
    @Test
    @SuppressWarnings("unchecked")
    void shouldRejectDisabledFeatureByPlanDefinition() {
        SubscriptionMapper subscriptionMapper = mock(SubscriptionMapper.class);
        PlanMapper planMapper = mock(PlanMapper.class);
        CustomerMapper customerMapper = mock(CustomerMapper.class);
        TenantMemberMapper tenantMemberMapper = mock(TenantMemberMapper.class);
        when(subscriptionMapper.selectOne(any(QueryWrapper.class))).thenReturn(new Subscription(3L, 77L, "basic", "manual"));
        when(planMapper.selectById("basic")).thenReturn(new Plan("basic", "基础版", 9900, 20, 500, true, false));
        when(customerMapper.selectCount(any(QueryWrapper.class))).thenReturn(12L);
        when(tenantMemberMapper.selectCount(any(QueryWrapper.class))).thenReturn(4L);
        PlanEntitlementService service = new PlanEntitlementService(provider(subscriptionMapper), provider(planMapper),
                provider(customerMapper), provider(tenantMemberMapper));

        IllegalStateException error = assertThrows(IllegalStateException.class,
                () -> service.ensureFeatureEnabled(77L, "analytics"));

        assertEquals("当前套餐未开通该功能", error.getMessage());
    }

    /**
     * 验证非 active 订阅即使被 Mapper 返回，也不能继续通过权益校验。
     */
    @Test
    @SuppressWarnings("unchecked")
    void shouldRejectExpiredSubscriptionStatus() {
        SubscriptionMapper subscriptionMapper = mock(SubscriptionMapper.class);
        PlanMapper planMapper = mock(PlanMapper.class);
        CustomerMapper customerMapper = mock(CustomerMapper.class);
        TenantMemberMapper tenantMemberMapper = mock(TenantMemberMapper.class);
        Subscription subscription = new Subscription(4L, 88L, "basic", "manual");
        ReflectionTestUtils.setField(subscription, "status", "expired");
        when(subscriptionMapper.selectOne(any(QueryWrapper.class))).thenReturn(subscription);
        when(planMapper.selectById("basic")).thenReturn(new Plan("basic", "基础版", 9900, 20, 500, true, false));
        when(customerMapper.selectCount(any(QueryWrapper.class))).thenReturn(12L);
        when(tenantMemberMapper.selectCount(any(QueryWrapper.class))).thenReturn(4L);
        PlanEntitlementService service = new PlanEntitlementService(provider(subscriptionMapper), provider(planMapper),
                provider(customerMapper), provider(tenantMemberMapper));

        IllegalStateException error = assertThrows(IllegalStateException.class, () -> service.currentEntitlement(88L));

        assertEquals("当前租户订阅已失效", error.getMessage());
    }

    /**
     * 验证缺少 expires_at 前的演示周期兜底：started_at 过早的订阅不能继续享受权益。
     */
    @Test
    @SuppressWarnings("unchecked")
    void shouldRejectSubscriptionStartedBeforeDemoCycle() {
        SubscriptionMapper subscriptionMapper = mock(SubscriptionMapper.class);
        PlanMapper planMapper = mock(PlanMapper.class);
        CustomerMapper customerMapper = mock(CustomerMapper.class);
        TenantMemberMapper tenantMemberMapper = mock(TenantMemberMapper.class);
        Subscription subscription = new Subscription(5L, 88L, "basic", "manual");
        ReflectionTestUtils.setField(subscription, "startedAt", LocalDateTime.now().minusDays(31));
        ReflectionTestUtils.setField(subscription, "expiresAt", null);
        ReflectionTestUtils.setField(subscription, "endedAt", null);
        when(subscriptionMapper.selectOne(any(QueryWrapper.class))).thenReturn(subscription);
        when(planMapper.selectById("basic")).thenReturn(new Plan("basic", "基础版", 9900, 20, 500, true, false));
        when(customerMapper.selectCount(any(QueryWrapper.class))).thenReturn(12L);
        when(tenantMemberMapper.selectCount(any(QueryWrapper.class))).thenReturn(4L);
        PlanEntitlementService service = new PlanEntitlementService(provider(subscriptionMapper), provider(planMapper),
                provider(customerMapper), provider(tenantMemberMapper));

        IllegalStateException error = assertThrows(IllegalStateException.class, () -> service.currentEntitlement(88L));

        assertEquals("当前租户订阅已过期，请续费后继续使用", error.getMessage());
    }

    /**
     * 验证正式到期字段优先于 started_at，历史开始时间较早但 expires_at 未到期时仍应允许使用。
     */
    @Test
    @SuppressWarnings("unchecked")
    void shouldPreferExpiresAtOverStartedAtWhenSubscriptionStillValid() {
        SubscriptionMapper subscriptionMapper = mock(SubscriptionMapper.class);
        PlanMapper planMapper = mock(PlanMapper.class);
        CustomerMapper customerMapper = mock(CustomerMapper.class);
        TenantMemberMapper tenantMemberMapper = mock(TenantMemberMapper.class);
        Subscription subscription = new Subscription(6L, 88L, "basic", "manual");
        ReflectionTestUtils.setField(subscription, "startedAt", LocalDateTime.now().minusDays(90));
        ReflectionTestUtils.setField(subscription, "expiresAt", LocalDateTime.now().plusDays(5));
        when(subscriptionMapper.selectOne(any(QueryWrapper.class))).thenReturn(subscription);
        when(planMapper.selectById("basic")).thenReturn(new Plan("basic", "基础版", 9900, 20, 500, true, false));
        when(customerMapper.selectCount(any(QueryWrapper.class))).thenReturn(12L);
        when(tenantMemberMapper.selectCount(any(QueryWrapper.class))).thenReturn(4L);
        PlanEntitlementService service = new PlanEntitlementService(provider(subscriptionMapper), provider(planMapper),
                provider(customerMapper), provider(tenantMemberMapper));

        PlanEntitlementService.PlanEntitlement entitlement = service.currentEntitlement(88L);

        assertEquals("basic", entitlement.getPlanCode());
    }

    /**
     * 验证正式 expires_at 已过期时立即拒绝权益，即使 started_at 仍处于 30 天过渡兜底窗口内。
     */
    @Test
    @SuppressWarnings("unchecked")
    void shouldRejectSubscriptionExpiredByExpiresAtEvenWhenStartedAtIsRecent() {
        SubscriptionMapper subscriptionMapper = mock(SubscriptionMapper.class);
        PlanMapper planMapper = mock(PlanMapper.class);
        CustomerMapper customerMapper = mock(CustomerMapper.class);
        TenantMemberMapper tenantMemberMapper = mock(TenantMemberMapper.class);
        Subscription subscription = new Subscription(7L, 88L, "basic", "manual");
        ReflectionTestUtils.setField(subscription, "startedAt", LocalDateTime.now().minusDays(1));
        ReflectionTestUtils.setField(subscription, "expiresAt", LocalDateTime.now().minusMinutes(1));
        when(subscriptionMapper.selectOne(any(QueryWrapper.class))).thenReturn(subscription);
        when(planMapper.selectById("basic")).thenReturn(new Plan("basic", "基础版", 9900, 20, 500, true, false));
        when(customerMapper.selectCount(any(QueryWrapper.class))).thenReturn(12L);
        when(tenantMemberMapper.selectCount(any(QueryWrapper.class))).thenReturn(4L);
        PlanEntitlementService service = new PlanEntitlementService(provider(subscriptionMapper), provider(planMapper),
                provider(customerMapper), provider(tenantMemberMapper));

        IllegalStateException error = assertThrows(IllegalStateException.class, () -> service.currentEntitlement(88L));

        assertEquals("当前租户订阅已过期，请续费后继续使用", error.getMessage());
    }

    /**
     * 验证到期降级任务只处理已过期的 active 付费订阅，并写入不包含敏感信息的租户审计。
     */
    @Test
    @SuppressWarnings("unchecked")
    void shouldDowngradeOverduePaidSubscriptionsToFreeAndWriteAuditLog() {
        SubscriptionMapper subscriptionMapper = mock(SubscriptionMapper.class);
        PlanMapper planMapper = mock(PlanMapper.class);
        CustomerMapper customerMapper = mock(CustomerMapper.class);
        TenantMemberMapper tenantMemberMapper = mock(TenantMemberMapper.class);
        AuditLogMapper auditLogMapper = mock(AuditLogMapper.class);
        Subscription expiredPaid = new Subscription(8L, 88L, "basic", "payment");
        ReflectionTestUtils.setField(expiredPaid, "expiresAt", LocalDateTime.now().minusDays(1));
        Subscription validPaid = new Subscription(9L, 99L, "professional", "payment");
        ReflectionTestUtils.setField(validPaid, "expiresAt", LocalDateTime.now().plusDays(3));
        when(subscriptionMapper.selectList(any(QueryWrapper.class))).thenReturn(Arrays.asList(expiredPaid, validPaid));
        PlanEntitlementService service = new PlanEntitlementService(provider(subscriptionMapper), provider(planMapper),
                provider(customerMapper), provider(tenantMemberMapper), provider(auditLogMapper));

        int downgradedCount = service.downgradeExpiredSubscriptions();

        assertEquals(1, downgradedCount);
        assertEquals("free", expiredPaid.getPlanCode());
        assertEquals("active", expiredPaid.getStatus());
        assertEquals("subscription_expired_downgrade", expiredPaid.getSource());
        assertEquals("professional", validPaid.getPlanCode());
        verify(subscriptionMapper).updateById(expiredPaid);
        verify(subscriptionMapper, never()).updateById(validPaid);
        ArgumentCaptor<AuditLog> auditLogCaptor = ArgumentCaptor.forClass(AuditLog.class);
        verify(auditLogMapper).insert(auditLogCaptor.capture());
        AuditLog auditLog = auditLogCaptor.getValue();
        assertEquals(88L, auditLog.getTenantId());
        assertEquals("subscription.expired_downgraded", auditLog.getAction());
        assertTrue(auditLog.getDetail().contains("basic"));
        assertFalse(auditLog.getDetail().toLowerCase().contains("token"));
        assertFalse(auditLog.getDetail().contains("密码"));
    }

    /**
     * 验证已是免费版的过期 active 订阅幂等修复为可用免费权益，不重复写入降级审计。
     */
    @Test
    @SuppressWarnings("unchecked")
    void shouldRepairExpiredFreeSubscriptionIdempotentlyWithoutDowngradeAudit() {
        SubscriptionMapper subscriptionMapper = mock(SubscriptionMapper.class);
        PlanMapper planMapper = mock(PlanMapper.class);
        CustomerMapper customerMapper = mock(CustomerMapper.class);
        TenantMemberMapper tenantMemberMapper = mock(TenantMemberMapper.class);
        AuditLogMapper auditLogMapper = mock(AuditLogMapper.class);
        Subscription expiredFree = new Subscription(10L, 66L, "free", "system_default");
        ReflectionTestUtils.setField(expiredFree, "expiresAt", LocalDateTime.now().minusDays(2));
        when(subscriptionMapper.selectList(any(QueryWrapper.class))).thenReturn(Arrays.asList(expiredFree));
        PlanEntitlementService service = new PlanEntitlementService(provider(subscriptionMapper), provider(planMapper),
                provider(customerMapper), provider(tenantMemberMapper), provider(auditLogMapper));

        int downgradedCount = service.downgradeExpiredSubscriptions();

        assertEquals(0, downgradedCount);
        assertEquals("free", expiredFree.getPlanCode());
        assertEquals("active", expiredFree.getStatus());
        assertEquals("subscription_free_repaired", expiredFree.getSource());
        verify(subscriptionMapper).updateById(expiredFree);
        verify(auditLogMapper, never()).insert(argThat(log -> "subscription.expired_downgraded".equals(log.getAction())));
    }

    /**
     * 验证到期降级重复执行保持幂等：第一次降级付费订阅，第二次不再重复计入降级数量。
     */
    @Test
    @SuppressWarnings("unchecked")
    void shouldNotCountAlreadyDowngradedSubscriptionAgainWhenRunRepeatedly() {
        SubscriptionMapper subscriptionMapper = mock(SubscriptionMapper.class);
        PlanMapper planMapper = mock(PlanMapper.class);
        CustomerMapper customerMapper = mock(CustomerMapper.class);
        TenantMemberMapper tenantMemberMapper = mock(TenantMemberMapper.class);
        AuditLogMapper auditLogMapper = mock(AuditLogMapper.class);
        Subscription expiredPaid = new Subscription(11L, 88L, "basic", "payment");
        ReflectionTestUtils.setField(expiredPaid, "expiresAt", LocalDateTime.now().minusDays(1));
        when(subscriptionMapper.selectList(any(QueryWrapper.class)))
                .thenReturn(Arrays.asList(expiredPaid))
                .thenReturn(Arrays.asList(expiredPaid));
        PlanEntitlementService service = new PlanEntitlementService(provider(subscriptionMapper), provider(planMapper),
                provider(customerMapper), provider(tenantMemberMapper), provider(auditLogMapper));

        PlanEntitlementService.SubscriptionDowngradeSummary firstSummary =
                service.downgradeExpiredSubscriptionsWithSummary();
        PlanEntitlementService.SubscriptionDowngradeSummary secondSummary =
                service.downgradeExpiredSubscriptionsWithSummary();

        assertEquals(1, firstSummary.getDowngradedCount());
        assertEquals(0, secondSummary.getProcessedCount());
        assertEquals(0, secondSummary.getDowngradedCount());
        assertEquals("free", expiredPaid.getPlanCode());
    }

    @SuppressWarnings("unchecked")
    private <T> ObjectProvider<T> provider(T bean) {
        ObjectProvider<T> provider = mock(ObjectProvider.class);
        when(provider.getIfAvailable()).thenReturn(bean);
        return provider;
    }

    /**
     * 校验容量统计 QueryWrapper 使用 tenant_id 精确等值条件，不依赖名称、状态或其他间接字段隔离租户数据。
     */
    private void assertTenantScopedCountQuery(QueryWrapper query, Long tenantId) {
        String sqlSegment = query.getSqlSegment();
        assertTrue(sqlSegment.contains("tenant_id"));
        assertTrue(sqlSegment.contains("tenant_id ="));
        assertFalse(sqlSegment.contains("tenant_id LIKE"));
        assertTrue(query.getParamNameValuePairs().containsValue(tenantId));
    }
}
