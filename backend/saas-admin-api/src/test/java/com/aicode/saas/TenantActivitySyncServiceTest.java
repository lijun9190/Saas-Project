package com.aicode.saas;

import com.aicode.saas.module.crm.mapper.CrmActivityMapper;
import com.aicode.saas.module.crm.mapper.CrmActivityRelationMapper;
import com.aicode.saas.module.crm.model.CrmActivity;
import com.aicode.saas.module.crm.model.CrmActivityRelation;
import com.aicode.saas.module.crm.model.Customer;
import com.aicode.saas.module.crm.model.CustomerCommunication;
import com.aicode.saas.module.crm.model.Contract;
import com.aicode.saas.module.crm.model.FollowTask;
import com.aicode.saas.module.crm.model.Lead;
import com.aicode.saas.module.crm.model.LeadFollowRecord;
import com.aicode.saas.module.crm.model.Opportunity;
import com.aicode.saas.module.crm.model.OpportunityStageHistory;
import com.aicode.saas.module.crm.model.Quote;
import com.aicode.saas.module.crm.model.VisitCheckin;
import com.aicode.saas.module.crm.model.VisitPlan;
import com.aicode.saas.module.crm.model.VisitResult;
import com.aicode.saas.service.TenantActivitySyncService;
import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import com.baomidou.mybatisplus.core.conditions.update.UpdateWrapper;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.test.util.ReflectionTestUtils;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * 租户活动同步服务测试，验证业务事实写入后会生成统一活动和对象关联。
 */
class TenantActivitySyncServiceTest {

    /**
     * 验证客户沟通记录会同步为已完成活动，并关联当前客户对象。
     */
    @Test
    @SuppressWarnings("unchecked")
    void shouldInsertCustomerCommunicationActivityWithCustomerRelation() {
        CrmActivityMapper activityMapper = mock(CrmActivityMapper.class);
        CrmActivityRelationMapper relationMapper = mock(CrmActivityRelationMapper.class);
        when(activityMapper.selectOne(any(QueryWrapper.class))).thenReturn(null);
        when(relationMapper.selectOne(any(QueryWrapper.class))).thenReturn(null);
        setInsertedActivityId(activityMapper, 1001L);
        TenantActivitySyncService service = new TenantActivitySyncService(provider(activityMapper), provider(relationMapper));
        Customer customer = new Customer(501L, 88L, "未来客户", 20L, null, "陈总");
        CustomerCommunication communication = new CustomerCommunication(701L, 88L, 501L,
                "phone", "电话确认预算", 10L, LocalDateTime.of(2026, 6, 1, 9, 30));

        service.syncCustomerCommunication(customer, communication);

        ArgumentCaptor<CrmActivity> activityCaptor = ArgumentCaptor.forClass(CrmActivity.class);
        verify(activityMapper).insert(activityCaptor.capture());
        CrmActivity activity = activityCaptor.getValue();
        assertEquals(88L, activity.getTenantId());
        assertEquals("communication", activity.getActivityType());
        assertEquals("phone", activity.getChannel());
        assertEquals(501L, activity.getCustomerId());
        assertEquals(20L, activity.getOwnerUserId());
        assertEquals(10L, activity.getActorUserId());
        assertEquals("completed", activity.getActivityStatus());
        assertEquals("customer_communication:701", activity.getSourceEventKey());
        ArgumentCaptor<CrmActivityRelation> relationCaptor = ArgumentCaptor.forClass(CrmActivityRelation.class);
        verify(relationMapper).insert(relationCaptor.capture());
        assertEquals(1001L, relationCaptor.getValue().getActivityId());
        assertEquals("customer", relationCaptor.getValue().getObjectType());
        assertEquals(501L, relationCaptor.getValue().getObjectId());
    }

    /**
     * 验证线索跟进记录会同步为线索时间线活动，负责人优先继承线索负责人。
     */
    @Test
    @SuppressWarnings("unchecked")
    void shouldInsertLeadFollowActivityWithLeadOwnerAndRelation() {
        CrmActivityMapper activityMapper = mock(CrmActivityMapper.class);
        CrmActivityRelationMapper relationMapper = mock(CrmActivityRelationMapper.class);
        when(activityMapper.selectOne(any(QueryWrapper.class))).thenReturn(null);
        when(relationMapper.selectOne(any(QueryWrapper.class))).thenReturn(null);
        setInsertedActivityId(activityMapper, 1002L);
        TenantActivitySyncService service = new TenantActivitySyncService(provider(activityMapper), provider(relationMapper));
        Lead lead = new Lead(301L, 88L, "预算线索", "官网", 20L);
        LeadFollowRecord record = new LeadFollowRecord(702L, 88L, 301L, 10L, "meeting", "会议沟通");

        service.syncLeadFollowRecord(lead, record);

        ArgumentCaptor<CrmActivity> activityCaptor = ArgumentCaptor.forClass(CrmActivity.class);
        verify(activityMapper).insert(activityCaptor.capture());
        CrmActivity activity = activityCaptor.getValue();
        assertEquals("lead_follow", activity.getActivityType());
        assertEquals("meeting", activity.getChannel());
        assertEquals(301L, activity.getLeadId());
        assertEquals(20L, activity.getOwnerUserId());
        assertEquals("lead_follow_record:702", activity.getSourceEventKey());
        ArgumentCaptor<CrmActivityRelation> relationCaptor = ArgumentCaptor.forClass(CrmActivityRelation.class);
        verify(relationMapper).insert(relationCaptor.capture());
        assertEquals("lead", relationCaptor.getValue().getObjectType());
        assertEquals(301L, relationCaptor.getValue().getObjectId());
    }

    /**
     * 验证已存在跟进任务活动时只更新活动状态和时间，不重复插入主活动。
     */
    @Test
    @SuppressWarnings({"unchecked", "rawtypes"})
    void shouldUpdateExistingFollowTaskActivityWithoutDuplicateInsert() {
        CrmActivityMapper activityMapper = mock(CrmActivityMapper.class);
        CrmActivityRelationMapper relationMapper = mock(CrmActivityRelationMapper.class);
        CrmActivity existing = new CrmActivity(1003L, 88L, "follow_task", null,
                "跟进线索：预算线索", "旧计划", null, "lead", 301L,
                null, 301L, null, 20L, 20L, null,
                LocalDateTime.of(2026, 6, 1, 9, 30), "pending", "normal",
                "follow_task", 801L, "follow_task:801", 20L, 20L);
        when(activityMapper.selectOne(any(QueryWrapper.class))).thenReturn(existing);
        when(relationMapper.selectOne(any(QueryWrapper.class))).thenReturn(null);
        TenantActivitySyncService service = new TenantActivitySyncService(provider(activityMapper), provider(relationMapper));
        FollowTask task = new FollowTask(801L, 88L, 20L, "lead", 301L,
                "跟进线索：预算线索", "已完成沟通", LocalDateTime.of(2026, 6, 1, 9, 30));
        task.complete(LocalDateTime.of(2026, 6, 1, 10, 0));

        service.syncFollowTask(task, 20L);

        verify(activityMapper, never()).insert(any(CrmActivity.class));
        ArgumentCaptor<UpdateWrapper> updateCaptor = ArgumentCaptor.forClass(UpdateWrapper.class);
        verify(activityMapper).update(isNull(), updateCaptor.capture());
        assertTrue(updateCaptor.getValue().getSqlSet().contains("activity_status"));
        assertTrue(updateCaptor.getValue().getSqlSegment().contains("source_event_key"));
        ArgumentCaptor<CrmActivityRelation> relationCaptor = ArgumentCaptor.forClass(CrmActivityRelation.class);
        verify(relationMapper).insert(relationCaptor.capture());
        assertEquals(1003L, relationCaptor.getValue().getActivityId());
        assertEquals("lead", relationCaptor.getValue().getObjectType());
    }

    /**
     * 验证商机阶段历史会同时关联商机和客户，供对象时间线读取。
     */
    @Test
    @SuppressWarnings("unchecked")
    void shouldInsertOpportunityStageActivityWithOpportunityAndCustomerRelations() {
        CrmActivityMapper activityMapper = mock(CrmActivityMapper.class);
        CrmActivityRelationMapper relationMapper = mock(CrmActivityRelationMapper.class);
        when(activityMapper.selectOne(any(QueryWrapper.class))).thenReturn(null);
        when(relationMapper.selectOne(any(QueryWrapper.class))).thenReturn(null);
        setInsertedActivityId(activityMapper, 1004L);
        TenantActivitySyncService service = new TenantActivitySyncService(provider(activityMapper), provider(relationMapper));
        Opportunity opportunity = new Opportunity(901L, 88L, 501L, "专业版续费", 20L,
                128000, "proposal", LocalDate.of(2026, 6, 20), null);
        OpportunityStageHistory history = new OpportunityStageHistory(704L, 88L, 501L,
                901L, "proposal", "won", 10L);

        service.syncOpportunityStageHistory(opportunity, history);

        ArgumentCaptor<CrmActivity> activityCaptor = ArgumentCaptor.forClass(CrmActivity.class);
        verify(activityMapper).insert(activityCaptor.capture());
        assertEquals("opportunity_action", activityCaptor.getValue().getActivityType());
        assertEquals(901L, activityCaptor.getValue().getOpportunityId());
        assertEquals(501L, activityCaptor.getValue().getCustomerId());
        assertEquals("opportunity_stage_history:704", activityCaptor.getValue().getSourceEventKey());
        ArgumentCaptor<CrmActivityRelation> relationCaptor = ArgumentCaptor.forClass(CrmActivityRelation.class);
        verify(relationMapper, org.mockito.Mockito.times(2)).insert(relationCaptor.capture());
        List<CrmActivityRelation> relations = relationCaptor.getAllValues();
        assertTrue(relations.stream().anyMatch(relation -> "opportunity".equals(relation.getObjectType())
                && Long.valueOf(901L).equals(relation.getObjectId())));
        assertTrue(relations.stream().anyMatch(relation -> "customer".equals(relation.getObjectType())
                && Long.valueOf(501L).equals(relation.getObjectId())));
    }

    /**
     * 验证报价创建、修订或审批动作会同时进入报价、商机和客户时间线。
     */
    @Test
    @SuppressWarnings("unchecked")
    void shouldSyncQuoteActivityWithQuoteOpportunityAndCustomerRelations() {
        CrmActivityMapper activityMapper = mock(CrmActivityMapper.class);
        CrmActivityRelationMapper relationMapper = mock(CrmActivityRelationMapper.class);
        when(activityMapper.selectOne(any(QueryWrapper.class))).thenReturn(null);
        when(relationMapper.selectOne(any(QueryWrapper.class))).thenReturn(null);
        setInsertedActivityId(activityMapper, 1008L);
        TenantActivitySyncService service = new TenantActivitySyncService(provider(activityMapper), provider(relationMapper));
        Opportunity opportunity = new Opportunity(901L, 88L, 501L, "专业版采购", 20L,
                128000, "proposal", LocalDate.of(2026, 6, 20), null);
        Quote quote = new Quote(701L, 88L, 901L, "Q-001", "年度报价", "submitted", 128000L, 10L,
                2, 700L, "2026-08-01", "渠道折扣");

        service.syncQuoteActivity(opportunity, quote, "submitted", 10L, "报价提交触发审批");

        ArgumentCaptor<CrmActivity> activityCaptor = ArgumentCaptor.forClass(CrmActivity.class);
        verify(activityMapper).insert(activityCaptor.capture());
        assertEquals("quote_action", activityCaptor.getValue().getActivityType());
        assertEquals("quote", activityCaptor.getValue().getPrimaryObjectType());
        assertEquals(701L, activityCaptor.getValue().getPrimaryObjectId());
        assertEquals(901L, activityCaptor.getValue().getOpportunityId());
        assertEquals(501L, activityCaptor.getValue().getCustomerId());
        assertEquals("quote:701:submitted", activityCaptor.getValue().getSourceEventKey());
        ArgumentCaptor<CrmActivityRelation> relationCaptor = ArgumentCaptor.forClass(CrmActivityRelation.class);
        verify(relationMapper, org.mockito.Mockito.times(3)).insert(relationCaptor.capture());
        assertTrue(relationCaptor.getAllValues().stream()
                .anyMatch(relation -> "quote".equals(relation.getObjectType()) && Long.valueOf(701L).equals(relation.getObjectId())));
        assertTrue(relationCaptor.getAllValues().stream()
                .anyMatch(relation -> "opportunity".equals(relation.getObjectType()) && Long.valueOf(901L).equals(relation.getObjectId())));
        assertTrue(relationCaptor.getAllValues().stream()
                .anyMatch(relation -> "customer".equals(relation.getObjectType()) && Long.valueOf(501L).equals(relation.getObjectId())));
    }

    /**
     * 验证合同生成、变更和续签动作会同时进入合同、商机和客户时间线。
     */
    @Test
    @SuppressWarnings("unchecked")
    void shouldSyncContractActivityWithContractOpportunityAndCustomerRelations() {
        CrmActivityMapper activityMapper = mock(CrmActivityMapper.class);
        CrmActivityRelationMapper relationMapper = mock(CrmActivityRelationMapper.class);
        when(activityMapper.selectOne(any(QueryWrapper.class))).thenReturn(null);
        when(relationMapper.selectOne(any(QueryWrapper.class))).thenReturn(null);
        setInsertedActivityId(activityMapper, 1009L);
        TenantActivitySyncService service = new TenantActivitySyncService(provider(activityMapper), provider(relationMapper));
        Contract contract = new Contract(801L, 88L, 501L, 901L, 701L, "HT-1", "年度合同",
                128000L, LocalDate.now(), LocalDate.now(), LocalDate.now().plusYears(1), "active", 10L,
                2, 800L, "renewal", "年度续签", null, "approved", "standard_contract");

        service.syncContractActivity(contract, "renewal", 10L, "合同续签：年度续签");

        ArgumentCaptor<CrmActivity> activityCaptor = ArgumentCaptor.forClass(CrmActivity.class);
        verify(activityMapper).insert(activityCaptor.capture());
        assertEquals("contract_action", activityCaptor.getValue().getActivityType());
        assertEquals("contract", activityCaptor.getValue().getPrimaryObjectType());
        assertEquals(801L, activityCaptor.getValue().getPrimaryObjectId());
        assertEquals(901L, activityCaptor.getValue().getOpportunityId());
        assertEquals(501L, activityCaptor.getValue().getCustomerId());
        assertEquals("contract:801:renewal", activityCaptor.getValue().getSourceEventKey());
        ArgumentCaptor<CrmActivityRelation> relationCaptor = ArgumentCaptor.forClass(CrmActivityRelation.class);
        verify(relationMapper, org.mockito.Mockito.times(3)).insert(relationCaptor.capture());
        assertTrue(relationCaptor.getAllValues().stream()
                .anyMatch(relation -> "contract".equals(relation.getObjectType()) && Long.valueOf(801L).equals(relation.getObjectId())));
        assertTrue(relationCaptor.getAllValues().stream()
                .anyMatch(relation -> "opportunity".equals(relation.getObjectType()) && Long.valueOf(901L).equals(relation.getObjectId())));
        assertTrue(relationCaptor.getAllValues().stream()
                .anyMatch(relation -> "customer".equals(relation.getObjectType()) && Long.valueOf(501L).equals(relation.getObjectId())));
    }

    /**
     * 验证拜访计划会同步为待处理活动，并同时关联拜访计划和客户以支撑对象时间线审计。
     */
    @Test
    @SuppressWarnings("unchecked")
    void shouldInsertVisitPlanActivityWithVisitAndCustomerRelations() {
        CrmActivityMapper activityMapper = mock(CrmActivityMapper.class);
        CrmActivityRelationMapper relationMapper = mock(CrmActivityRelationMapper.class);
        when(activityMapper.selectOne(any(QueryWrapper.class))).thenReturn(null);
        when(relationMapper.selectOne(any(QueryWrapper.class))).thenReturn(null);
        setInsertedActivityId(activityMapper, 1005L);
        TenantActivitySyncService service = new TenantActivitySyncService(provider(activityMapper), provider(relationMapper));
        VisitPlan plan = new VisitPlan(801L, 88L, "VP-001", 501L, 601L, 20L,
                LocalDateTime.of(2026, 6, 10, 9, 30), "上门确认方案", "planned", 10L);

        service.syncVisitPlan(plan);

        ArgumentCaptor<CrmActivity> activityCaptor = ArgumentCaptor.forClass(CrmActivity.class);
        verify(activityMapper).insert(activityCaptor.capture());
        CrmActivity activity = activityCaptor.getValue();
        assertEquals("visit_plan", activity.getActivityType());
        assertEquals("pending", activity.getActivityStatus());
        assertEquals(801L, activity.getPrimaryObjectId());
        assertEquals(501L, activity.getCustomerId());
        assertEquals("visit_plan:801:plan", activity.getSourceEventKey());
        ArgumentCaptor<CrmActivityRelation> relationCaptor = ArgumentCaptor.forClass(CrmActivityRelation.class);
        verify(relationMapper, org.mockito.Mockito.times(2)).insert(relationCaptor.capture());
        assertTrue(relationCaptor.getAllValues().stream()
                .anyMatch(relation -> "visit_plan".equals(relation.getObjectType())
                        && Long.valueOf(801L).equals(relation.getObjectId())));
        assertTrue(relationCaptor.getAllValues().stream()
                .anyMatch(relation -> "customer".equals(relation.getObjectType())
                        && Long.valueOf(501L).equals(relation.getObjectId())));
    }

    /**
     * 验证拜访签到会同步为已完成活动，并通过客户关联进入客户对象时间线。
     */
    @Test
    @SuppressWarnings("unchecked")
    void shouldInsertVisitCheckinActivityWithVisitAndCustomerRelations() {
        CrmActivityMapper activityMapper = mock(CrmActivityMapper.class);
        CrmActivityRelationMapper relationMapper = mock(CrmActivityRelationMapper.class);
        when(activityMapper.selectOne(any(QueryWrapper.class))).thenReturn(null);
        when(relationMapper.selectOne(any(QueryWrapper.class))).thenReturn(null);
        setInsertedActivityId(activityMapper, 1006L);
        TenantActivitySyncService service = new TenantActivitySyncService(provider(activityMapper), provider(relationMapper));
        VisitPlan plan = new VisitPlan(801L, 88L, "VP-001", 501L, 601L, 20L,
                LocalDateTime.of(2026, 6, 10, 9, 30), "上门确认方案", "checked_in", 10L);
        VisitCheckin checkin = new VisitCheckin(901L, 88L, 801L, 501L, 10L,
                "客户总部", "120.10", "30.20", "已到访", null,
                LocalDateTime.of(2026, 6, 10, 9, 20));

        service.syncVisitCheckin(plan, checkin);

        ArgumentCaptor<CrmActivity> activityCaptor = ArgumentCaptor.forClass(CrmActivity.class);
        verify(activityMapper).insert(activityCaptor.capture());
        CrmActivity activity = activityCaptor.getValue();
        assertEquals("visit_checkin", activity.getActivityType());
        assertEquals("completed", activity.getActivityStatus());
        assertEquals(LocalDateTime.of(2026, 6, 10, 9, 20), activity.getOccurredAt());
        assertEquals("visit_checkin:901", activity.getSourceEventKey());
        ArgumentCaptor<CrmActivityRelation> relationCaptor = ArgumentCaptor.forClass(CrmActivityRelation.class);
        verify(relationMapper, org.mockito.Mockito.times(2)).insert(relationCaptor.capture());
        assertTrue(relationCaptor.getAllValues().stream()
                .anyMatch(relation -> "visit_plan".equals(relation.getObjectType())
                        && Long.valueOf(801L).equals(relation.getObjectId())));
        assertTrue(relationCaptor.getAllValues().stream()
                .anyMatch(relation -> "customer".equals(relation.getObjectType())
                        && Long.valueOf(501L).equals(relation.getObjectId())));
    }

    /**
     * 验证拜访结果会同步为已完成活动，并保留下次跟进时间和下一步动作。
     */
    @Test
    @SuppressWarnings("unchecked")
    void shouldInsertVisitResultActivityWithNextActionAndCustomerRelation() {
        CrmActivityMapper activityMapper = mock(CrmActivityMapper.class);
        CrmActivityRelationMapper relationMapper = mock(CrmActivityRelationMapper.class);
        when(activityMapper.selectOne(any(QueryWrapper.class))).thenReturn(null);
        when(relationMapper.selectOne(any(QueryWrapper.class))).thenReturn(null);
        setInsertedActivityId(activityMapper, 1005L);
        TenantActivitySyncService service = new TenantActivitySyncService(provider(activityMapper), provider(relationMapper));
        VisitResult result = new VisitResult(901L, 88L, 801L, 501L, 20L,
                "客户认可方案", "预算确认中", "三天后提交报价",
                LocalDateTime.of(2026, 6, 5, 10, 0), 10L);

        service.syncVisitResult(result);

        ArgumentCaptor<CrmActivity> activityCaptor = ArgumentCaptor.forClass(CrmActivity.class);
        verify(activityMapper).insert(activityCaptor.capture());
        CrmActivity activity = activityCaptor.getValue();
        assertEquals("visit_result", activity.getActivityType());
        assertEquals("completed", activity.getActivityStatus());
        assertEquals("三天后提交报价", activity.getNextAction());
        assertEquals(LocalDateTime.of(2026, 6, 5, 10, 0), activity.getDueAt());
        ArgumentCaptor<CrmActivityRelation> relationCaptor = ArgumentCaptor.forClass(CrmActivityRelation.class);
        verify(relationMapper, org.mockito.Mockito.times(2)).insert(relationCaptor.capture());
        assertTrue(relationCaptor.getAllValues().stream()
                .anyMatch(relation -> "customer".equals(relation.getObjectType())
                        && Long.valueOf(501L).equals(relation.getObjectId())));
    }

    /**
     * 为插入活动测试补充数据库回填 ID 的行为。
     */
    private void setInsertedActivityId(CrmActivityMapper activityMapper, Long id) {
        when(activityMapper.insert(any(CrmActivity.class))).thenAnswer(invocation -> {
            CrmActivity inserted = invocation.getArgument(0);
            ReflectionTestUtils.setField(inserted, "id", id);
            return 1;
        });
    }

    /**
     * 构造固定依赖的 Provider。
     */
    @SuppressWarnings("unchecked")
    private <T> ObjectProvider<T> provider(T value) {
        ObjectProvider<T> provider = mock(ObjectProvider.class);
        when(provider.getIfAvailable()).thenReturn(value);
        return provider;
    }
}
