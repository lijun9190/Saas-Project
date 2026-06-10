package com.aicode.saas;

import com.aicode.saas.module.crm.mapper.LeadQueueMapper;
import com.aicode.saas.module.crm.mapper.QueueMemberMapper;
import com.aicode.saas.module.crm.mapper.SalesRegionMapper;
import com.aicode.saas.module.crm.model.LeadQueue;
import com.aicode.saas.module.crm.model.QueueMember;
import com.aicode.saas.module.crm.model.SalesRegion;
import com.aicode.saas.module.tenant.mapper.TenantMemberMapper;
import com.aicode.saas.module.tenant.model.TenantMember;
import com.aicode.saas.service.TenantAssignmentRuleService;
import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.beans.factory.ObjectProvider;

import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * 租户分配规则服务测试，验证区域、队列和成员容量只用于候选计算预览，不直接执行真实分配。
 */
class TenantAssignmentRuleServiceTest {

    /**
     * 验证候选负责人按租户边界读取，并按队列优先级、容量负载和轮询权重稳定排序。
     */
    @Test
    @SuppressWarnings("unchecked")
    void shouldCalculateCandidatesByQueuePriorityCapacityAndWeightWithinTenant() {
        SalesRegionMapper regionMapper = mock(SalesRegionMapper.class);
        LeadQueueMapper queueMapper = mock(LeadQueueMapper.class);
        QueueMemberMapper queueMemberMapper = mock(QueueMemberMapper.class);
        TenantMemberMapper tenantMemberMapper = mock(TenantMemberMapper.class);
        SalesRegion east = new SalesRegion(1L, 88L, "east", "华东区", 10L, 7L);
        LeadQueue inbound = queue(11L, 88L, "inbound", "官网线索", 1L, "lead", 10);
        LeadQueue event = queue(12L, 88L, "event", "展会线索", 1L, "lead", 20);
        when(regionMapper.selectList(any(QueryWrapper.class))).thenReturn(Arrays.asList(
                east,
                new SalesRegion(9L, 99L, "outside", "外部区域", 99L, 99L)
        ));
        when(queueMapper.selectList(any(QueryWrapper.class))).thenReturn(Arrays.asList(inbound, event));
        when(queueMemberMapper.selectList(any(QueryWrapper.class))).thenReturn(Arrays.asList(
                member(101L, 88L, 11L, 21L, 10, 2, 3, "active"),
                member(102L, 88L, 11L, 22L, 10, 1, 1, "active"),
                member(103L, 88L, 12L, 20L, 10, 2, 1, "active")
        ));
        when(tenantMemberMapper.selectList(any(QueryWrapper.class))).thenReturn(Arrays.asList(
                new TenantMember(1L, 88L, 20L, "member"),
                new TenantMember(2L, 88L, 21L, "member"),
                new TenantMember(3L, 88L, 22L, "member")
        ));
        TenantAssignmentRuleService service = new TenantAssignmentRuleService(provider(regionMapper),
                provider(queueMapper), provider(queueMemberMapper), provider(tenantMemberMapper));

        Map<String, Object> result = service.calculateTenantAssignmentCandidates(88L, map(
                "objectScope", "lead",
                "source", "官网",
                "industry", "制造业",
                "customerLevel", "vip",
                "leadStatus", "new"
        ));

        List<Map<String, Object>> candidates = (List<Map<String, Object>>) result.get("candidates");
        assertEquals(3, candidates.size());
        assertEquals(21L, candidates.get(0).get("memberUserId"));
        assertEquals(22L, candidates.get(1).get("memberUserId"));
        assertEquals(20L, candidates.get(2).get("memberUserId"));
        assertEquals("官网线索", candidates.get(0).get("queueName"));
        assertEquals("华东区", candidates.get(0).get("regionName"));
        assertEquals(10, candidates.get(0).get("capacity"));
        assertEquals(2, candidates.get(0).get("currentLoad"));
        assertEquals(3, candidates.get(0).get("roundRobinWeight"));
        assertEquals(10, candidates.get(0).get("queuePriority"));
        assertEquals(20, candidates.get(0).get("claimLimit"));
        assertEquals("eligible", candidates.get(0).get("assignmentStatus"));
        assertTrue(((List<Map<String, Object>>) result.get("excludedCandidates")).isEmpty());
        Map<String, Object> conditions = (Map<String, Object>) result.get("conditions");
        assertEquals("官网", conditions.get("source"));
        assertEquals("制造业", conditions.get("industry"));
        assertEquals("vip", conditions.get("customerLevel"));
        assertEquals("new", conditions.get("leadStatus"));

        assertTenantQuery(regionMapper);
        assertTenantQuery(queueMapper);
        assertTenantQuery(queueMemberMapper);
        assertTenantQuery(tenantMemberMapper);
    }

    /**
     * 验证停用区域、停用队列、停用成员、超容量成员和非可用租户成员都会进入排除说明。
     */
    @Test
    @SuppressWarnings("unchecked")
    void shouldExplainExcludedCandidatesForDisabledAndFullResources() {
        SalesRegionMapper regionMapper = mock(SalesRegionMapper.class);
        LeadQueueMapper queueMapper = mock(LeadQueueMapper.class);
        QueueMemberMapper queueMemberMapper = mock(QueueMemberMapper.class);
        TenantMemberMapper tenantMemberMapper = mock(TenantMemberMapper.class);
        SalesRegion activeRegion = new SalesRegion(1L, 88L, "east", "华东区", 10L, 7L);
        SalesRegion disabledRegion = new SalesRegion(2L, 88L, "north", "华北区", 11L, 7L);
        disabledRegion.changeStatus("disabled");
        LeadQueue disabledQueue = queue(21L, 88L, "disabled", "停用队列", 1L, "lead", 10);
        disabledQueue.changeStatus("disabled");
        LeadQueue disabledRegionQueue = queue(22L, 88L, "north", "华北队列", 2L, "lead", 20);
        LeadQueue activeQueue = queue(23L, 88L, "active", "有效队列", 1L, "lead", 30);
        when(regionMapper.selectList(any(QueryWrapper.class))).thenReturn(Arrays.asList(activeRegion, disabledRegion));
        when(queueMapper.selectList(any(QueryWrapper.class))).thenReturn(Arrays.asList(disabledQueue,
                disabledRegionQueue, activeQueue));
        when(queueMemberMapper.selectList(any(QueryWrapper.class))).thenReturn(Arrays.asList(
                member(201L, 88L, 21L, 20L, 10, 1, 1, "active"),
                member(202L, 88L, 22L, 20L, 10, 1, 1, "active"),
                member(203L, 88L, 23L, 20L, 10, 1, 1, "disabled"),
                member(204L, 88L, 23L, 21L, 2, 2, 1, "active"),
                member(205L, 88L, 23L, 22L, 10, 1, 1, "active")
        ));
        TenantMember inactiveMember = new TenantMember(3L, 88L, 22L, "member");
        inactiveMember.changeStatus("disabled");
        when(tenantMemberMapper.selectList(any(QueryWrapper.class))).thenReturn(Arrays.asList(
                new TenantMember(1L, 88L, 20L, "member"),
                new TenantMember(2L, 88L, 21L, "member"),
                inactiveMember
        ));
        TenantAssignmentRuleService service = new TenantAssignmentRuleService(provider(regionMapper),
                provider(queueMapper), provider(queueMemberMapper), provider(tenantMemberMapper));

        Map<String, Object> result = service.calculateTenantAssignmentCandidates(88L, map("objectScope", "lead"));

        assertTrue(((List<Map<String, Object>>) result.get("candidates")).isEmpty());
        List<Map<String, Object>> excluded = (List<Map<String, Object>>) result.get("excludedCandidates");
        assertEquals(5, excluded.size());
        assertTrue(hasReason(excluded, 20L, 21L, "队列已停用"));
        assertTrue(hasReason(excluded, 20L, 22L, "销售区域已停用"));
        assertTrue(hasReason(excluded, 20L, 23L, "队列成员已停用"));
        assertTrue(hasReason(excluded, 21L, 23L, "成员容量已满"));
        assertTrue(hasReason(excluded, 22L, 23L, "成员不属于当前企业或已停用"));
    }

    /**
     * 验证对象适用范围不匹配时不进入候选池，并保留可解释排除原因。
     */
    @Test
    @SuppressWarnings("unchecked")
    void shouldFilterQueuesByObjectScopeWithExplanation() {
        SalesRegionMapper regionMapper = mock(SalesRegionMapper.class);
        LeadQueueMapper queueMapper = mock(LeadQueueMapper.class);
        QueueMemberMapper queueMemberMapper = mock(QueueMemberMapper.class);
        TenantMemberMapper tenantMemberMapper = mock(TenantMemberMapper.class);
        when(regionMapper.selectList(any(QueryWrapper.class))).thenReturn(Arrays.asList(
                new SalesRegion(1L, 88L, "east", "华东区", 10L, 7L)
        ));
        when(queueMapper.selectList(any(QueryWrapper.class))).thenReturn(Arrays.asList(
                queue(31L, 88L, "lead", "线索队列", 1L, "lead", 10),
                queue(32L, 88L, "customer", "客户队列", 1L, "customer", 20)
        ));
        when(queueMemberMapper.selectList(any(QueryWrapper.class))).thenReturn(Arrays.asList(
                member(301L, 88L, 31L, 20L, 10, 1, 1, "active"),
                member(302L, 88L, 32L, 21L, 10, 1, 1, "active")
        ));
        when(tenantMemberMapper.selectList(any(QueryWrapper.class))).thenReturn(Arrays.asList(
                new TenantMember(1L, 88L, 20L, "member"),
                new TenantMember(2L, 88L, 21L, "member")
        ));
        TenantAssignmentRuleService service = new TenantAssignmentRuleService(provider(regionMapper),
                provider(queueMapper), provider(queueMemberMapper), provider(tenantMemberMapper));

        Map<String, Object> result = service.calculateTenantAssignmentCandidates(88L, map("objectScope", "lead"));

        List<Map<String, Object>> candidates = (List<Map<String, Object>>) result.get("candidates");
        assertEquals(1, candidates.size());
        assertEquals(20L, candidates.get(0).get("memberUserId"));
        List<Map<String, Object>> excluded = (List<Map<String, Object>>) result.get("excludedCandidates");
        assertEquals(1, excluded.size());
        assertEquals(21L, excluded.get(0).get("memberUserId"));
        assertEquals("适用对象不匹配", excluded.get(0).get("excludeReason"));
    }

    /**
     * 验证指定队列编号时只返回该队列候选，其他队列成员保留排除说明。
     */
    @Test
    @SuppressWarnings("unchecked")
    void shouldFilterCandidatesByRequestedQueueId() {
        SalesRegionMapper regionMapper = mock(SalesRegionMapper.class);
        LeadQueueMapper queueMapper = mock(LeadQueueMapper.class);
        QueueMemberMapper queueMemberMapper = mock(QueueMemberMapper.class);
        TenantMemberMapper tenantMemberMapper = mock(TenantMemberMapper.class);
        when(regionMapper.selectList(any(QueryWrapper.class))).thenReturn(Arrays.asList(
                new SalesRegion(1L, 88L, "east", "华东区", 10L, 7L)
        ));
        when(queueMapper.selectList(any(QueryWrapper.class))).thenReturn(Arrays.asList(
                queue(41L, 88L, "inbound", "官网线索", 1L, "lead", 10),
                queue(42L, 88L, "event", "展会线索", 1L, "lead", 20)
        ));
        when(queueMemberMapper.selectList(any(QueryWrapper.class))).thenReturn(Arrays.asList(
                member(401L, 88L, 41L, 20L, 10, 1, 1, "active"),
                member(402L, 88L, 42L, 21L, 10, 1, 1, "active")
        ));
        when(tenantMemberMapper.selectList(any(QueryWrapper.class))).thenReturn(Arrays.asList(
                new TenantMember(1L, 88L, 20L, "member"),
                new TenantMember(2L, 88L, 21L, "member")
        ));
        TenantAssignmentRuleService service = new TenantAssignmentRuleService(provider(regionMapper),
                provider(queueMapper), provider(queueMemberMapper), provider(tenantMemberMapper));

        Map<String, Object> result = service.calculateTenantAssignmentCandidates(88L, map(
                "objectScope", "lead",
                "queueId", 41L
        ));

        List<Map<String, Object>> candidates = (List<Map<String, Object>>) result.get("candidates");
        assertEquals(1, candidates.size());
        assertEquals(20L, candidates.get(0).get("memberUserId"));
        List<Map<String, Object>> excluded = (List<Map<String, Object>>) result.get("excludedCandidates");
        assertEquals(1, excluded.size());
        assertEquals(21L, excluded.get(0).get("memberUserId"));
        assertEquals("请求队列不匹配", excluded.get(0).get("excludeReason"));
    }

    /**
     * 创建可用队列并设置对象范围与优先级，保持测试数据只暴露关键业务变量。
     */
    private LeadQueue queue(Long id, Long tenantId, String code, String name, Long regionId,
                            String objectScope, Integer priority) {
        LeadQueue queue = new LeadQueue(id, tenantId, code, name, regionId, 7L);
        queue.updateProfile(name, regionId, objectScope, priority, 50, 20, null);
        return queue;
    }

    /**
     * 创建队列成员容量配置，支持不同负载、权重和启停状态组合。
     */
    private QueueMember member(Long id, Long tenantId, Long queueId, Long memberUserId, Integer capacity,
                               Integer currentLoad, Integer weight, String status) {
        QueueMember member = new QueueMember(id, tenantId, queueId, memberUserId);
        member.updateCapacity(capacity, currentLoad, weight);
        member.changeStatus(status);
        return member;
    }

    /**
     * 判断排除列表是否包含指定成员、队列和原因。
     */
    private boolean hasReason(List<Map<String, Object>> rows, Long memberUserId, Long queueId, String reason) {
        for (Map<String, Object> row : rows) {
            if (memberUserId.equals(row.get("memberUserId"))
                    && queueId.equals(row.get("queueId"))
                    && reason.equals(row.get("excludeReason"))) {
                return true;
            }
        }
        return false;
    }

    /**
     * 验证 Mapper 查询使用 tenant_id 边界，防止候选计算跨租户读取规则配置。
     */
    @SuppressWarnings({"unchecked", "rawtypes"})
    private void assertTenantQuery(Object mapper) {
        ArgumentCaptor<QueryWrapper> captor = ArgumentCaptor.forClass(QueryWrapper.class);
        if (mapper instanceof SalesRegionMapper) {
            verify((SalesRegionMapper) mapper).selectList(captor.capture());
        } else if (mapper instanceof LeadQueueMapper) {
            verify((LeadQueueMapper) mapper).selectList(captor.capture());
        } else if (mapper instanceof QueueMemberMapper) {
            verify((QueueMemberMapper) mapper).selectList(captor.capture());
        } else {
            verify((TenantMemberMapper) mapper).selectList(captor.capture());
        }
        assertTrue(captor.getValue().getSqlSegment().contains("tenant_id"));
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
     * 按顺序构造测试入参，保持用例里的业务字段更容易阅读。
     */
    private Map<String, Object> map(Object... values) {
        Map<String, Object> data = new LinkedHashMap<>();
        for (int i = 0; i < values.length; i += 2) {
            data.put(String.valueOf(values[i]), values[i + 1]);
        }
        return data;
    }
}
