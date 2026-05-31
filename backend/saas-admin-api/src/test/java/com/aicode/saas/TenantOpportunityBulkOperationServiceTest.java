package com.aicode.saas;

import com.aicode.saas.module.audit.mapper.AuditLogMapper;
import com.aicode.saas.module.audit.model.AuditLog;
import com.aicode.saas.module.crm.mapper.OpportunityMapper;
import com.aicode.saas.module.crm.mapper.OpportunityStageHistoryMapper;
import com.aicode.saas.module.crm.model.Opportunity;
import com.aicode.saas.module.crm.model.OpportunityStageHistory;
import com.aicode.saas.module.system.mapper.UserAccountMapper;
import com.aicode.saas.module.system.model.UserAccount;
import com.aicode.saas.module.tenant.mapper.TenantMemberMapper;
import com.aicode.saas.module.tenant.model.TenantMember;
import com.aicode.saas.service.TenantOpportunityBulkOperationService;
import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.beans.factory.ObjectProvider;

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
}
