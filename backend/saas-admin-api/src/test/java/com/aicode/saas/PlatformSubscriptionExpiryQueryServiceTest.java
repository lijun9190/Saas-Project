package com.aicode.saas;

import com.aicode.saas.module.audit.mapper.AuditLogMapper;
import com.aicode.saas.module.audit.model.AuditLog;
import com.aicode.saas.module.billing.mapper.PlanMapper;
import com.aicode.saas.module.billing.mapper.SubscriptionMapper;
import com.aicode.saas.module.billing.model.Plan;
import com.aicode.saas.module.billing.model.Subscription;
import com.aicode.saas.module.system.mapper.UserAccountMapper;
import com.aicode.saas.module.system.model.UserAccount;
import com.aicode.saas.module.tenant.mapper.TenantMapper;
import com.aicode.saas.module.tenant.model.Tenant;
import com.aicode.saas.service.PlatformPlanQueryService;
import com.aicode.saas.service.PlatformSubscriptionExpiryQueryService;
import com.aicode.saas.service.support.ConsoleDisplayNameResolver;
import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.test.util.ReflectionTestUtils;

import java.time.LocalDateTime;
import java.util.Arrays;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * 平台订阅到期查询服务测试，验证订阅到期运营读模型从控制台巨型服务中独立出来。
 */
class PlatformSubscriptionExpiryQueryServiceTest {

    /**
     * 验证独立服务默认只返回需要平台运营处理的订阅到期风险。
     */
    @Test
    @SuppressWarnings("unchecked")
    void shouldListActionableSubscriptionExpiriesFromDedicatedService() {
        SubscriptionMapper subscriptionMapper = mock(SubscriptionMapper.class);
        TenantMapper tenantMapper = mock(TenantMapper.class);
        PlanMapper planMapper = mock(PlanMapper.class);
        ObjectProvider<SubscriptionMapper> subscriptionMapperProvider = provider(subscriptionMapper);
        ObjectProvider<TenantMapper> tenantMapperProvider = provider(tenantMapper);
        ObjectProvider<PlanMapper> planMapperProvider = provider(planMapper);
        when(subscriptionMapper.selectList(any(QueryWrapper.class))).thenReturn(Arrays.asList(
                subscription(601L, 88L, "professional", LocalDateTime.now().plusDays(3)),
                subscription(602L, 89L, "basic", LocalDateTime.now().minusDays(1)),
                subscription(603L, 90L, "basic", LocalDateTime.now().plusDays(30)),
                subscription(604L, 91L, "free", null)
        ));
        when(tenantMapper.selectById(88L)).thenReturn(new Tenant(88L, "星河科技"));
        when(tenantMapper.selectById(89L)).thenReturn(new Tenant(89L, "北辰咨询"));
        when(tenantMapper.selectById(91L)).thenReturn(new Tenant(91L, "无到期时间企业"));
        when(planMapper.selectById("professional")).thenReturn(new Plan("professional", "专业版",
                29900, 100, 5000, true, true));
        when(planMapper.selectById("basic")).thenReturn(new Plan("basic", "基础版",
                9900, 20, 500, true, false));
        when(planMapper.selectById("free")).thenReturn(new Plan("free", "免费版",
                0, 3, 20, false, false));
        PlatformSubscriptionExpiryQueryService service = queryService(subscriptionMapperProvider,
                tenantMapperProvider, planMapperProvider, missingProvider(), missingProvider());

        List<Map<String, Object>> rows = service.platformSubscriptionExpiries(null, null, null);

        assertEquals(3, rows.size());
        assertEquals("expiringSoon", rows.get(0).get("expiryStatus"));
        assertEquals("expired", rows.get(1).get("expiryStatus"));
        assertEquals("unknown", rows.get(2).get("expiryStatus"));
        assertFalse(rows.stream().anyMatch(row -> Long.valueOf(90L).equals(row.get("tenantId"))));
        assertEquals("专业版", rows.get(0).get("planName"));
    }

    /**
     * 验证查看订阅到期队列只写入脱敏筛选摘要，不把租户名称或关键字原文写入平台审计。
     */
    @Test
    @SuppressWarnings("unchecked")
    void shouldWriteSafeAuditWhenViewingSubscriptionExpiries() {
        SubscriptionMapper subscriptionMapper = mock(SubscriptionMapper.class);
        TenantMapper tenantMapper = mock(TenantMapper.class);
        PlanMapper planMapper = mock(PlanMapper.class);
        AuditLogMapper auditLogMapper = mock(AuditLogMapper.class);
        ObjectProvider<SubscriptionMapper> subscriptionMapperProvider = provider(subscriptionMapper);
        ObjectProvider<TenantMapper> tenantMapperProvider = provider(tenantMapper);
        ObjectProvider<PlanMapper> planMapperProvider = provider(planMapper);
        when(subscriptionMapper.selectList(any(QueryWrapper.class))).thenReturn(Arrays.asList(
                subscription(601L, 88L, "professional", LocalDateTime.now().plusDays(3))
        ));
        when(tenantMapper.selectById(88L)).thenReturn(new Tenant(88L, "星河科技"));
        when(planMapper.selectById("professional")).thenReturn(new Plan("professional", "专业版",
                29900, 100, 5000, true, true));
        PlatformSubscriptionExpiryQueryService service = queryService(subscriptionMapperProvider,
                tenantMapperProvider, planMapperProvider, provider(auditLogMapper), missingProvider());

        List<Map<String, Object>> rows = service.platformSubscriptionExpiries(2L,
                "expiringSoon", "professional", "星河");

        assertEquals(1, rows.size());
        org.mockito.ArgumentCaptor<AuditLog> auditLogCaptor = org.mockito.ArgumentCaptor.forClass(AuditLog.class);
        verify(auditLogMapper).insert(auditLogCaptor.capture());
        AuditLog auditLog = auditLogCaptor.getValue();
        assertEquals("platform.subscription_expiry_list_viewed", auditLog.getAction());
        assertTrue(auditLog.getDetail().contains("keyword=已填写"));
        assertFalse(auditLog.getDetail().contains("星河"));
    }

    /**
     * 验证提醒历史按 tenantId 前缀精确匹配，并对历史审计中的敏感内容做摘要脱敏。
     */
    @Test
    @SuppressWarnings("unchecked")
    void shouldLoadReminderHistoryWithExactTenantMatchAndSanitizedNote() {
        TenantMapper tenantMapper = mock(TenantMapper.class);
        AuditLogMapper auditLogMapper = mock(AuditLogMapper.class);
        UserAccountMapper userAccountMapper = mock(UserAccountMapper.class);
        when(tenantMapper.selectById(88L)).thenReturn(new Tenant(88L, "真实企业"));
        when(userAccountMapper.selectById(2L)).thenReturn(new UserAccount(2L, "平台运营",
                "platform-admin@example.com", "[REDACTED]"));
        when(auditLogMapper.selectList(any(QueryWrapper.class))).thenReturn(Arrays.asList(
                new AuditLog(501L, null, 2L, "subscription.expiry_reminded",
                        "订阅到期提醒 tenantId=88，tenantName=真实企业，channel=phone，note=包含 token=abc 的历史备注"),
                new AuditLog(502L, null, 2L, "subscription.expiry_reminded",
                        "订阅到期提醒 tenantId=889，tenantName=其他企业，channel=email，note=误匹配")
        ));
        PlatformSubscriptionExpiryQueryService service = queryService(missingProvider(),
                provider(tenantMapper), missingProvider(), provider(auditLogMapper), provider(userAccountMapper));

        List<Map<String, Object>> history = service.platformSubscriptionExpiryReminderHistory(88L);

        assertEquals(1, history.size());
        assertEquals(501L, history.get(0).get("id"));
        assertEquals("phone", history.get(0).get("channel"));
        assertEquals("平台运营", history.get(0).get("actor"));
        assertEquals("[敏感审计详情已脱敏]", history.get(0).get("noteSummary"));
    }

    /**
     * 创建平台订阅到期查询服务测试实例，显式注入查询所需可选 Mapper。
     */
    private PlatformSubscriptionExpiryQueryService queryService(ObjectProvider<SubscriptionMapper> subscriptionMapperProvider,
                                                                ObjectProvider<TenantMapper> tenantMapperProvider,
                                                                ObjectProvider<PlanMapper> planMapperProvider,
                                                                ObjectProvider<AuditLogMapper> auditLogMapperProvider,
                                                                ObjectProvider<UserAccountMapper> userAccountMapperProvider) {
        return new PlatformSubscriptionExpiryQueryService(subscriptionMapperProvider, tenantMapperProvider,
                auditLogMapperProvider, new PlatformPlanQueryService(planMapperProvider),
                new ConsoleDisplayNameResolver(tenantMapperProvider, userAccountMapperProvider));
    }

    /**
     * 创建指定到期时间的订阅测试数据，便于覆盖过期、即将到期和未知状态。
     */
    private Subscription subscription(Long id, Long tenantId, String planCode, LocalDateTime expiresAt) {
        Subscription subscription = new Subscription(id, tenantId, planCode, "payment");
        ReflectionTestUtils.setField(subscription, "expiresAt", expiresAt);
        ReflectionTestUtils.setField(subscription, "endedAt", expiresAt);
        return subscription;
    }

    /**
     * 返回包含指定依赖的 ObjectProvider，模拟 Spring 可选注入。
     */
    private <T> ObjectProvider<T> provider(T value) {
        return new ObjectProvider<T>() {
            @Override
            public T getObject(Object... args) {
                return value;
            }

            @Override
            public T getIfAvailable() {
                return value;
            }

            @Override
            public T getIfUnique() {
                return value;
            }

            @Override
            public T getObject() {
                return value;
            }
        };
    }

    /**
     * 返回不可用的 Mapper Provider，模拟当前测试不关心的可选依赖。
     */
    private <T> ObjectProvider<T> missingProvider() {
        return provider(null);
    }
}
