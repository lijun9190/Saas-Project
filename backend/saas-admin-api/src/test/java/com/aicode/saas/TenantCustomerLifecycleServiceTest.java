package com.aicode.saas;

import com.aicode.saas.module.crm.model.Customer;
import com.aicode.saas.module.crm.model.FollowTask;
import com.aicode.saas.module.crm.model.Opportunity;
import com.aicode.saas.service.TenantCustomerLifecycleService;
import org.junit.jupiter.api.Test;
import org.springframework.test.util.ReflectionTestUtils;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.Arrays;
import java.util.Collections;

import static org.junit.jupiter.api.Assertions.assertEquals;

/**
 * 客户生命周期服务测试，验证默认生命周期由服务端跟进和成交数据计算。
 */
class TenantCustomerLifecycleServiceTest {

    /**
     * 验证已有赢单或最近成交的客户默认进入已成交客户阶段。
     */
    @Test
    void shouldResolveWonCustomerFromWonOpportunityOrLastDealAt() {
        TenantCustomerLifecycleService service = new TenantCustomerLifecycleService();
        Customer customer = new Customer(501L, 88L, "成交客户", 10L, null, "陈总");
        Opportunity opportunity = new Opportunity(901L, 88L, 501L, "年度采购", 10L,
                100000, "won", LocalDate.now(), null);
        opportunity.changeStage("won", "won");

        assertEquals("won", service.resolveDefaultLifecycleStage(customer,
                Collections.emptyList(), Collections.singletonList(opportunity)));

        customer.updateProfile(null, null, null, null, null, null,
                LocalDateTime.of(2026, 5, 1, 10, 0), null);
        assertEquals("won", service.resolveDefaultLifecycleStage(customer,
                Collections.emptyList(), Collections.emptyList()));
    }

    /**
     * 验证客户最近跟进时间决定活跃、沉默和流失风险状态。
     */
    @Test
    void shouldResolveLifecycleByLastCompletedFollowDays() {
        TenantCustomerLifecycleService service = new TenantCustomerLifecycleService();
        Customer customer = new Customer(501L, 88L, "跟进客户", 10L, null, "陈总");
        LocalDateTime now = LocalDateTime.of(2026, 5, 30, 12, 0);
        FollowTask recentTask = completedTask(701L, now.minusDays(5));
        FollowTask dormantTask = completedTask(702L, now.minusDays(35));
        FollowTask riskTask = completedTask(703L, now.minusDays(70));

        assertEquals("active", service.resolveDefaultLifecycleStage(customer,
                Collections.singletonList(recentTask), Collections.emptyList(), now));
        assertEquals("dormant", service.resolveDefaultLifecycleStage(customer,
                Collections.singletonList(dormantTask), Collections.emptyList(), now));
        assertEquals("risk", service.resolveDefaultLifecycleStage(customer,
                Collections.singletonList(riskTask), Collections.emptyList(), now));
    }

    /**
     * 验证无跟进客户按创建时长区分潜在、沉默和流失风险。
     */
    @Test
    void shouldResolveLifecycleWithoutFollowByCreatedDays() {
        TenantCustomerLifecycleService service = new TenantCustomerLifecycleService();
        LocalDateTime now = LocalDateTime.of(2026, 5, 30, 12, 0);
        Customer prospect = customerCreatedAt(now.minusDays(3));
        Customer dormant = customerCreatedAt(now.minusDays(35));
        Customer risk = customerCreatedAt(now.minusDays(70));

        assertEquals("prospect", service.resolveDefaultLifecycleStage(prospect,
                Collections.emptyList(), Collections.emptyList(), now));
        assertEquals("dormant", service.resolveDefaultLifecycleStage(dormant,
                Collections.emptyList(), Collections.emptyList(), now));
        assertEquals("risk", service.resolveDefaultLifecycleStage(risk,
                Collections.emptyList(), Collections.emptyList(), now));
    }

    private FollowTask completedTask(Long id, LocalDateTime completedAt) {
        FollowTask task = new FollowTask(id, 88L, 10L, "customer", 501L,
                "跟进客户", "", completedAt);
        task.complete(completedAt);
        return task;
    }

    private Customer customerCreatedAt(LocalDateTime createdAt) {
        Customer customer = new Customer(501L, 88L, "客户", 10L, null, "陈总");
        ReflectionTestUtils.setField(customer, "createdAt", createdAt);
        return customer;
    }
}
