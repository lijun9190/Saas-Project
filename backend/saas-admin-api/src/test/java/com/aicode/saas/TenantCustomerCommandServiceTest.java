package com.aicode.saas;

import com.aicode.saas.module.audit.mapper.AuditLogMapper;
import com.aicode.saas.module.audit.model.AuditLog;
import com.aicode.saas.module.crm.mapper.CustomerLifecycleHistoryMapper;
import com.aicode.saas.module.crm.mapper.CustomerMapper;
import com.aicode.saas.module.crm.mapper.CustomerOwnerHistoryMapper;
import com.aicode.saas.module.crm.mapper.CustomerScoreHistoryMapper;
import com.aicode.saas.module.crm.model.Customer;
import com.aicode.saas.module.crm.model.CustomerLifecycleHistory;
import com.aicode.saas.module.crm.model.CustomerOwnerHistory;
import com.aicode.saas.module.crm.model.CustomerScoreHistory;
import com.aicode.saas.module.system.mapper.UserAccountMapper;
import com.aicode.saas.module.system.model.UserAccount;
import com.aicode.saas.module.tenant.mapper.TenantMemberMapper;
import com.aicode.saas.module.tenant.model.TenantMember;
import com.aicode.saas.service.CommercialLimitExceededException;
import com.aicode.saas.service.CommercialLimitGuardService;
import com.aicode.saas.service.PlanEntitlementService;
import com.aicode.saas.service.TenantCustomerCommandService;
import com.aicode.saas.service.TenantApprovalService;
import com.aicode.saas.service.TenantNotificationService;
import com.aicode.saas.service.TenantNumberingRuleService;
import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import com.baomidou.mybatisplus.core.conditions.update.UpdateWrapper;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.beans.factory.ObjectProvider;

import java.time.LocalDateTime;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * 租户客户命令服务测试，验证客户创建、编辑和删除从旧控制台门面迁入独立领域服务。
 */
class TenantCustomerCommandServiceTest {

    /**
     * 验证直接新增客户忽略前端伪造租户，写入前执行客户容量和负责人归属校验，并记录租户审计。
     */
    @Test
    @SuppressWarnings("unchecked")
    void shouldCreateTenantCustomerWithinCurrentTenantAndWriteAuditLog() {
        CustomerMapper customerMapper = mock(CustomerMapper.class);
        TenantMemberMapper tenantMemberMapper = mock(TenantMemberMapper.class);
        UserAccountMapper userAccountMapper = mock(UserAccountMapper.class);
        AuditLogMapper auditLogMapper = mock(AuditLogMapper.class);
        PlanEntitlementService entitlementService = mock(PlanEntitlementService.class);
        TenantNumberingRuleService numberingRuleService = mock(TenantNumberingRuleService.class);
        when(numberingRuleService.nextNumber(org.mockito.Mockito.eq(88L), org.mockito.Mockito.eq("customer"), any()))
                .thenReturn("CUST202606070001");
        when(tenantMemberMapper.selectOne(any(QueryWrapper.class)))
                .thenReturn(new TenantMember(201L, 88L, 10L, "owner"));
        when(userAccountMapper.selectById(10L))
                .thenReturn(new UserAccount(10L, "销售主管", "leader@example.com", "[REDACTED]"));
        TenantCustomerCommandService service = new TenantCustomerCommandService(provider(customerMapper),
                provider(tenantMemberMapper), provider(userAccountMapper), provider(auditLogMapper),
                provider(entitlementService));
        service.setTenantNumberingRuleService(numberingRuleService);

        Map<String, Object> result = service.createTenantCustomer(88L, 10L, map(
                "tenantId", 999L,
                "name", "重点客户",
                "contactName", "陈总",
                "priority", "high",
                "industry", "软件服务",
                "region", "华东",
                "companySize", "100-499人",
                "customerType", "enterprise",
                "lifecycleStage", "active",
                "source", "referral",
                "lastDealAt", "2026-05-01T10:30:00",
                "healthStatus", "healthy"
        ));

        assertEquals(88L, result.get("tenantId"));
        assertEquals("CUST202606070001", result.get("customerNo"));
        assertEquals("high", result.get("priority"));
        assertEquals("高优先级", result.get("priorityName"));
        assertEquals("软件服务", result.get("industry"));
        assertEquals("华东", result.get("region"));
        assertEquals("100-499人", result.get("companySize"));
        assertEquals("enterprise", result.get("customerType"));
        assertEquals("active", result.get("lifecycleStage"));
        assertEquals("referral", result.get("source"));
        assertEquals(LocalDateTime.of(2026, 5, 1, 10, 30), result.get("lastDealAt"));
        assertEquals("healthy", result.get("healthStatus"));
        verify(entitlementService).ensureCustomerCapacity(88L);
        ArgumentCaptor<QueryWrapper> memberQueryCaptor = ArgumentCaptor.forClass(QueryWrapper.class);
        verify(tenantMemberMapper).selectOne(memberQueryCaptor.capture());
        String memberSqlSegment = memberQueryCaptor.getValue().getSqlSegment();
        assertTrue(memberSqlSegment.contains("tenant_id"));
        assertTrue(memberSqlSegment.contains("user_id"));
        assertTrue(memberQueryCaptor.getValue().getParamNameValuePairs().containsValue(88L));
        assertTrue(memberQueryCaptor.getValue().getParamNameValuePairs().containsValue(10L));
        ArgumentCaptor<Customer> customerCaptor = ArgumentCaptor.forClass(Customer.class);
        verify(customerMapper).insert(customerCaptor.capture());
        assertEquals(88L, customerCaptor.getValue().getTenantId());
        assertEquals("CUST202606070001", customerCaptor.getValue().getCustomerNo());
        assertEquals(10L, customerCaptor.getValue().getOwnerUserId());
        assertEquals("high", customerCaptor.getValue().getPriority());
        assertEquals("软件服务", customerCaptor.getValue().getIndustry());
        assertEquals("华东", customerCaptor.getValue().getRegion());
        assertEquals("100-499人", customerCaptor.getValue().getCompanySize());
        assertEquals("enterprise", customerCaptor.getValue().getCustomerType());
        assertEquals("active", customerCaptor.getValue().getLifecycleStage());
        assertEquals("referral", customerCaptor.getValue().getSource());
        assertEquals(LocalDateTime.of(2026, 5, 1, 10, 30), customerCaptor.getValue().getLastDealAt());
        assertEquals("healthy", customerCaptor.getValue().getHealthStatus());
        verify(auditLogMapper).insert(any(AuditLog.class));
    }

    /**
     * 验证客户新增入口先执行正式商用客户数量限制，超限时不进入负责人校验或写库。
     */
    @Test
    @SuppressWarnings("unchecked")
    void shouldBlockCustomerCreateWhenCommercialCustomerLimitExceeded() {
        CustomerMapper customerMapper = mock(CustomerMapper.class);
        TenantMemberMapper tenantMemberMapper = mock(TenantMemberMapper.class);
        UserAccountMapper userAccountMapper = mock(UserAccountMapper.class);
        CommercialLimitGuardService limitGuardService = mock(CommercialLimitGuardService.class);
        doThrow(new CommercialLimitExceededException("customer.create", "customer.limit", "客户数",
                100L, 100L, 1L, "请升级套餐或联系平台设置短期豁免后再新增客户。"))
                .when(limitGuardService).assertQuotaAvailable(88L, "customer.create", 1L);
        TenantCustomerCommandService service = new TenantCustomerCommandService(provider(customerMapper),
                provider(tenantMemberMapper), provider(userAccountMapper), missingProvider(), missingProvider());
        service.setCommercialLimitGuardServiceProvider(provider(limitGuardService));

        CommercialLimitExceededException exception = assertThrows(CommercialLimitExceededException.class,
                () -> service.createTenantCustomer(88L, 10L, map(
                        "name", "重点客户",
                        "contactName", "陈总"
                )));

        assertEquals("客户数已达套餐限制（当前 100，限制 100），请升级套餐或联系平台临时扩容。", exception.getMessage());
        verify(limitGuardService).assertQuotaAvailable(88L, "customer.create", 1L);
        verify(tenantMemberMapper, never()).selectOne(any(QueryWrapper.class));
        verify(customerMapper, never()).insert(any(Customer.class));
    }

    /**
     * 验证编辑客户最终写入条件绑定当前租户和客户编号，并在负责人和评分变化时写入结构化历史。
     */
    @Test
    @SuppressWarnings("unchecked")
    void shouldUpdateTenantCustomerWithinCurrentTenantAndRecordOwnerAndScoreHistory() {
        CustomerMapper customerMapper = mock(CustomerMapper.class);
        when(customerMapper.update(any(), any())).thenReturn(1);
        TenantMemberMapper tenantMemberMapper = mock(TenantMemberMapper.class);
        UserAccountMapper userAccountMapper = mock(UserAccountMapper.class);
        CustomerOwnerHistoryMapper ownerHistoryMapper = mock(CustomerOwnerHistoryMapper.class);
        CustomerScoreHistoryMapper scoreHistoryMapper = mock(CustomerScoreHistoryMapper.class);
        CustomerLifecycleHistoryMapper lifecycleHistoryMapper = mock(CustomerLifecycleHistoryMapper.class);
        Customer customer = new Customer(501L, 88L, "评分客户", 20L, null, "王经理");
        customer.updatePriority("normal");
        customer.updateProfile(null, null, null, null, "active", null, null, null);
        when(customerMapper.selectOne(any(QueryWrapper.class))).thenReturn(customer);
        when(tenantMemberMapper.selectOne(any(QueryWrapper.class)))
                .thenReturn(new TenantMember(202L, 88L, 21L, "member"));
        when(userAccountMapper.selectById(21L))
                .thenReturn(new UserAccount(21L, "销售B", "sales-b@example.com", "[REDACTED]"));
        TenantCustomerCommandService service = new TenantCustomerCommandService(provider(customerMapper),
                provider(tenantMemberMapper), provider(userAccountMapper), missingProvider(), missingProvider());
        service.setCustomerOwnerHistoryMapper(ownerHistoryMapper);
        service.setCustomerScoreHistoryMapper(scoreHistoryMapper);
        service.setCustomerLifecycleHistoryMapper(lifecycleHistoryMapper);

        service.updateTenantCustomer(88L, 10L, 501L, map(
                "tenantId", 999L,
                "name", "评分客户",
                "contactName", "王经理",
                "priority", "vip",
                "ownerUserId", 21L,
                "industry", "智能制造",
                "region", "华南",
                "companySize", "500-999人",
                "customerType", "strategic",
                "lifecycleStage", "won",
                "source", "event",
                "lastDealAt", "2026-05-02T09:00:00",
                "healthStatus", "watch"
        ));

        ArgumentCaptor<UpdateWrapper> wrapperCaptor = ArgumentCaptor.forClass(UpdateWrapper.class);
        verify(customerMapper).update(any(Customer.class), wrapperCaptor.capture());
        ArgumentCaptor<Customer> updatedCustomerCaptor = ArgumentCaptor.forClass(Customer.class);
        verify(customerMapper).update(updatedCustomerCaptor.capture(), any(UpdateWrapper.class));
        assertEquals("智能制造", updatedCustomerCaptor.getValue().getIndustry());
        assertEquals("华南", updatedCustomerCaptor.getValue().getRegion());
        assertEquals("500-999人", updatedCustomerCaptor.getValue().getCompanySize());
        assertEquals("strategic", updatedCustomerCaptor.getValue().getCustomerType());
        assertEquals("won", updatedCustomerCaptor.getValue().getLifecycleStage());
        assertEquals("event", updatedCustomerCaptor.getValue().getSource());
        assertEquals(LocalDateTime.of(2026, 5, 2, 9, 0), updatedCustomerCaptor.getValue().getLastDealAt());
        assertEquals("watch", updatedCustomerCaptor.getValue().getHealthStatus());
        String sqlSegment = wrapperCaptor.getValue().getSqlSegment();
        assertTrue(sqlSegment.contains("tenant_id"));
        assertTrue(sqlSegment.contains("id"));
        assertTrue(wrapperCaptor.getValue().getParamNameValuePairs().containsValue(88L));
        assertTrue(wrapperCaptor.getValue().getParamNameValuePairs().containsValue(501L));
        verify(customerMapper, never()).updateById(any(Customer.class));
        ArgumentCaptor<CustomerOwnerHistory> ownerHistoryCaptor = ArgumentCaptor.forClass(CustomerOwnerHistory.class);
        verify(ownerHistoryMapper).insert(ownerHistoryCaptor.capture());
        assertEquals(88L, ownerHistoryCaptor.getValue().getTenantId());
        assertEquals(501L, ownerHistoryCaptor.getValue().getCustomerId());
        assertEquals(20L, ownerHistoryCaptor.getValue().getFromOwnerUserId());
        assertEquals(21L, ownerHistoryCaptor.getValue().getToOwnerUserId());
        ArgumentCaptor<CustomerScoreHistory> scoreHistoryCaptor = ArgumentCaptor.forClass(CustomerScoreHistory.class);
        verify(scoreHistoryMapper).insert(scoreHistoryCaptor.capture());
        assertEquals(20, scoreHistoryCaptor.getValue().getOldScore());
        assertEquals(65, scoreHistoryCaptor.getValue().getNewScore());
        assertEquals("客户优先级调整", scoreHistoryCaptor.getValue().getChangeReason());
        ArgumentCaptor<CustomerLifecycleHistory> lifecycleHistoryCaptor = ArgumentCaptor.forClass(CustomerLifecycleHistory.class);
        verify(lifecycleHistoryMapper).insert(lifecycleHistoryCaptor.capture());
        assertEquals(88L, lifecycleHistoryCaptor.getValue().getTenantId());
        assertEquals(501L, lifecycleHistoryCaptor.getValue().getCustomerId());
        assertEquals("active", lifecycleHistoryCaptor.getValue().getFromStage());
        assertEquals("won", lifecycleHistoryCaptor.getValue().getToStage());
        assertEquals(10L, lifecycleHistoryCaptor.getValue().getActorUserId());
    }

    /**
     * 验证管理员可通过独立转移入口交接客户负责人，并记录转移原因和操作人。
     */
    @Test
    @SuppressWarnings("unchecked")
    void shouldTransferTenantCustomerAndRecordReason() {
        CustomerMapper customerMapper = mock(CustomerMapper.class);
        when(customerMapper.update(any(), any())).thenReturn(1);
        TenantMemberMapper tenantMemberMapper = mock(TenantMemberMapper.class);
        UserAccountMapper userAccountMapper = mock(UserAccountMapper.class);
        CustomerOwnerHistoryMapper ownerHistoryMapper = mock(CustomerOwnerHistoryMapper.class);
        AuditLogMapper auditLogMapper = mock(AuditLogMapper.class);
        TenantNotificationService notificationService = mock(TenantNotificationService.class);
        Customer customer = new Customer(501L, 88L, "交接客户", 20L, null, "王经理");
        when(customerMapper.selectOne(any(QueryWrapper.class))).thenReturn(customer);
        when(tenantMemberMapper.selectOne(any(QueryWrapper.class)))
                .thenReturn(new TenantMember(202L, 88L, 21L, "member"));
        when(userAccountMapper.selectById(21L))
                .thenReturn(new UserAccount(21L, "销售B", "sales-b@example.com", "[REDACTED]"));
        TenantCustomerCommandService service = new TenantCustomerCommandService(provider(customerMapper),
                provider(tenantMemberMapper), provider(userAccountMapper), provider(auditLogMapper), missingProvider());
        service.setCustomerOwnerHistoryMapper(ownerHistoryMapper);
        service.setTenantNotificationService(notificationService);

        Map<String, Object> result = service.transferTenantCustomer(88L, 10L, "admin", 501L, map(
                "toOwnerUserId", 21L,
                "reason", "销售区域调整"
        ));

        assertEquals(501L, result.get("customerId"));
        assertEquals(20L, result.get("fromOwnerUserId"));
        assertEquals(21L, result.get("toOwnerUserId"));
        assertEquals("销售区域调整", result.get("reason"));
        ArgumentCaptor<Customer> customerCaptor = ArgumentCaptor.forClass(Customer.class);
        ArgumentCaptor<UpdateWrapper> wrapperCaptor = ArgumentCaptor.forClass(UpdateWrapper.class);
        verify(customerMapper).update(customerCaptor.capture(), wrapperCaptor.capture());
        assertEquals(21L, customerCaptor.getValue().getOwnerUserId());
        String sqlSegment = wrapperCaptor.getValue().getSqlSegment();
        assertTrue(sqlSegment.contains("tenant_id"));
        assertTrue(sqlSegment.contains("id"));
        ArgumentCaptor<CustomerOwnerHistory> ownerHistoryCaptor = ArgumentCaptor.forClass(CustomerOwnerHistory.class);
        verify(ownerHistoryMapper).insert(ownerHistoryCaptor.capture());
        assertEquals(20L, ownerHistoryCaptor.getValue().getFromOwnerUserId());
        assertEquals(21L, ownerHistoryCaptor.getValue().getToOwnerUserId());
        assertEquals(10L, ownerHistoryCaptor.getValue().getActorUserId());
        assertEquals("销售区域调整", ownerHistoryCaptor.getValue().getTransferReason());
        ArgumentCaptor<Map> notificationCaptor = ArgumentCaptor.forClass(Map.class);
        verify(notificationService).createTenantNotification(org.mockito.Mockito.eq(88L),
                org.mockito.Mockito.eq(21L), notificationCaptor.capture());
        assertEquals("customer_transferred", notificationCaptor.getValue().get("notificationType"));
        assertEquals("customer", notificationCaptor.getValue().get("sourceType"));
        assertEquals(501L, notificationCaptor.getValue().get("sourceId"));
        verify(auditLogMapper).insert(any(AuditLog.class));
    }

    /**
     * 验证客户转移可先提交审批，审批通过前不得直接变更负责人或写负责人历史。
     */
    @Test
    @SuppressWarnings("unchecked")
    void shouldSubmitCustomerTransferApprovalBeforeChangingOwner() {
        CustomerMapper customerMapper = mock(CustomerMapper.class);
        TenantMemberMapper tenantMemberMapper = mock(TenantMemberMapper.class);
        UserAccountMapper userAccountMapper = mock(UserAccountMapper.class);
        CustomerOwnerHistoryMapper ownerHistoryMapper = mock(CustomerOwnerHistoryMapper.class);
        TenantApprovalService approvalService = mock(TenantApprovalService.class);
        Customer customer = new Customer(501L, 88L, "审批转移客户", 20L, null, "王经理");
        when(customerMapper.selectOne(any(QueryWrapper.class))).thenReturn(customer);
        when(tenantMemberMapper.selectOne(any(QueryWrapper.class)))
                .thenReturn(new TenantMember(202L, 88L, 21L, "member"));
        when(userAccountMapper.selectById(21L))
                .thenReturn(new UserAccount(21L, "销售B", "sales-b@example.com", "[REDACTED]"));
        when(approvalService.submitHighRiskAction(88L, 10L, "customer_transfer", 501L, "销售区域调整"))
                .thenReturn(map("id", 901L, "instanceStatus", "pending"));
        TenantCustomerCommandService service = new TenantCustomerCommandService(provider(customerMapper),
                provider(tenantMemberMapper), provider(userAccountMapper), missingProvider(), missingProvider());
        service.setCustomerOwnerHistoryMapper(ownerHistoryMapper);
        service.setTenantApprovalService(approvalService);

        Map<String, Object> result = service.transferTenantCustomer(88L, 10L, "admin", 501L, map(
                "toOwnerUserId", 21L,
                "reason", "销售区域调整",
                "approvalRequired", true
        ));

        assertEquals("pending_transfer_approval", result.get("transferStatus"));
        assertEquals(901L, result.get("approvalInstanceId"));
        verify(customerMapper, never()).update(any(Customer.class), any(QueryWrapper.class));
        verify(ownerHistoryMapper, never()).insert(any(CustomerOwnerHistory.class));
    }

    /**
     * 验证客户池领取只允许命中未分配客户，领取后负责人变为当前用户并写入负责人历史。
     */
    @Test
    @SuppressWarnings("unchecked")
    void shouldClaimUnassignedTenantCustomerFromPool() {
        CustomerMapper customerMapper = mock(CustomerMapper.class);
        when(customerMapper.update(any(), any())).thenReturn(1);
        TenantMemberMapper tenantMemberMapper = mock(TenantMemberMapper.class);
        UserAccountMapper userAccountMapper = mock(UserAccountMapper.class);
        CustomerOwnerHistoryMapper ownerHistoryMapper = mock(CustomerOwnerHistoryMapper.class);
        when(customerMapper.selectOne(any(QueryWrapper.class))).thenReturn(
                new Customer(501L, 88L, "池中客户", null, null, "陈总"));
        when(tenantMemberMapper.selectOne(any(QueryWrapper.class)))
                .thenReturn(new TenantMember(1L, 88L, 20L, "department_manager"));
        when(userAccountMapper.selectById(20L))
                .thenReturn(new UserAccount(20L, "主管", "manager@example.com", "[REDACTED]"));
        TenantCustomerCommandService service = new TenantCustomerCommandService(provider(customerMapper),
                provider(tenantMemberMapper), provider(userAccountMapper), missingProvider(), missingProvider());
        service.setCustomerOwnerHistoryMapper(ownerHistoryMapper);

        Map<String, Object> result = service.claimUnassignedTenantCustomer(88L, 20L, 501L);

        assertEquals(20L, result.get("ownerUserId"));
        ArgumentCaptor<QueryWrapper> loadCaptor = ArgumentCaptor.forClass(QueryWrapper.class);
        verify(customerMapper).selectOne(loadCaptor.capture());
        assertTrue(loadCaptor.getValue().getSqlSegment().contains("owner_user_id IS NULL"));
        verify(ownerHistoryMapper).insert(any(CustomerOwnerHistory.class));
    }

    /**
     * 验证自动化调整客户生命周期时只更新当前租户客户，并写入自动化来源的生命周期历史。
     */
    @Test
    @SuppressWarnings("unchecked")
    void shouldChangeCustomerLifecycleByAutomationAndRecordHistory() {
        CustomerMapper customerMapper = mock(CustomerMapper.class);
        when(customerMapper.update(any(), any())).thenReturn(1);
        CustomerLifecycleHistoryMapper lifecycleHistoryMapper = mock(CustomerLifecycleHistoryMapper.class);
        Customer customer = new Customer(501L, 88L, "自动化客户", 20L, null, "陈总");
        customer.updateProfile(null, null, null, null, "active", null, null, null);
        when(customerMapper.selectOne(any(QueryWrapper.class))).thenReturn(customer);
        TenantCustomerCommandService service = new TenantCustomerCommandService(provider(customerMapper),
                missingProvider(), missingProvider(), missingProvider(), missingProvider());
        service.setCustomerLifecycleHistoryMapper(lifecycleHistoryMapper);

        Map<String, Object> result = service.changeCustomerLifecycleByAutomation(88L, 10L, 501L, "risk");

        assertEquals(1, result.get("changedCount"));
        assertEquals(0, result.get("skippedCount"));
        ArgumentCaptor<Customer> customerCaptor = ArgumentCaptor.forClass(Customer.class);
        ArgumentCaptor<UpdateWrapper> wrapperCaptor = ArgumentCaptor.forClass(UpdateWrapper.class);
        verify(customerMapper).update(customerCaptor.capture(), wrapperCaptor.capture());
        assertEquals("risk", customerCaptor.getValue().getLifecycleStage());
        assertTrue(wrapperCaptor.getValue().getSqlSegment().contains("tenant_id"));
        assertTrue(wrapperCaptor.getValue().getSqlSegment().contains("id"));
        ArgumentCaptor<CustomerLifecycleHistory> historyCaptor = ArgumentCaptor.forClass(CustomerLifecycleHistory.class);
        verify(lifecycleHistoryMapper).insert(historyCaptor.capture());
        assertEquals("active", historyCaptor.getValue().getFromStage());
        assertEquals("risk", historyCaptor.getValue().getToStage());
        assertEquals("自动化规则调整客户生命周期", historyCaptor.getValue().getChangeReason());
    }

    /**
     * 验证自动化客户负责人分配会复用成员可用性校验，并在负责人变化时写入交接历史。
     */
    @Test
    @SuppressWarnings("unchecked")
    void shouldAssignCustomerOwnerByAutomationAndRecordHistory() {
        CustomerMapper customerMapper = mock(CustomerMapper.class);
        when(customerMapper.update(any(), any())).thenReturn(1);
        TenantMemberMapper tenantMemberMapper = mock(TenantMemberMapper.class);
        UserAccountMapper userAccountMapper = mock(UserAccountMapper.class);
        CustomerOwnerHistoryMapper ownerHistoryMapper = mock(CustomerOwnerHistoryMapper.class);
        Customer customer = new Customer(501L, 88L, "自动分配客户", 20L, null, "陈总");
        when(customerMapper.selectOne(any(QueryWrapper.class))).thenReturn(customer);
        when(tenantMemberMapper.selectOne(any(QueryWrapper.class)))
                .thenReturn(new TenantMember(203L, 88L, 31L, "member"));
        when(userAccountMapper.selectById(31L))
                .thenReturn(new UserAccount(31L, "销售C", "sales-c@example.com", "[REDACTED]"));
        TenantCustomerCommandService service = new TenantCustomerCommandService(provider(customerMapper),
                provider(tenantMemberMapper), provider(userAccountMapper), missingProvider(), missingProvider());
        service.setCustomerOwnerHistoryMapper(ownerHistoryMapper);

        Map<String, Object> result = service.assignCustomerOwnerByAutomation(88L, 10L, 501L, 31L);

        assertEquals(1, result.get("changedCount"));
        assertEquals(0, result.get("skippedCount"));
        ArgumentCaptor<Customer> customerCaptor = ArgumentCaptor.forClass(Customer.class);
        verify(customerMapper).update(customerCaptor.capture(), any(UpdateWrapper.class));
        assertEquals(31L, customerCaptor.getValue().getOwnerUserId());
        ArgumentCaptor<CustomerOwnerHistory> historyCaptor = ArgumentCaptor.forClass(CustomerOwnerHistory.class);
        verify(ownerHistoryMapper).insert(historyCaptor.capture());
        assertEquals(20L, historyCaptor.getValue().getFromOwnerUserId());
        assertEquals(31L, historyCaptor.getValue().getToOwnerUserId());
        assertEquals("自动化规则分配客户负责人", historyCaptor.getValue().getTransferReason());
    }

    /**
     * 验证普通成员不能把客户转移给其他负责人，避免成员绕过团队交接流程扩大数据影响面。
     */
    @Test
    void shouldRejectMemberTransferTenantCustomer() {
        CustomerMapper customerMapper = mock(CustomerMapper.class);
        Customer customer = new Customer(501L, 88L, "交接客户", 20L, null, "王经理");
        when(customerMapper.selectOne(any(QueryWrapper.class))).thenReturn(customer);
        TenantCustomerCommandService service = new TenantCustomerCommandService(provider(customerMapper),
                missingProvider(), missingProvider(), missingProvider(), missingProvider());

        IllegalStateException exception = assertThrows(IllegalStateException.class,
                () -> service.transferTenantCustomer(88L, 20L, "member", 501L, map(
                        "toOwnerUserId", 21L,
                        "reason", "个人交接"
                )));

        assertEquals("普通成员不能转移客户", exception.getMessage());
        verify(customerMapper, never()).update(any(Customer.class), any(QueryWrapper.class));
    }

    /**
     * 验证删除客户只允许删除当前租户直接新增客户，来源线索客户必须保留转化追溯链路。
     */
    @Test
    @SuppressWarnings("unchecked")
    void shouldDeleteTenantCustomerWithinCurrentTenant() {
        CustomerMapper customerMapper = mock(CustomerMapper.class);
        AuditLogMapper auditLogMapper = mock(AuditLogMapper.class);
        when(customerMapper.selectOne(any(QueryWrapper.class)))
                .thenReturn(new Customer(501L, 88L, "未来客户", 20L, null, "陈总"));
        TenantCustomerCommandService service = new TenantCustomerCommandService(provider(customerMapper),
                missingProvider(), missingProvider(), provider(auditLogMapper), missingProvider());

        Map<String, Object> result = service.deleteTenantCustomer(88L, 10L, 501L);

        assertEquals(501L, result.get("customerId"));
        assertEquals(true, result.get("deleted"));
        ArgumentCaptor<QueryWrapper> wrapperCaptor = ArgumentCaptor.forClass(QueryWrapper.class);
        verify(customerMapper).delete(wrapperCaptor.capture());
        String sqlSegment = wrapperCaptor.getValue().getSqlSegment();
        assertTrue(sqlSegment.contains("tenant_id"));
        assertTrue(sqlSegment.contains("id"));
        assertTrue(wrapperCaptor.getValue().getParamNameValuePairs().containsValue(88L));
        assertTrue(wrapperCaptor.getValue().getParamNameValuePairs().containsValue(501L));
        verify(customerMapper, never()).deleteById(anyLong());
        verify(auditLogMapper).insert(any(AuditLog.class));
    }

    /**
     * 验证来源线索客户不能被直接删除，避免客户池动作破坏线索转化审计链路。
     */
    @Test
    @SuppressWarnings("unchecked")
    void shouldRejectDeletingCustomerConvertedFromLead() {
        CustomerMapper customerMapper = mock(CustomerMapper.class);
        when(customerMapper.selectOne(any(QueryWrapper.class)))
                .thenReturn(new Customer(501L, 88L, "线索客户", 20L, 301L, "陈总"));
        TenantCustomerCommandService service = new TenantCustomerCommandService(provider(customerMapper),
                missingProvider(), missingProvider(), missingProvider(), missingProvider());

        IllegalStateException exception = assertThrows(IllegalStateException.class,
                () -> service.deleteTenantCustomer(88L, 10L, 501L));

        assertEquals("来源线索客户不允许直接删除", exception.getMessage());
        verify(customerMapper, never()).delete(any(QueryWrapper.class));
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

    private Map<String, Object> map(Object... values) {
        java.util.Map<String, Object> data = new java.util.LinkedHashMap<>();
        for (int i = 0; i < values.length; i += 2) {
            data.put(String.valueOf(values[i]), values[i + 1]);
        }
        return data;
    }
}
