package com.aicode.saas;

import com.aicode.saas.module.billing.model.Order;
import com.aicode.saas.module.crm.model.Customer;
import com.aicode.saas.module.crm.model.Lead;
import com.aicode.saas.module.system.model.UserAccount;
import com.aicode.saas.module.tenant.model.Tenant;
import com.aicode.saas.service.SaasMvpService;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

/**
 * SaaS MVP 领域服务测试，验证租户、权限、CRM、套餐和支付闭环。
 */
class SaasMvpServiceTest {

    /**
     * 验证用户创建企业后会自动成为超级管理员，并默认绑定免费套餐。
     */
    @Test
    void shouldCreateTenantWithOwnerAndFreePlan() {
        SaasMvpService service = new SaasMvpService();
        UserAccount owner = service.registerUser("林一", "owner@example.com", "12345678");

        Tenant tenant = service.createTenant(owner.getId(), "星河科技");

        assertEquals("星河科技", tenant.getName());
        assertEquals("owner", service.listMembers(tenant.getId()).get(0).getRoleCode());
        assertEquals("free", service.getSubscription(tenant.getId()).getPlanCode());
    }

    /**
     * 验证普通成员只能查看自己的线索，管理员可以查看企业内全部线索。
     */
    @Test
    void shouldLimitMemberLeadVisibilityByOwner() {
        SaasMvpService service = new SaasMvpService();
        UserAccount owner = service.registerUser("管理员", "admin@example.com", "12345678");
        UserAccount member = service.registerUser("销售", "sales@example.com", "12345678");
        Tenant tenant = service.createTenant(owner.getId(), "北辰咨询");
        service.inviteMember(tenant.getId(), owner.getId(), member.getId(), "member");

        service.createLead(tenant.getId(), owner.getId(), "海风制造", "官网", owner.getId());
        Lead memberLead = service.createLead(tenant.getId(), owner.getId(), "云杉贸易", "展会", member.getId());

        assertEquals(1, service.visibleLeads(tenant.getId(), member.getId()).size());
        assertEquals(memberLead.getId(), service.visibleLeads(tenant.getId(), member.getId()).get(0).getId());
        assertEquals(2, service.visibleLeads(tenant.getId(), owner.getId()).size());
    }

    /**
     * 验证免费套餐客户容量受限，升级套餐后可以继续新增线索。
     */
    @Test
    void shouldEnforcePlanCustomerLimitAndAllowUpgrade() {
        SaasMvpService service = new SaasMvpService();
        UserAccount owner = service.registerUser("负责人", "limit@example.com", "12345678");
        Tenant tenant = service.createTenant(owner.getId(), "限额企业");

        for (int i = 0; i < 20; i++) {
            service.createLead(tenant.getId(), owner.getId(), "线索" + i, "手动录入", owner.getId());
        }

        assertThrows(IllegalStateException.class, () ->
                service.createLead(tenant.getId(), owner.getId(), "超额线索", "手动录入", owner.getId()));

        service.manualActivateSubscription(tenant.getId(), owner.getId(), "basic", "测试升级");
        Lead lead = service.createLead(tenant.getId(), owner.getId(), "升级后线索", "手动录入", owner.getId());
        assertEquals("升级后线索", lead.getName());
    }

    /**
     * 验证线索转客户会关闭线索、生成客户并记录审计日志。
     */
    @Test
    void shouldConvertLeadToCustomerWithAuditLog() {
        SaasMvpService service = new SaasMvpService();
        UserAccount owner = service.registerUser("老板", "convert@example.com", "12345678");
        Tenant tenant = service.createTenant(owner.getId(), "转化企业");
        Lead lead = service.createLead(tenant.getId(), owner.getId(), "未来客户", "活动", owner.getId());

        Customer customer = service.convertLeadToCustomer(tenant.getId(), owner.getId(), lead.getId(), "陈总");

        assertEquals("未来客户", customer.getName());
        assertEquals("converted", service.getLead(lead.getId()).getStatus());
        assertEquals("lead.converted", service.listAuditLogs(tenant.getId()).get(service.listAuditLogs(tenant.getId()).size() - 1).getAction());
    }

    /**
     * 验证支付回调按平台流水号幂等处理，重复回调不会重复激活订阅。
     */
    @Test
    void shouldHandlePaymentCallbackIdempotently() {
        SaasMvpService service = new SaasMvpService();
        UserAccount owner = service.registerUser("付费用户", "pay@example.com", "12345678");
        Tenant tenant = service.createTenant(owner.getId(), "付费企业");
        Order order = service.createOrder(tenant.getId(), owner.getId(), "professional", "wechat");

        service.processPaymentCallback(order.getOrderNo(), "wx-001", "paid");
        service.processPaymentCallback(order.getOrderNo(), "wx-001", "paid");

        assertEquals("paid", service.getOrder(order.getId()).getStatus());
        assertEquals("professional", service.getSubscription(tenant.getId()).getPlanCode());
        assertEquals(1, service.countAuditAction(tenant.getId(), "subscription.activated"));
    }
}
