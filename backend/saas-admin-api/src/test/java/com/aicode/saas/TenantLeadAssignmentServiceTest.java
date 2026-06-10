package com.aicode.saas;

import com.aicode.saas.module.audit.mapper.AuditLogMapper;
import com.aicode.saas.module.audit.model.AuditLog;
import com.aicode.saas.module.crm.mapper.FollowTaskMapper;
import com.aicode.saas.module.crm.mapper.LeadAssignmentHistoryMapper;
import com.aicode.saas.module.crm.mapper.LeadMapper;
import com.aicode.saas.module.crm.model.FollowTask;
import com.aicode.saas.module.crm.model.Lead;
import com.aicode.saas.module.crm.model.LeadAssignmentHistory;
import com.aicode.saas.module.system.mapper.UserAccountMapper;
import com.aicode.saas.module.system.model.UserAccount;
import com.aicode.saas.module.tenant.mapper.TenantMemberMapper;
import com.aicode.saas.module.tenant.model.TenantMember;
import com.aicode.saas.service.TenantAssignmentRuleService;
import com.aicode.saas.service.TenantLeadAssignmentService;
import com.aicode.saas.service.TenantNotificationService;
import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.beans.factory.ObjectProvider;

import java.util.Arrays;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * 租户线索分配服务测试，验证负责人分配、自动分配和分配历史从旧控制台门面迁入独立领域服务。
 */
class TenantLeadAssignmentServiceTest {

    /**
     * 验证单条分配会校验当前租户可用成员，更新线索负责人并创建历史和首次跟进任务。
     */
    @Test
    @SuppressWarnings("unchecked")
    void shouldAssignTenantLeadAndCreateHistoryAndFollowTask() {
        LeadMapper leadMapper = mock(LeadMapper.class);
        TenantMemberMapper tenantMemberMapper = mock(TenantMemberMapper.class);
        UserAccountMapper userAccountMapper = mock(UserAccountMapper.class);
        LeadAssignmentHistoryMapper historyMapper = mock(LeadAssignmentHistoryMapper.class);
        FollowTaskMapper followTaskMapper = mock(FollowTaskMapper.class);
        AuditLogMapper auditLogMapper = mock(AuditLogMapper.class);
        TenantNotificationService notificationService = mock(TenantNotificationService.class);
        when(leadMapper.selectOne(any(QueryWrapper.class))).thenReturn(new Lead(301L, 88L, "未来科技", "官网", 10L));
        when(tenantMemberMapper.selectOne(any(QueryWrapper.class))).thenReturn(new TenantMember(1L, 88L, 20L, "member"));
        when(userAccountMapper.selectById(20L)).thenReturn(new UserAccount(20L, "销售B", "sales-b@example.com", "hash"));
        TenantLeadAssignmentService service = new TenantLeadAssignmentService(provider(leadMapper),
                provider(tenantMemberMapper), provider(userAccountMapper), provider(auditLogMapper));
        service.setLeadAssignmentHistoryMapper(historyMapper);
        service.setFollowTaskMapper(followTaskMapper);
        service.setTenantNotificationService(notificationService);

        Map<String, Object> result = service.assignTenantLead(88L, 10L, 301L, map("ownerUserId", 20L));

        assertEquals(20L, result.get("ownerUserId"));
        ArgumentCaptor<QueryWrapper> updateCaptor = ArgumentCaptor.forClass(QueryWrapper.class);
        verify(leadMapper).update(any(Lead.class), updateCaptor.capture());
        assertTrue(updateCaptor.getValue().getSqlSegment().contains("tenant_id"));
        assertTrue(updateCaptor.getValue().getSqlSegment().contains("id"));
        ArgumentCaptor<LeadAssignmentHistory> historyCaptor = ArgumentCaptor.forClass(LeadAssignmentHistory.class);
        verify(historyMapper).insert(historyCaptor.capture());
        assertEquals(88L, historyCaptor.getValue().getTenantId());
        assertEquals(301L, historyCaptor.getValue().getLeadId());
        assertEquals(10L, historyCaptor.getValue().getFromOwnerUserId());
        assertEquals(20L, historyCaptor.getValue().getToOwnerUserId());
        ArgumentCaptor<FollowTask> taskCaptor = ArgumentCaptor.forClass(FollowTask.class);
        verify(followTaskMapper).insert(taskCaptor.capture());
        assertEquals(88L, taskCaptor.getValue().getTenantId());
        assertEquals(20L, taskCaptor.getValue().getOwnerUserId());
        assertEquals("lead", taskCaptor.getValue().getSourceType());
        assertEquals(301L, taskCaptor.getValue().getSourceId());
        assertNotNull(taskCaptor.getValue().getDueAt());
        ArgumentCaptor<Map> notificationCaptor = ArgumentCaptor.forClass(Map.class);
        verify(notificationService).createTenantNotification(org.mockito.Mockito.eq(88L),
                org.mockito.Mockito.eq(20L), notificationCaptor.capture());
        assertEquals("lead_assigned", notificationCaptor.getValue().get("notificationType"));
        assertEquals("lead", notificationCaptor.getValue().get("sourceType"));
        assertEquals(301L, notificationCaptor.getValue().get("sourceId"));
        verify(auditLogMapper, times(2)).insert(any(AuditLog.class));
    }

    /**
     * 验证分配通知属于旁路能力，通知组件失败不能阻断负责人更新和分配历史写入。
     */
    @Test
    @SuppressWarnings("unchecked")
    void shouldNotBlockLeadAssignmentWhenNotificationFails() {
        LeadMapper leadMapper = mock(LeadMapper.class);
        TenantMemberMapper tenantMemberMapper = mock(TenantMemberMapper.class);
        UserAccountMapper userAccountMapper = mock(UserAccountMapper.class);
        LeadAssignmentHistoryMapper historyMapper = mock(LeadAssignmentHistoryMapper.class);
        FollowTaskMapper followTaskMapper = mock(FollowTaskMapper.class);
        TenantNotificationService notificationService = mock(TenantNotificationService.class);
        when(leadMapper.selectOne(any(QueryWrapper.class))).thenReturn(new Lead(301L, 88L, "未来科技", "官网", 10L));
        when(tenantMemberMapper.selectOne(any(QueryWrapper.class))).thenReturn(new TenantMember(1L, 88L, 20L, "member"));
        when(userAccountMapper.selectById(20L)).thenReturn(new UserAccount(20L, "销售B", "sales-b@example.com", "hash"));
        when(notificationService.createTenantNotification(any(Long.class), any(Long.class), any(Map.class)))
                .thenThrow(new IllegalStateException("通知组件不可用"));
        TenantLeadAssignmentService service = new TenantLeadAssignmentService(provider(leadMapper),
                provider(tenantMemberMapper), provider(userAccountMapper), missingProvider());
        service.setLeadAssignmentHistoryMapper(historyMapper);
        service.setFollowTaskMapper(followTaskMapper);
        service.setTenantNotificationService(notificationService);

        Map<String, Object> result = service.assignTenantLead(88L, 10L, 301L, map("ownerUserId", 20L));

        assertEquals(20L, result.get("ownerUserId"));
        verify(leadMapper).update(any(Lead.class), any(QueryWrapper.class));
        verify(historyMapper).insert(any(LeadAssignmentHistory.class));
        verify(followTaskMapper).insert(any(FollowTask.class));
        verify(notificationService).createTenantNotification(any(Long.class), any(Long.class), any(Map.class));
    }

    /**
     * 验证主管可从线索池领取未分配线索，领取后负责人变为当前用户并写入分配历史。
     */
    @Test
    @SuppressWarnings("unchecked")
    void shouldClaimUnassignedTenantLeadFromPool() {
        LeadMapper leadMapper = mock(LeadMapper.class);
        TenantMemberMapper tenantMemberMapper = mock(TenantMemberMapper.class);
        UserAccountMapper userAccountMapper = mock(UserAccountMapper.class);
        LeadAssignmentHistoryMapper historyMapper = mock(LeadAssignmentHistoryMapper.class);
        FollowTaskMapper followTaskMapper = mock(FollowTaskMapper.class);
        TenantNotificationService notificationService = mock(TenantNotificationService.class);
        when(leadMapper.selectOne(any(QueryWrapper.class))).thenReturn(new Lead(301L, 88L, "池中线索", "官网", null));
        when(tenantMemberMapper.selectOne(any(QueryWrapper.class))).thenReturn(new TenantMember(1L, 88L, 20L, "department_manager"));
        when(userAccountMapper.selectById(20L)).thenReturn(new UserAccount(20L, "主管", "manager@example.com", "hash"));
        TenantLeadAssignmentService service = new TenantLeadAssignmentService(provider(leadMapper),
                provider(tenantMemberMapper), provider(userAccountMapper), missingProvider());
        service.setLeadAssignmentHistoryMapper(historyMapper);
        service.setFollowTaskMapper(followTaskMapper);
        service.setTenantNotificationService(notificationService);

        Map<String, Object> result = service.claimUnassignedTenantLead(88L, 20L, 301L);

        assertEquals(20L, result.get("ownerUserId"));
        ArgumentCaptor<QueryWrapper> loadCaptor = ArgumentCaptor.forClass(QueryWrapper.class);
        verify(leadMapper).selectOne(loadCaptor.capture());
        assertTrue(loadCaptor.getValue().getSqlSegment().contains("owner_user_id IS NULL"));
        verify(historyMapper).insert(any(LeadAssignmentHistory.class));
        verify(followTaskMapper).insert(any(FollowTask.class));
        verify(notificationService, org.mockito.Mockito.never())
                .createTenantNotification(any(Long.class), any(Long.class), any(Map.class));
    }

    /**
     * 验证自动分配按候选成员当前线索负载选择负责人，并在每次分配后更新负载基线。
     */
    @Test
    @SuppressWarnings("unchecked")
    void shouldAutoAssignTenantLeadsByLowestOwnerLoad() {
        LeadMapper leadMapper = mock(LeadMapper.class);
        TenantMemberMapper tenantMemberMapper = mock(TenantMemberMapper.class);
        UserAccountMapper userAccountMapper = mock(UserAccountMapper.class);
        LeadAssignmentHistoryMapper historyMapper = mock(LeadAssignmentHistoryMapper.class);
        FollowTaskMapper followTaskMapper = mock(FollowTaskMapper.class);
        when(tenantMemberMapper.selectList(any(QueryWrapper.class))).thenReturn(Arrays.asList(
                new TenantMember(1L, 88L, 20L, "member"),
                new TenantMember(2L, 88L, 21L, "member")
        ));
        when(userAccountMapper.selectById(20L)).thenReturn(new UserAccount(20L, "销售B", "sales-b@example.com", "hash"));
        when(userAccountMapper.selectById(21L)).thenReturn(new UserAccount(21L, "销售C", "sales-c@example.com", "hash"));
        when(leadMapper.selectCount(any(QueryWrapper.class))).thenReturn(2L, 0L);
        when(leadMapper.selectOne(any(QueryWrapper.class))).thenReturn(
                new Lead(301L, 88L, "未来科技", "官网", null),
                new Lead(302L, 88L, "北辰制造", "展会", null)
        );
        TenantLeadAssignmentService service = new TenantLeadAssignmentService(provider(leadMapper),
                provider(tenantMemberMapper), provider(userAccountMapper), missingProvider());
        service.setLeadAssignmentHistoryMapper(historyMapper);
        service.setFollowTaskMapper(followTaskMapper);

        Map<String, Object> result = service.autoAssignTenantLeads(88L, 10L,
                map("tenantId", 999L, "leadIds", Arrays.asList(301L, 302L)));

        assertEquals(2, result.get("assignedCount"));
        List<Map<String, Object>> assignments = (List<Map<String, Object>>) result.get("assignments");
        assertEquals(21L, assignments.get(0).get("ownerUserId"));
        assertEquals(21L, assignments.get(1).get("ownerUserId"));
        verify(historyMapper, times(2)).insert(any(LeadAssignmentHistory.class));
        verify(followTaskMapper, times(2)).insert(any(FollowTask.class));
    }

    /**
     * 验证自动分配接入规则候选服务时，优先使用候选服务返回的可用负责人和队列信息。
     */
    @Test
    @SuppressWarnings("unchecked")
    void shouldAutoAssignTenantLeadByRuleCandidateAndMarkQueueAssigned() {
        LeadMapper leadMapper = mock(LeadMapper.class);
        TenantMemberMapper tenantMemberMapper = mock(TenantMemberMapper.class);
        UserAccountMapper userAccountMapper = mock(UserAccountMapper.class);
        LeadAssignmentHistoryMapper historyMapper = mock(LeadAssignmentHistoryMapper.class);
        FollowTaskMapper followTaskMapper = mock(FollowTaskMapper.class);
        TenantAssignmentRuleService ruleService = mock(TenantAssignmentRuleService.class);
        Lead lead = new Lead(301L, 88L, "官网线索", "官网", null);
        lead.enterQueue(11L);
        when(leadMapper.selectOne(any(QueryWrapper.class))).thenReturn(lead);
        when(ruleService.calculateTenantAssignmentCandidates(eq(88L), any(Map.class))).thenReturn(map(
                "candidates", Arrays.asList(map(
                        "memberUserId", 21L,
                        "queueId", 11L,
                        "queueName", "官网队列",
                        "capacity", 10,
                        "currentLoad", 2
                ))
        ));
        when(tenantMemberMapper.selectOne(any(QueryWrapper.class))).thenReturn(new TenantMember(2L, 88L, 21L, "member"));
        when(userAccountMapper.selectById(21L)).thenReturn(new UserAccount(21L, "销售C", "sales-c@example.com", "hash"));
        TenantLeadAssignmentService service = new TenantLeadAssignmentService(provider(leadMapper),
                provider(tenantMemberMapper), provider(userAccountMapper), missingProvider());
        service.setLeadAssignmentHistoryMapper(historyMapper);
        service.setFollowTaskMapper(followTaskMapper);
        service.setTenantAssignmentRuleService(ruleService);

        Map<String, Object> result = service.autoAssignTenantLeads(88L, 10L,
                map("leadIds", Arrays.asList(301L), "queueId", 11L));

        assertEquals(1, result.get("assignedCount"));
        List<Map<String, Object>> assignments = (List<Map<String, Object>>) result.get("assignments");
        assertEquals(21L, assignments.get(0).get("ownerUserId"));
        assertEquals(11L, assignments.get(0).get("queueId"));
        assertEquals("assigned", result.get("queueStatus"));
        assertEquals("assigned", lead.getQueueStatus());
        assertEquals(11L, lead.getQueueId());
        verify(ruleService).calculateTenantAssignmentCandidates(eq(88L), any(Map.class));
        verify(historyMapper).insert(any(LeadAssignmentHistory.class));
        verify(followTaskMapper).insert(any(FollowTask.class));
    }

    /**
     * 验证规则候选服务没有可用成员时，自动分配拒绝写入，避免把线索静默分配给错误负责人。
     */
    @Test
    @SuppressWarnings("unchecked")
    void shouldRejectAutoAssignWhenRuleCandidateUnavailable() {
        LeadMapper leadMapper = mock(LeadMapper.class);
        TenantMemberMapper tenantMemberMapper = mock(TenantMemberMapper.class);
        UserAccountMapper userAccountMapper = mock(UserAccountMapper.class);
        LeadAssignmentHistoryMapper historyMapper = mock(LeadAssignmentHistoryMapper.class);
        FollowTaskMapper followTaskMapper = mock(FollowTaskMapper.class);
        TenantAssignmentRuleService ruleService = mock(TenantAssignmentRuleService.class);
        Lead lead = new Lead(301L, 88L, "官网线索", "官网", null);
        lead.enterQueue(11L);
        when(leadMapper.selectOne(any(QueryWrapper.class))).thenReturn(lead);
        when(ruleService.calculateTenantAssignmentCandidates(eq(88L), any(Map.class))).thenReturn(map(
                "candidates", java.util.Collections.emptyList(),
                "excludedCandidates", Arrays.asList(map("memberUserId", 21L, "excludeReason", "成员容量已满"))
        ));
        TenantLeadAssignmentService service = new TenantLeadAssignmentService(provider(leadMapper),
                provider(tenantMemberMapper), provider(userAccountMapper), missingProvider());
        service.setLeadAssignmentHistoryMapper(historyMapper);
        service.setFollowTaskMapper(followTaskMapper);
        service.setTenantAssignmentRuleService(ruleService);

        IllegalStateException error = assertThrows(IllegalStateException.class,
                () -> service.autoAssignTenantLeads(88L, 10L, map("leadIds", Arrays.asList(301L), "queueId", 11L)));

        assertEquals("当前队列没有可用分配候选：成员容量已满", error.getMessage());
        verify(leadMapper, org.mockito.Mockito.never()).update(any(Lead.class), any(QueryWrapper.class));
        verify(historyMapper, org.mockito.Mockito.never()).insert(any(LeadAssignmentHistory.class));
        verify(followTaskMapper, org.mockito.Mockito.never()).insert(any(FollowTask.class));
    }

    /**
     * 验证手动领取进入队列的线索时会校验领取上限，超限成员不能继续占用队列线索。
     */
    @Test
    @SuppressWarnings("unchecked")
    void shouldRejectClaimWhenQueueClaimLimitReached() {
        LeadMapper leadMapper = mock(LeadMapper.class);
        TenantMemberMapper tenantMemberMapper = mock(TenantMemberMapper.class);
        UserAccountMapper userAccountMapper = mock(UserAccountMapper.class);
        LeadAssignmentHistoryMapper historyMapper = mock(LeadAssignmentHistoryMapper.class);
        FollowTaskMapper followTaskMapper = mock(FollowTaskMapper.class);
        TenantAssignmentRuleService ruleService = mock(TenantAssignmentRuleService.class);
        Lead lead = new Lead(301L, 88L, "池中线索", "官网", null);
        lead.enterQueue(11L);
        when(leadMapper.selectOne(any(QueryWrapper.class))).thenReturn(lead);
        when(tenantMemberMapper.selectOne(any(QueryWrapper.class))).thenReturn(new TenantMember(1L, 88L, 20L, "member"));
        when(userAccountMapper.selectById(20L)).thenReturn(new UserAccount(20L, "销售B", "sales-b@example.com", "hash"));
        when(leadMapper.selectCount(any(QueryWrapper.class))).thenReturn(2L);
        when(ruleService.calculateTenantAssignmentCandidates(eq(88L), any(Map.class))).thenReturn(map(
                "candidates", Arrays.asList(map(
                        "memberUserId", 20L,
                        "queueId", 11L,
                        "claimLimit", 2
                ))
        ));
        TenantLeadAssignmentService service = new TenantLeadAssignmentService(provider(leadMapper),
                provider(tenantMemberMapper), provider(userAccountMapper), missingProvider());
        service.setLeadAssignmentHistoryMapper(historyMapper);
        service.setFollowTaskMapper(followTaskMapper);
        service.setTenantAssignmentRuleService(ruleService);

        IllegalStateException error = assertThrows(IllegalStateException.class,
                () -> service.claimUnassignedTenantLead(88L, 20L, 301L));

        assertEquals("当前成员已达到线索领取上限", error.getMessage());
        verify(leadMapper, org.mockito.Mockito.never()).update(any(Lead.class), any(QueryWrapper.class));
        verify(historyMapper, org.mockito.Mockito.never()).insert(any(LeadAssignmentHistory.class));
        verify(followTaskMapper, org.mockito.Mockito.never()).insert(any(FollowTask.class));
    }

    /**
     * 验证手动领取进入队列的线索时会校验队列成员容量，容量已满不能绕过规则候选直接领取。
     */
    @Test
    @SuppressWarnings("unchecked")
    void shouldRejectClaimWhenQueueMemberCapacityFull() {
        LeadMapper leadMapper = mock(LeadMapper.class);
        TenantMemberMapper tenantMemberMapper = mock(TenantMemberMapper.class);
        UserAccountMapper userAccountMapper = mock(UserAccountMapper.class);
        LeadAssignmentHistoryMapper historyMapper = mock(LeadAssignmentHistoryMapper.class);
        FollowTaskMapper followTaskMapper = mock(FollowTaskMapper.class);
        TenantAssignmentRuleService ruleService = mock(TenantAssignmentRuleService.class);
        Lead lead = new Lead(301L, 88L, "池中线索", "官网", null);
        lead.enterQueue(11L);
        when(leadMapper.selectOne(any(QueryWrapper.class))).thenReturn(lead);
        when(tenantMemberMapper.selectOne(any(QueryWrapper.class))).thenReturn(new TenantMember(1L, 88L, 20L, "member"));
        when(userAccountMapper.selectById(20L)).thenReturn(new UserAccount(20L, "销售B", "sales-b@example.com", "hash"));
        when(leadMapper.selectCount(any(QueryWrapper.class))).thenReturn(1L);
        when(ruleService.calculateTenantAssignmentCandidates(eq(88L), any(Map.class))).thenReturn(map(
                "candidates", java.util.Collections.emptyList(),
                "excludedCandidates", Arrays.asList(map(
                        "memberUserId", 20L,
                        "queueId", 11L,
                        "excludeReason", "成员容量已满"
                ))
        ));
        TenantLeadAssignmentService service = new TenantLeadAssignmentService(provider(leadMapper),
                provider(tenantMemberMapper), provider(userAccountMapper), missingProvider());
        service.setLeadAssignmentHistoryMapper(historyMapper);
        service.setFollowTaskMapper(followTaskMapper);
        service.setTenantAssignmentRuleService(ruleService);

        IllegalStateException error = assertThrows(IllegalStateException.class,
                () -> service.claimUnassignedTenantLead(88L, 20L, 301L));

        assertEquals("当前成员在队列中不可领取：成员容量已满", error.getMessage());
        verify(leadMapper, org.mockito.Mockito.never()).update(any(Lead.class), any(QueryWrapper.class));
        verify(historyMapper, org.mockito.Mockito.never()).insert(any(LeadAssignmentHistory.class));
        verify(followTaskMapper, org.mockito.Mockito.never()).insert(any(FollowTask.class));
    }

    /**
     * 验证分配历史查询先按当前租户和普通成员可见范围读取线索，再返回负责人和操作人姓名。
     */
    @Test
    @SuppressWarnings("unchecked")
    void shouldQueryAssignmentHistoryWithinTenantAndOwnerScope() {
        LeadMapper leadMapper = mock(LeadMapper.class);
        TenantMemberMapper tenantMemberMapper = mock(TenantMemberMapper.class);
        UserAccountMapper userAccountMapper = mock(UserAccountMapper.class);
        LeadAssignmentHistoryMapper historyMapper = mock(LeadAssignmentHistoryMapper.class);
        when(leadMapper.selectOne(any(QueryWrapper.class))).thenReturn(new Lead(301L, 88L, "未来科技", "官网", 10L));
        when(historyMapper.selectList(any(QueryWrapper.class))).thenReturn(Arrays.asList(
                new LeadAssignmentHistory(901L, 88L, 301L, 10L, 20L, 30L)
        ));
        when(userAccountMapper.selectById(10L)).thenReturn(new UserAccount(10L, "原负责人", "old@example.com", "hash"));
        when(userAccountMapper.selectById(20L)).thenReturn(new UserAccount(20L, "新负责人", "new@example.com", "hash"));
        when(userAccountMapper.selectById(30L)).thenReturn(new UserAccount(30L, "操作者", "actor@example.com", "hash"));
        TenantLeadAssignmentService service = new TenantLeadAssignmentService(provider(leadMapper),
                provider(tenantMemberMapper), provider(userAccountMapper), missingProvider());
        service.setLeadAssignmentHistoryMapper(historyMapper);

        List<Map<String, Object>> rows = service.tenantLeadAssignmentHistory(88L, 301L, 10L, "member");

        assertEquals(1, rows.size());
        assertEquals("原负责人", rows.get(0).get("fromOwnerName"));
        assertEquals("新负责人", rows.get(0).get("toOwnerName"));
        assertEquals("操作者", rows.get(0).get("actorName"));
        ArgumentCaptor<QueryWrapper> leadQueryCaptor = ArgumentCaptor.forClass(QueryWrapper.class);
        verify(leadMapper).selectOne(leadQueryCaptor.capture());
        String sqlSegment = leadQueryCaptor.getValue().getSqlSegment();
        assertTrue(sqlSegment.contains("tenant_id"));
        assertTrue(sqlSegment.contains("owner_user_id"));
        assertTrue(leadQueryCaptor.getValue().getParamNameValuePairs().containsValue(10L));
    }

    /**
     * 构造可返回指定 Bean 的 ObjectProvider，贴近服务构造器的依赖注入方式。
     */
    @SuppressWarnings("unchecked")
    private <T> ObjectProvider<T> provider(T value) {
        ObjectProvider<T> provider = mock(ObjectProvider.class);
        when(provider.getIfAvailable()).thenReturn(value);
        return provider;
    }

    /**
     * 构造不可用的 ObjectProvider，用于验证可选 Mapper 或审计缺失时的兼容路径。
     */
    @SuppressWarnings("unchecked")
    private <T> ObjectProvider<T> missingProvider() {
        ObjectProvider<T> provider = mock(ObjectProvider.class);
        when(provider.getIfAvailable()).thenReturn(null);
        return provider;
    }

    /**
     * 按顺序构造测试入参，保持用例里的业务字段更容易阅读。
     */
    private Map<String, Object> map(Object... values) {
        java.util.Map<String, Object> data = new java.util.LinkedHashMap<>();
        for (int i = 0; i < values.length; i += 2) {
            data.put(String.valueOf(values[i]), values[i + 1]);
        }
        return data;
    }
}
