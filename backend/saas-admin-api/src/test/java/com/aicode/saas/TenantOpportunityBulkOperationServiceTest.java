package com.aicode.saas;

import com.aicode.saas.module.audit.mapper.AuditLogMapper;
import com.aicode.saas.module.audit.model.AuditLog;
import com.aicode.saas.module.crm.mapper.OpportunityMapper;
import com.aicode.saas.module.crm.mapper.OpportunityStageHistoryMapper;
import com.aicode.saas.module.crm.mapper.SalesStageMapper;
import com.aicode.saas.module.crm.model.Opportunity;
import com.aicode.saas.module.crm.model.OpportunityStageHistory;
import com.aicode.saas.module.crm.model.SalesStage;
import com.aicode.saas.module.system.mapper.UserAccountMapper;
import com.aicode.saas.module.system.model.UserAccount;
import com.aicode.saas.module.tenant.mapper.TenantMemberMapper;
import com.aicode.saas.module.tenant.model.TenantMember;
import com.aicode.saas.service.TenantOpportunityBulkOperationService;
import com.aicode.saas.service.TenantSalesProcessService;
import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.test.util.ReflectionTestUtils;

import java.time.LocalDate;
import java.util.Arrays;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * 租户商机批量操作服务测试，验证批量分配、改阶段和关闭无效商机的租户边界。
 */
class TenantOpportunityBulkOperationServiceTest {

    /**
     * 验证批量分配会校验目标成员、按租户更新商机并写入高风险审计。
     */
    @Test
    @SuppressWarnings("unchecked")
    void shouldBulkAssignOpportunitiesWithinTenantAndWriteAudit() {
        OpportunityMapper opportunityMapper = mock(OpportunityMapper.class);
        TenantMemberMapper memberMapper = mock(TenantMemberMapper.class);
        UserAccountMapper userAccountMapper = mock(UserAccountMapper.class);
        AuditLogMapper auditLogMapper = mock(AuditLogMapper.class);
        Opportunity mine = new Opportunity(901L, 88L, 501L, "本人商机", 20L, 100000,
                "proposal", LocalDate.now(), null);
        Opportunity otherTenant = new Opportunity(902L, 99L, 502L, "外租户商机", 20L, 100000,
                "proposal", LocalDate.now(), null);
        when(memberMapper.selectOne(any(QueryWrapper.class))).thenReturn(new TenantMember(1L, 88L, 30L, "member"));
        when(userAccountMapper.selectById(30L)).thenReturn(new UserAccount(30L, "销售B", "b@example.com", "[REDACTED]"));
        when(opportunityMapper.selectList(any(QueryWrapper.class))).thenReturn(Arrays.asList(mine, otherTenant));
        TenantOpportunityBulkOperationService service = new TenantOpportunityBulkOperationService(
                provider(opportunityMapper), provider(memberMapper), provider(userAccountMapper),
                provider(auditLogMapper), missingProvider());

        Map<String, Object> result = service.bulkAssign(88L, 10L, "admin",
                Arrays.asList(901L, 902L), 30L);

        assertEquals(1, result.get("successCount"));
        assertEquals(1, result.get("failureCount"));
        ArgumentCaptor<Opportunity> opportunityCaptor = ArgumentCaptor.forClass(Opportunity.class);
        ArgumentCaptor<QueryWrapper> queryCaptor = ArgumentCaptor.forClass(QueryWrapper.class);
        verify(opportunityMapper).update(opportunityCaptor.capture(), queryCaptor.capture());
        assertEquals(30L, opportunityCaptor.getValue().getOwnerUserId());
        assertTrue(queryCaptor.getValue().getSqlSegment().contains("tenant_id"));
        verify(auditLogMapper).insert(any(AuditLog.class));
    }

    /**
     * 验证普通成员批量改阶段只能处理本人商机，并为成功变更写入阶段历史。
     */
    @Test
    @SuppressWarnings("unchecked")
    void shouldBulkChangeStageOnlyForReadableOpportunitiesAndRecordHistory() {
        OpportunityMapper opportunityMapper = mock(OpportunityMapper.class);
        OpportunityStageHistoryMapper historyMapper = mock(OpportunityStageHistoryMapper.class);
        Opportunity mine = new Opportunity(901L, 88L, 501L, "本人商机", 20L, 100000,
                "proposal", LocalDate.now(), null);
        Opportunity otherOwner = new Opportunity(902L, 88L, 502L, "他人商机", 21L, 100000,
                "proposal", LocalDate.now(), null);
        when(opportunityMapper.selectList(any(QueryWrapper.class))).thenReturn(Arrays.asList(mine, otherOwner));
        TenantOpportunityBulkOperationService service = new TenantOpportunityBulkOperationService(
                provider(opportunityMapper), missingProvider(), missingProvider(), missingProvider(),
                provider(historyMapper));

        Map<String, Object> result = service.bulkChangeStage(88L, 20L, "member",
                Arrays.asList(901L, 902L), "negotiation");

        assertEquals(1, result.get("successCount"));
        assertEquals(1, result.get("failureCount"));
        verify(opportunityMapper).update(any(Opportunity.class), any(QueryWrapper.class));
        ArgumentCaptor<OpportunityStageHistory> historyCaptor = ArgumentCaptor.forClass(OpportunityStageHistory.class);
        verify(historyMapper).insert(historyCaptor.capture());
        assertEquals("proposal", historyCaptor.getValue().getFromStage());
        assertEquals("negotiation", historyCaptor.getValue().getToStage());
        verify(opportunityMapper, never()).updateById(any(Opportunity.class));
    }

    /**
     * 验证部门主管批量推进商机时只能处理服务端部门范围内的负责人商机。
     */
    @Test
    @SuppressWarnings("unchecked")
    void shouldAllowDepartmentManagerBulkChangeStageWithinDepartmentScope() {
        OpportunityMapper opportunityMapper = mock(OpportunityMapper.class);
        OpportunityStageHistoryMapper historyMapper = mock(OpportunityStageHistoryMapper.class);
        TenantMemberMapper memberMapper = mock(TenantMemberMapper.class);
        Opportunity departmentOpportunity = new Opportunity(901L, 88L, 501L, "部门内商机", 21L,
                100000, "proposal", LocalDate.now(), null);
        Opportunity outsiderOpportunity = new Opportunity(902L, 88L, 502L, "部门外商机", 31L,
                100000, "proposal", LocalDate.now(), null);
        when(opportunityMapper.selectList(any(QueryWrapper.class)))
                .thenReturn(Arrays.asList(departmentOpportunity, outsiderOpportunity));
        when(memberMapper.selectOne(any(QueryWrapper.class)))
                .thenReturn(member(701L, 88L, 20L, "department_manager", 30L));
        when(memberMapper.selectList(any(QueryWrapper.class))).thenReturn(Arrays.asList(
                member(701L, 88L, 20L, "department_manager", 30L),
                member(702L, 88L, 21L, "member", 30L)
        ));
        TenantOpportunityBulkOperationService service = new TenantOpportunityBulkOperationService(
                provider(opportunityMapper), provider(memberMapper), missingProvider(), missingProvider(),
                provider(historyMapper));

        Map<String, Object> result = service.bulkChangeStage(88L, 20L, "department_manager",
                Arrays.asList(901L, 902L), "negotiation");

        assertEquals(1, result.get("successCount"));
        assertEquals(1, result.get("failureCount"));
        ArgumentCaptor<Opportunity> opportunityCaptor = ArgumentCaptor.forClass(Opportunity.class);
        verify(opportunityMapper).update(opportunityCaptor.capture(), any(QueryWrapper.class));
        assertEquals(21L, opportunityCaptor.getValue().getOwnerUserId());
        assertEquals("negotiation", opportunityCaptor.getValue().getStage());
        verify(historyMapper).insert(any(OpportunityStageHistory.class));
    }

    /**
     * 验证批量改阶段同样按租户销售流程校验预计成交日，不能绕过单条阶段推进准入规则。
     */
    @Test
    @SuppressWarnings("unchecked")
    void shouldRejectBulkStageWhenRequiredExpectedCloseDateMissing() {
        OpportunityMapper opportunityMapper = mock(OpportunityMapper.class);
        SalesStageMapper salesStageMapper = mock(SalesStageMapper.class);
        Opportunity opportunity = new Opportunity(901L, 88L, 501L, "缺预计成交日商机", 20L,
                100000, "proposal", null, null);
        when(opportunityMapper.selectList(any(QueryWrapper.class))).thenReturn(Arrays.asList(opportunity));
        when(salesStageMapper.selectList(any(QueryWrapper.class))).thenReturn(Arrays.asList(
                new SalesStage(null, 88L, "default", "proposal", "报价方案", "open", 40, 14, "", 20, "active"),
                new SalesStage(null, 88L, "default", "contract", "合同确认", "open", 80, 21, "expectedCloseDate", 30, "active")
        ));
        TenantSalesProcessService salesProcessService = new TenantSalesProcessService(missingProvider(),
                provider(salesStageMapper), missingProvider(), missingProvider());
        TenantOpportunityBulkOperationService service = new TenantOpportunityBulkOperationService(
                provider(opportunityMapper), missingProvider(), missingProvider(), missingProvider(),
                missingProvider(), provider(salesProcessService));

        Map<String, Object> result = service.bulkChangeStage(88L, 20L, "member",
                Arrays.asList(901L), map("stage", "contract"));

        assertEquals(0, result.get("successCount"));
        assertEquals(1, result.get("failureCount"));
        assertTrue(String.valueOf(result.get("failures")).contains("推进到该阶段必须填写预计成交日"));
        verify(opportunityMapper, never()).update(any(Opportunity.class), any(QueryWrapper.class));
    }

    /**
     * 验证批量进入输单阶段必须提交完整输单原因、竞品、复盘和下一步建议。
     */
    @Test
    @SuppressWarnings("unchecked")
    void shouldRejectBulkLostStageWhenReviewFieldsMissing() {
        OpportunityMapper opportunityMapper = mock(OpportunityMapper.class);
        SalesStageMapper salesStageMapper = mock(SalesStageMapper.class);
        Opportunity opportunity = new Opportunity(901L, 88L, 501L, "输单缺复盘商机", 20L,
                100000, "proposal", LocalDate.now().plusDays(5), null);
        when(opportunityMapper.selectList(any(QueryWrapper.class))).thenReturn(Arrays.asList(opportunity));
        when(salesStageMapper.selectList(any(QueryWrapper.class))).thenReturn(Arrays.asList(
                new SalesStage(null, 88L, "default", "proposal", "报价方案", "open", 40, 14, "", 20, "active"),
                new SalesStage(null, 88L, "default", "lost", "输单", "lost", 0, 0, "lossReason", 30, "active")
        ));
        TenantSalesProcessService salesProcessService = new TenantSalesProcessService(missingProvider(),
                provider(salesStageMapper), missingProvider(), missingProvider());
        TenantOpportunityBulkOperationService service = new TenantOpportunityBulkOperationService(
                provider(opportunityMapper), missingProvider(), missingProvider(), missingProvider(),
                missingProvider(), provider(salesProcessService));

        Map<String, Object> result = service.bulkChangeStage(88L, 20L, "member",
                Arrays.asList(901L), map(
                        "stage", "lost",
                        "lossReason", "价格过高",
                        "lostCompetitor", "竞品A"
                ));

        assertEquals(0, result.get("successCount"));
        assertEquals(1, result.get("failureCount"));
        assertTrue(String.valueOf(result.get("failures")).contains("输单复盘说明和下一步建议不能为空"));
        verify(opportunityMapper, never()).update(any(Opportunity.class), any(QueryWrapper.class));
    }

    /**
     * 验证关闭无效商机会落到当前管道的输单语义阶段，而不是固定依赖 lost 阶段编码。
     */
    @Test
    @SuppressWarnings("unchecked")
    void shouldCloseInvalidOpportunityWithConfiguredLostStageCode() {
        OpportunityMapper opportunityMapper = mock(OpportunityMapper.class);
        SalesStageMapper salesStageMapper = mock(SalesStageMapper.class);
        Opportunity opportunity = new Opportunity(901L, 88L, 501L, "自定义输单阶段商机", 20L,
                100000, "proposal", LocalDate.now().plusDays(5), null);
        when(opportunityMapper.selectList(any(QueryWrapper.class))).thenReturn(Arrays.asList(opportunity));
        when(salesStageMapper.selectList(any(QueryWrapper.class))).thenReturn(Arrays.asList(
                new SalesStage(null, 88L, "default", "proposal", "报价方案", "open", 40, 14, "", 20, "active"),
                new SalesStage(null, 88L, "default", "closed_lost", "关闭输单", "lost", 0, 0, "lossReason", 30, "active")
        ));
        TenantSalesProcessService salesProcessService = new TenantSalesProcessService(missingProvider(),
                provider(salesStageMapper), missingProvider(), missingProvider());
        TenantOpportunityBulkOperationService service = new TenantOpportunityBulkOperationService(
                provider(opportunityMapper), missingProvider(), missingProvider(), missingProvider(),
                missingProvider(), provider(salesProcessService));

        Map<String, Object> result = service.bulkCloseInvalid(88L, 20L, "member",
                Arrays.asList(901L), map(
                        "lossReason", "无效商机",
                        "lostCompetitor", "无明确竞品",
                        "lostReview", "客户需求与产品能力不匹配",
                        "lostNextStep", "归档历史记录"
                ));

        assertEquals(1, result.get("successCount"));
        ArgumentCaptor<Opportunity> opportunityCaptor = ArgumentCaptor.forClass(Opportunity.class);
        verify(opportunityMapper).update(opportunityCaptor.capture(), any(QueryWrapper.class));
        assertEquals("closed_lost", opportunityCaptor.getValue().getStage());
        assertEquals("lost", opportunityCaptor.getValue().getStatus());
    }

    /**
     * 验证批量关闭无效商机要写入独立关闭类型和阶段历史快照，避免与普通输单复盘口径混淆。
     */
    @Test
    @SuppressWarnings("unchecked")
    void shouldCloseInvalidOpportunityWithInvalidCloseReviewSnapshot() {
        OpportunityMapper opportunityMapper = mock(OpportunityMapper.class);
        OpportunityStageHistoryMapper historyMapper = mock(OpportunityStageHistoryMapper.class);
        Opportunity opportunity = new Opportunity(901L, 88L, 501L, "无效关闭商机", 20L,
                100000, "proposal", LocalDate.now().plusDays(5), null);
        when(opportunityMapper.selectList(any(QueryWrapper.class))).thenReturn(Arrays.asList(opportunity));
        TenantOpportunityBulkOperationService service = new TenantOpportunityBulkOperationService(
                provider(opportunityMapper), missingProvider(), missingProvider(), missingProvider(),
                provider(historyMapper));

        Map<String, Object> result = service.bulkCloseInvalid(88L, 20L, "member",
                Arrays.asList(901L), map(
                        "closeReason", "客户需求与产品能力不匹配",
                        "closeCompetitor", "无明确竞品",
                        "closeReview", "售前确认该线索暂不适合继续推进",
                        "closeNextStep", "归档并保留后续唤醒"
                ));

        assertEquals(1, result.get("successCount"));
        ArgumentCaptor<Opportunity> opportunityCaptor = ArgumentCaptor.forClass(Opportunity.class);
        verify(opportunityMapper).update(opportunityCaptor.capture(), any(QueryWrapper.class));
        assertEquals("invalid", ReflectionTestUtils.getField(opportunityCaptor.getValue(), "closeType"));
        assertEquals("客户需求与产品能力不匹配", ReflectionTestUtils.getField(opportunityCaptor.getValue(), "closeReason"));
        ArgumentCaptor<OpportunityStageHistory> historyCaptor = ArgumentCaptor.forClass(OpportunityStageHistory.class);
        verify(historyMapper).insert(historyCaptor.capture());
        assertEquals("invalid", ReflectionTestUtils.getField(historyCaptor.getValue(), "closeType"));
        assertEquals("归档并保留后续唤醒", ReflectionTestUtils.getField(historyCaptor.getValue(), "closeNextStep"));
    }

    private Map<String, Object> map(Object... values) {
        java.util.Map<String, Object> data = new java.util.LinkedHashMap<>();
        for (int i = 0; i < values.length; i += 2) {
            data.put(String.valueOf(values[i]), values[i + 1]);
        }
        return data;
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

    private TenantMember member(Long id, Long tenantId, Long userId, String roleCode, Long departmentId) {
        TenantMember member = new TenantMember(id, tenantId, userId, roleCode);
        member.assignDepartment(departmentId);
        return member;
    }
}
