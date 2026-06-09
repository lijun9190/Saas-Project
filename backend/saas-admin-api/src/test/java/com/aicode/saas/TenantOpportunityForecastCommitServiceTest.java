package com.aicode.saas;

import com.aicode.saas.module.crm.mapper.OpportunityForecastCommitMapper;
import com.aicode.saas.module.crm.mapper.OpportunityForecastSnapshotMapper;
import com.aicode.saas.module.crm.mapper.OpportunityMapper;
import com.aicode.saas.module.crm.mapper.SalesStageMapper;
import com.aicode.saas.module.crm.model.Opportunity;
import com.aicode.saas.module.crm.model.OpportunityForecastCommit;
import com.aicode.saas.module.crm.model.OpportunityForecastSnapshot;
import com.aicode.saas.module.crm.model.SalesStage;
import com.aicode.saas.service.CrmDataScopeResolver;
import com.aicode.saas.service.TenantOpportunityForecastCommitService;
import com.aicode.saas.service.TenantSalesProcessService;
import com.baomidou.mybatisplus.core.conditions.Wrapper;
import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.test.util.ReflectionTestUtils;

import java.time.LocalDate;
import java.util.Arrays;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * 商机预测提交服务测试，验证 forecast commit 只按服务端可信范围落表并生成商机快照。
 */
class TenantOpportunityForecastCommitServiceTest {

    /**
     * 验证普通成员提交预测时忽略前端伪造的租户和负责人，只固化本人开放商机快照。
     */
    @Test
    void shouldSubmitMemberForecastCommitWithServerScopedSnapshots() {
        OpportunityForecastCommitMapper commitMapper = mock(OpportunityForecastCommitMapper.class);
        OpportunityForecastSnapshotMapper snapshotMapper = mock(OpportunityForecastSnapshotMapper.class);
        OpportunityMapper opportunityMapper = mock(OpportunityMapper.class);
        SalesStageMapper salesStageMapper = mock(SalesStageMapper.class);
        CrmDataScopeResolver scopeResolver = mock(CrmDataScopeResolver.class);
        when(scopeResolver.readableOwnerUserIds(88L, 20L, "member", 99L)).thenReturn(Arrays.asList(20L));
        when(opportunityMapper.selectList(any(QueryWrapper.class))).thenReturn(Arrays.asList(
                opportunity(901L, 88L, 20L, "proposal", "open", 1000000, LocalDate.of(2026, 6, 20)),
                opportunity(902L, 88L, 99L, "proposal", "open", 2000000, LocalDate.of(2026, 6, 21)),
                opportunity(903L, 88L, 20L, "proposal", "open", 3000000, LocalDate.of(2026, 7, 1)),
                opportunity(904L, 99L, 20L, "proposal", "open", 4000000, LocalDate.of(2026, 6, 22))
        ));
        when(salesStageMapper.selectList(any(QueryWrapper.class))).thenReturn(Arrays.asList(
                new SalesStage(null, 88L, "default", "proposal", "方案报价", "open", 50, 10, "", 10, "active")
        ));
        when(commitMapper.selectOne(any(QueryWrapper.class))).thenReturn(null);
        doAnswer(invocation -> {
            OpportunityForecastCommit commit = invocation.getArgument(0);
            ReflectionTestUtils.setField(commit, "id", 700L);
            return 1;
        }).when(commitMapper).insert(any(OpportunityForecastCommit.class));
        TenantOpportunityForecastCommitService service = service(commitMapper, snapshotMapper, opportunityMapper,
                salesStageMapper, scopeResolver);

        Map<String, Object> result = service.submitForecastCommit(88L, 20L, "member", row(
                "tenantId", 999,
                "scopeType", "tenant",
                "ownerUserId", 99,
                "periodType", "month",
                "periodKey", "2026-06",
                "commitAmountCent", 660000,
                "bestCaseAmountCent", 880000,
                "conservativeAmountCent", 440000,
                "note", "本月重点推进方案报价"
        ));

        ArgumentCaptor<OpportunityForecastCommit> commitCaptor = ArgumentCaptor.forClass(OpportunityForecastCommit.class);
        verify(commitMapper).insert(commitCaptor.capture());
        OpportunityForecastCommit commit = commitCaptor.getValue();
        assertEquals(88L, commit.getTenantId());
        assertEquals("owner", commit.getScopeType());
        assertEquals(20L, commit.getOwnerUserId());
        assertNull(commit.getDepartmentId());
        assertEquals("month", commit.getPeriodType());
        assertEquals("2026-06", commit.getPeriodKey());
        assertEquals("default", commit.getPipelineCode());
        assertEquals(660000L, commit.getCommitAmountCent());
        assertEquals(880000L, commit.getBestCaseAmountCent());
        assertEquals(440000L, commit.getConservativeAmountCent());
        assertEquals(20L, commit.getSubmittedBy());
        assertEquals("current", commit.getRevisionStatus());
        assertNull(commit.getRevisedFromId());

        ArgumentCaptor<OpportunityForecastSnapshot> snapshotCaptor = ArgumentCaptor.forClass(OpportunityForecastSnapshot.class);
        verify(snapshotMapper).insert(snapshotCaptor.capture());
        OpportunityForecastSnapshot snapshot = snapshotCaptor.getValue();
        assertEquals(700L, snapshot.getForecastCommitId());
        assertEquals(901L, snapshot.getOpportunityId());
        assertEquals(20L, snapshot.getOwnerUserId());
        assertEquals("proposal", snapshot.getStage());
        assertEquals(1000000L, snapshot.getAmountCent());
        assertEquals(50, snapshot.getWinProbability());
        assertEquals(500000L, snapshot.getForecastAmountCent());
        assertEquals(1, result.get("snapshotCount"));
    }

    /**
     * 验证部门主管和租户管理员分别使用服务端部门范围与全租户范围，前端 owner 不会扩大提交边界。
     */
    @Test
    void shouldResolveManagerAndAdminScopeWithoutTrustingForgedOwner() {
        OpportunityForecastCommitMapper commitMapper = mock(OpportunityForecastCommitMapper.class);
        OpportunityForecastSnapshotMapper snapshotMapper = mock(OpportunityForecastSnapshotMapper.class);
        OpportunityMapper opportunityMapper = mock(OpportunityMapper.class);
        SalesStageMapper salesStageMapper = mock(SalesStageMapper.class);
        CrmDataScopeResolver scopeResolver = mock(CrmDataScopeResolver.class);
        when(scopeResolver.readableOwnerUserIds(88L, 30L, "department_manager", null))
                .thenReturn(Arrays.asList(30L, 31L));
        when(scopeResolver.readableDepartmentIds(88L, 30L, "department_manager", 10L))
                .thenReturn(Arrays.asList(10L));
        when(scopeResolver.readableOwnerUserIds(88L, 10L, "admin", null)).thenReturn(null);
        when(opportunityMapper.selectList(any(QueryWrapper.class))).thenReturn(Arrays.asList(
                opportunity(911L, 88L, 30L, "contract", "open", 1000000, LocalDate.of(2026, 6, 15)),
                opportunity(912L, 88L, 31L, "contract", "open", 2000000, LocalDate.of(2026, 6, 16)),
                opportunity(913L, 88L, 99L, "contract", "open", 3000000, LocalDate.of(2026, 6, 17))
        ));
        when(salesStageMapper.selectList(any(QueryWrapper.class))).thenReturn(Arrays.asList(
                new SalesStage(null, 88L, "default", "contract", "合同确认", "open", 80, 10, "", 10, "active")
        ));
        when(commitMapper.selectOne(any(QueryWrapper.class))).thenReturn(null);
        doAnswer(invocation -> {
            OpportunityForecastCommit commit = invocation.getArgument(0);
            ReflectionTestUtils.setField(commit, "id", commit.getSubmittedBy().equals(30L) ? 710L : 711L);
            return 1;
        }).when(commitMapper).insert(any(OpportunityForecastCommit.class));
        TenantOpportunityForecastCommitService service = service(commitMapper, snapshotMapper, opportunityMapper,
                salesStageMapper, scopeResolver);

        Map<String, Object> managerResult = service.submitForecastCommit(88L, 30L, "department_manager", row(
                "scopeType", "department",
                "departmentId", 10,
                "ownerUserId", 99,
                "periodType", "month",
                "periodKey", "2026-06",
                "commitAmountCent", 1000000
        ));
        Map<String, Object> adminResult = service.submitForecastCommit(88L, 10L, "admin", row(
                "scopeType", "tenant",
                "ownerUserId", 99,
                "periodType", "month",
                "periodKey", "2026-06",
                "commitAmountCent", 2000000
        ));

        ArgumentCaptor<OpportunityForecastCommit> commitCaptor = ArgumentCaptor.forClass(OpportunityForecastCommit.class);
        verify(commitMapper, org.mockito.Mockito.times(2)).insert(commitCaptor.capture());
        List<OpportunityForecastCommit> commits = commitCaptor.getAllValues();
        assertEquals("department", commits.get(0).getScopeType());
        assertNull(commits.get(0).getOwnerUserId());
        assertEquals(10L, commits.get(0).getDepartmentId());
        assertEquals("tenant", commits.get(1).getScopeType());
        assertNull(commits.get(1).getOwnerUserId());
        assertNull(commits.get(1).getDepartmentId());
        assertEquals(2, managerResult.get("snapshotCount"));
        assertEquals(3, adminResult.get("snapshotCount"));
    }

    /**
     * 验证同范围重复提交会记录修正来源，并将上一版 commit 标记为已修正。
     */
    @Test
    void shouldKeepRevisionTrailWhenResubmittingSamePeriodScope() {
        OpportunityForecastCommitMapper commitMapper = mock(OpportunityForecastCommitMapper.class);
        OpportunityForecastSnapshotMapper snapshotMapper = mock(OpportunityForecastSnapshotMapper.class);
        OpportunityMapper opportunityMapper = mock(OpportunityMapper.class);
        SalesStageMapper salesStageMapper = mock(SalesStageMapper.class);
        CrmDataScopeResolver scopeResolver = mock(CrmDataScopeResolver.class);
        OpportunityForecastCommit previous = new OpportunityForecastCommit(600L, 88L, "month", "2026-06",
                "owner", 20L, null, "default", 500000L, 600000L, 400000L, "上一版", 20L, null);
        when(scopeResolver.readableOwnerUserIds(88L, 20L, "member", null)).thenReturn(Arrays.asList(20L));
        when(commitMapper.selectOne(any(QueryWrapper.class))).thenReturn(previous);
        when(opportunityMapper.selectList(any(QueryWrapper.class))).thenReturn(Arrays.asList());
        TenantOpportunityForecastCommitService service = service(commitMapper, snapshotMapper, opportunityMapper,
                salesStageMapper, scopeResolver);

        service.submitForecastCommit(88L, 20L, "member", row(
                "scopeType", "owner",
                "periodType", "month",
                "periodKey", "2026-06",
                "commitAmountCent", 700000
        ));

        ArgumentCaptor<OpportunityForecastCommit> commitCaptor = ArgumentCaptor.forClass(OpportunityForecastCommit.class);
        verify(commitMapper).insert(commitCaptor.capture());
        assertEquals(600L, commitCaptor.getValue().getRevisedFromId());
        ArgumentCaptor<OpportunityForecastCommit> updateCaptor = ArgumentCaptor.forClass(OpportunityForecastCommit.class);
        verify(commitMapper).update(updateCaptor.capture(), any(Wrapper.class));
        assertEquals("revised", updateCaptor.getValue().getRevisionStatus());
    }

    private TenantOpportunityForecastCommitService service(OpportunityForecastCommitMapper commitMapper,
                                                           OpportunityForecastSnapshotMapper snapshotMapper,
                                                           OpportunityMapper opportunityMapper,
                                                           SalesStageMapper salesStageMapper,
                                                           CrmDataScopeResolver scopeResolver) {
        TenantSalesProcessService processService = new TenantSalesProcessService(missingProvider(),
                provider(salesStageMapper), missingProvider(), missingProvider());
        return new TenantOpportunityForecastCommitService(provider(commitMapper), provider(snapshotMapper),
                provider(opportunityMapper), provider(processService), provider(scopeResolver));
    }

    private Opportunity opportunity(Long id, Long tenantId, Long ownerUserId, String stage, String status,
                                    Integer amountCent, LocalDate expectedCloseDate) {
        Opportunity opportunity = new Opportunity(id, tenantId, 501L, "预测商机", ownerUserId,
                amountCent, stage, expectedCloseDate, null);
        opportunity.changeStage(stage, status);
        return opportunity;
    }

    private Map<String, Object> row(Object... values) {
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
}
