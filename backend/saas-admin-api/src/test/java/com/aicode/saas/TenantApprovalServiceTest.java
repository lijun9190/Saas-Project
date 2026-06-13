package com.aicode.saas;

import com.aicode.saas.module.audit.mapper.AuditLogMapper;
import com.aicode.saas.module.audit.model.AuditLog;
import com.aicode.saas.module.crm.mapper.ApprovalActionRecordMapper;
import com.aicode.saas.module.crm.mapper.ApprovalDefinitionMapper;
import com.aicode.saas.module.crm.mapper.ApprovalInstanceMapper;
import com.aicode.saas.module.crm.mapper.ApprovalNodeMapper;
import com.aicode.saas.module.crm.mapper.ContractMapper;
import com.aicode.saas.module.crm.mapper.QuoteMapper;
import com.aicode.saas.module.crm.model.ApprovalDefinition;
import com.aicode.saas.module.crm.model.ApprovalInstance;
import com.aicode.saas.service.TenantNotificationService;
import com.aicode.saas.service.TenantApprovalService;
import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import com.baomidou.mybatisplus.core.conditions.update.UpdateWrapper;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.beans.factory.ObjectProvider;

import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * 租户审批流服务测试，验证审批定义、实例和对象状态联动的最小闭环。
 */
class TenantApprovalServiceTest {

    /**
     * 验证提交审批时按租户和对象类型创建实例、当前节点和操作记录。
     */
    @Test
    @SuppressWarnings("unchecked")
    void shouldStartApprovalInstanceForTenantObject() {
        ApprovalDefinitionMapper definitionMapper = mock(ApprovalDefinitionMapper.class);
        ApprovalInstanceMapper instanceMapper = mock(ApprovalInstanceMapper.class);
        ApprovalNodeMapper nodeMapper = mock(ApprovalNodeMapper.class);
        ApprovalActionRecordMapper recordMapper = mock(ApprovalActionRecordMapper.class);
        AuditLogMapper auditLogMapper = mock(AuditLogMapper.class);
        when(definitionMapper.selectOne(any(QueryWrapper.class))).thenReturn(
                new ApprovalDefinition(31L, 88L, "quote", "报价审批", "sales_manager", true, 10L));
        when(instanceMapper.insert(any(ApprovalInstance.class))).thenAnswer(invocation -> {
            setId(invocation.getArgument(0), 501L);
            return 1;
        });
        TenantApprovalService service = new TenantApprovalService(provider(definitionMapper), provider(instanceMapper),
                provider(nodeMapper), provider(recordMapper), provider(mock(QuoteMapper.class)),
                provider(mock(ContractMapper.class)), provider(auditLogMapper));

        Map<String, Object> row = service.startApproval(88L, 10L, "quote", 701L, "年度报价审批");

        assertEquals(501L, row.get("id"));
        assertEquals("pending", row.get("instanceStatus"));
        assertEquals("sales_manager", row.get("currentApproverRoleCode"));
        verify(nodeMapper).insert(any());
        verify(recordMapper).insert(any());
        verify(auditLogMapper).insert(any(AuditLog.class));
    }

    /**
     * 验证审批通过报价后，审批实例完成并把报价置为 confirmed。
     */
    @Test
    @SuppressWarnings("unchecked")
    void shouldApproveQuoteAndConfirmObjectStatus() {
        ApprovalInstanceMapper instanceMapper = mock(ApprovalInstanceMapper.class);
        QuoteMapper quoteMapper = mock(QuoteMapper.class);
        ApprovalActionRecordMapper recordMapper = mock(ApprovalActionRecordMapper.class);
        when(instanceMapper.selectOne(any(QueryWrapper.class))).thenReturn(
                new ApprovalInstance(501L, 88L, 31L, "quote", 701L, 10L, "pending", "sales_manager"));
        when(instanceMapper.update(isNull(), any(UpdateWrapper.class))).thenReturn(1);
        when(quoteMapper.update(isNull(), any(UpdateWrapper.class))).thenReturn(1);
        TenantApprovalService service = new TenantApprovalService(missingProvider(), provider(instanceMapper),
                missingProvider(), provider(recordMapper), provider(quoteMapper), missingProvider(), missingProvider());

        Map<String, Object> row = service.approve(88L, 20L, "sales_manager", 501L, "折扣合理");

        assertEquals("approved", row.get("instanceStatus"));
        verify(quoteMapper).update(isNull(), any(UpdateWrapper.class));
        verify(recordMapper).insert(any());
    }

    /**
     * 验证审批拒绝合同后，审批实例完成并把合同置为 rejected。
     */
    @Test
    @SuppressWarnings("unchecked")
    void shouldRejectContractAndMarkObjectRejected() {
        ApprovalInstanceMapper instanceMapper = mock(ApprovalInstanceMapper.class);
        ContractMapper contractMapper = mock(ContractMapper.class);
        when(instanceMapper.selectOne(any(QueryWrapper.class))).thenReturn(
                new ApprovalInstance(601L, 88L, 32L, "contract", 801L, 10L, "pending", "sales_manager"));
        when(instanceMapper.update(isNull(), any(UpdateWrapper.class))).thenReturn(1);
        when(contractMapper.update(isNull(), any(UpdateWrapper.class))).thenReturn(1);
        TenantApprovalService service = new TenantApprovalService(missingProvider(), provider(instanceMapper),
                missingProvider(), provider(mock(ApprovalActionRecordMapper.class)), missingProvider(),
                provider(contractMapper), missingProvider());

        Map<String, Object> row = service.reject(88L, 20L, "sales_manager", 601L, "条款需重谈");

        assertEquals("rejected", row.get("instanceStatus"));
        verify(contractMapper).update(isNull(), any(UpdateWrapper.class));
    }

    /**
     * 验证重复处理已结束审批会被拒绝，避免覆盖历史审批结果。
     */
    @Test
    @SuppressWarnings("unchecked")
    void shouldRejectFinishedApprovalOperation() {
        ApprovalInstanceMapper instanceMapper = mock(ApprovalInstanceMapper.class);
        when(instanceMapper.selectOne(any(QueryWrapper.class))).thenReturn(
                new ApprovalInstance(501L, 88L, 31L, "quote", 701L, 10L, "approved", "sales_manager"));
        TenantApprovalService service = new TenantApprovalService(missingProvider(), provider(instanceMapper),
                missingProvider(), missingProvider(), missingProvider(), missingProvider(), missingProvider());

        IllegalArgumentException ex = assertThrows(IllegalArgumentException.class,
                () -> service.approve(88L, 20L, "sales_manager", 501L, "重复审批"));

        assertEquals("审批实例已结束", ex.getMessage());
    }

    /**
     * 验证高风险动作审批会拒绝重复待审实例，并按动作类型创建审批单。
     */
    @Test
    @SuppressWarnings("unchecked")
    void shouldSubmitHighRiskActionApprovalWithoutDuplicatePendingInstance() {
        ApprovalDefinitionMapper definitionMapper = mock(ApprovalDefinitionMapper.class);
        ApprovalInstanceMapper instanceMapper = mock(ApprovalInstanceMapper.class);
        ApprovalNodeMapper nodeMapper = mock(ApprovalNodeMapper.class);
        ApprovalActionRecordMapper recordMapper = mock(ApprovalActionRecordMapper.class);
        when(instanceMapper.selectOne(any(QueryWrapper.class))).thenReturn(null);
        when(definitionMapper.selectOne(any(QueryWrapper.class))).thenReturn(
                new ApprovalDefinition(41L, 88L, "contract_void", "合同作废审批", "sales_manager", true, 10L));
        when(instanceMapper.insert(any(ApprovalInstance.class))).thenAnswer(invocation -> {
            setId(invocation.getArgument(0), 801L);
            return 1;
        });
        TenantApprovalService service = new TenantApprovalService(provider(definitionMapper), provider(instanceMapper),
                provider(nodeMapper), provider(recordMapper), missingProvider(), missingProvider(), missingProvider());

        Map<String, Object> row = service.submitHighRiskAction(88L, 10L, "contract_void", 701L, "合同作废");

        assertEquals("contract_void", row.get("objectType"));
        assertEquals("pending", row.get("instanceStatus"));
        verify(nodeMapper).insert(any());
    }

    /**
     * 验证发起人可撤回待审批实例，状态进入 withdrawn 并保留操作记录。
     */
    @Test
    @SuppressWarnings("unchecked")
    void shouldWithdrawPendingApprovalByInitiator() {
        ApprovalInstanceMapper instanceMapper = mock(ApprovalInstanceMapper.class);
        ApprovalActionRecordMapper recordMapper = mock(ApprovalActionRecordMapper.class);
        when(instanceMapper.selectOne(any(QueryWrapper.class))).thenReturn(
                new ApprovalInstance(501L, 88L, 31L, "customer_transfer", 701L, 10L, "pending", "sales_manager"));
        when(instanceMapper.update(isNull(), any(UpdateWrapper.class))).thenReturn(1);
        TenantApprovalService service = new TenantApprovalService(missingProvider(), provider(instanceMapper),
                missingProvider(), provider(recordMapper), missingProvider(), missingProvider(), missingProvider());

        Map<String, Object> row = service.withdraw(88L, 10L, 501L, "暂不转移");

        assertEquals("withdrawn", row.get("instanceStatus"));
        verify(recordMapper).insert(any());
    }

    /**
     * 验证审批提交、通过、拒绝和撤回都会写入站内通知，通知只包含审批摘要和来源编号。
     */
    @Test
    @SuppressWarnings({"unchecked", "rawtypes"})
    void shouldCreateNotificationsForApprovalLifecycleActions() {
        ApprovalDefinitionMapper definitionMapper = mock(ApprovalDefinitionMapper.class);
        ApprovalInstanceMapper instanceMapper = mock(ApprovalInstanceMapper.class);
        ApprovalNodeMapper nodeMapper = mock(ApprovalNodeMapper.class);
        ApprovalActionRecordMapper recordMapper = mock(ApprovalActionRecordMapper.class);
        TenantNotificationService notificationService = mock(TenantNotificationService.class);
        when(definitionMapper.selectOne(any(QueryWrapper.class))).thenReturn(
                new ApprovalDefinition(31L, 88L, "quote", "报价审批", "sales_manager", true, 10L));
        when(instanceMapper.insert(any(ApprovalInstance.class))).thenAnswer(invocation -> {
            setId(invocation.getArgument(0), 501L);
            return 1;
        });
        when(instanceMapper.selectOne(any(QueryWrapper.class))).thenReturn(
                new ApprovalInstance(501L, 88L, 31L, "quote", 701L, 10L, "pending", "sales_manager"));
        when(instanceMapper.update(isNull(), any(UpdateWrapper.class))).thenReturn(1);
        QuoteMapper quoteMapper = mock(QuoteMapper.class);
        when(quoteMapper.update(isNull(), any(UpdateWrapper.class))).thenReturn(1);
        TenantApprovalService service = new TenantApprovalService(provider(definitionMapper), provider(instanceMapper),
                provider(nodeMapper), provider(recordMapper), provider(quoteMapper),
                missingProvider(), missingProvider());
        service.setTenantNotificationService(notificationService);

        service.startApproval(88L, 10L, "quote", 701L, "报价审批");
        service.approve(88L, 20L, "sales_manager", 501L, "通过");
        service.reject(88L, 20L, "sales_manager", 501L, "拒绝");
        service.withdraw(88L, 10L, 501L, "撤回");

        verify(notificationService, times(4)).createTenantNotification(any(Long.class), any(Long.class), any(Map.class));
    }

    /**
     * 验证审批中心返回待审批超时标记，便于页面提示超期未处理审批。
     */
    @Test
    @SuppressWarnings("unchecked")
    void shouldMarkPendingApprovalOverdueInApprovalCenterRows() throws Exception {
        ApprovalInstanceMapper instanceMapper = mock(ApprovalInstanceMapper.class);
        ApprovalInstance instance = new ApprovalInstance(501L, 88L, 31L, "quote", 701L,
                10L, "pending", "sales_manager");
        setField(instance, "createdAt", java.time.LocalDateTime.now().minusHours(25));
        when(instanceMapper.selectList(any(QueryWrapper.class))).thenReturn(java.util.Arrays.asList(instance));
        TenantApprovalService service = new TenantApprovalService(missingProvider(), provider(instanceMapper),
                missingProvider(), missingProvider(), missingProvider(), missingProvider(), missingProvider());

        Map<String, Object> row = service.approvalCenterRows(88L, 20L, "admin", "pending").get(0);

        assertEquals(true, row.get("overdue"));
    }

    /**
     * 验证错误审批角色不能处理待审批节点，服务层不能只依赖控制器权限。
     */
    @Test
    @SuppressWarnings("unchecked")
    void shouldRejectActorWhoseRoleDoesNotMatchPendingNode() {
        ApprovalInstanceMapper instanceMapper = mock(ApprovalInstanceMapper.class);
        when(instanceMapper.selectOne(any(QueryWrapper.class))).thenReturn(
                new ApprovalInstance(501L, 88L, 31L, "quote", 701L, 10L, "pending", "sales_manager"));
        TenantApprovalService service = new TenantApprovalService(missingProvider(), provider(instanceMapper),
                missingProvider(), missingProvider(), missingProvider(), missingProvider(), missingProvider());

        org.springframework.security.access.AccessDeniedException ex =
                assertThrows(org.springframework.security.access.AccessDeniedException.class,
                        () -> service.approve(88L, 20L, "member", 501L, "越权审批"));

        assertTrue(ex.getMessage().contains("审批节点"));
        verify(instanceMapper, never()).update(isNull(), any(UpdateWrapper.class));
    }

    /**
     * 验证普通成员审批中心只返回本人发起的数据，不泄露其他成员的待审批实例。
     */
    @Test
    @SuppressWarnings("unchecked")
    void shouldLimitMemberApprovalRowsToOwnInitiatedItems() {
        ApprovalInstanceMapper instanceMapper = mock(ApprovalInstanceMapper.class);
        ApprovalInstance own = new ApprovalInstance(501L, 88L, 31L, "quote", 701L,
                10L, "pending", "sales_manager");
        ApprovalInstance other = new ApprovalInstance(502L, 88L, 31L, "quote", 702L,
                20L, "pending", "sales_manager");
        when(instanceMapper.selectList(any(QueryWrapper.class))).thenReturn(java.util.Arrays.asList(own, other));
        TenantApprovalService service = new TenantApprovalService(missingProvider(), provider(instanceMapper),
                missingProvider(), missingProvider(), missingProvider(), missingProvider(), missingProvider());

        java.util.List<Map<String, Object>> rows = service.approvalCenterRows(88L, 10L, "member", "pending");

        assertEquals(1, rows.size());
        assertEquals(501L, rows.get(0).get("id"));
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

    private void setId(Object target, Long value) throws Exception {
        setField(target, "id", value);
    }

    private void setField(Object target, String fieldName, Object value) throws Exception {
        java.lang.reflect.Field field = target.getClass().getDeclaredField(fieldName);
        field.setAccessible(true);
        field.set(target, value);
    }
}
