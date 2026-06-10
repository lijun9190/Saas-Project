package com.aicode.saas;

import com.aicode.saas.module.crm.model.Customer;
import org.junit.jupiter.api.Test;

import java.time.LocalDateTime;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * 客户公海规则模型测试，验证客户实体自身的公海状态和复核字段流转。
 */
class CustomerPublicPoolRuleModelTest {

    /**
     * 验证客户进入公海会清空负责人并保留回收原因、保留截止和到期提醒。
     */
    @Test
    void shouldEnterPublicPoolWithReasonAndRetention() {
        Customer customer = new Customer(501L, 88L, "待回收客户", 20L, null, "陈总");
        LocalDateTime retainUntil = LocalDateTime.now().plusDays(7);

        customer.enterPublicPool("离职交接", retainUntil);

        assertNull(customer.getOwnerUserId());
        assertEquals("public_pool", customer.getPublicPoolStatus());
        assertEquals("离职交接", customer.getPublicPoolReason());
        assertEquals(retainUntil, customer.getPublicPoolRetainUntil());
        assertEquals(retainUntil, customer.getPublicPoolDueAt());
        assertEquals("none", customer.getPublicPoolReviewStatus());
    }

    /**
     * 验证领取客户会恢复负责人并清理公海保留和复核占位字段。
     */
    @Test
    void shouldClaimPublicPoolAndClearPoolFields() {
        Customer customer = new Customer(501L, 88L, "公海客户", null, null, "陈总");
        customer.enterPublicPool("超期回收", LocalDateTime.now().plusDays(7));

        customer.claimPublicPool(21L);

        assertEquals(21L, customer.getOwnerUserId());
        assertEquals("owned", customer.getPublicPoolStatus());
        assertNull(customer.getPublicPoolReason());
        assertNull(customer.getPublicPoolRetainUntil());
        assertNull(customer.getPublicPoolDueAt());
        assertEquals("none", customer.getPublicPoolReviewStatus());
    }

    /**
     * 验证经理复核占位只改变公海复核状态，不会提前把客户分配给领取人。
     */
    @Test
    void shouldMarkPublicPoolReviewPending() {
        Customer customer = new Customer(501L, 88L, "公海客户", null, null, "陈总");

        customer.markPublicPoolReviewPending("历史负责人保护", "历史负责人保护期内重新领取，需经理复核");

        assertNull(customer.getOwnerUserId());
        assertEquals("review_pending", customer.getPublicPoolStatus());
        assertEquals("pending", customer.getPublicPoolReviewStatus());
        assertTrue(customer.getPublicPoolReviewRemark().contains("经理复核"));
    }
}
