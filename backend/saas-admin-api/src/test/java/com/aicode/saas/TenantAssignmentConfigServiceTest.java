package com.aicode.saas;

import com.aicode.saas.module.crm.mapper.LeadQueueMapper;
import com.aicode.saas.module.crm.mapper.QueueMemberMapper;
import com.aicode.saas.module.crm.mapper.SalesRegionMapper;
import com.aicode.saas.module.crm.model.LeadQueue;
import com.aicode.saas.module.crm.model.QueueMember;
import com.aicode.saas.module.crm.model.SalesRegion;
import com.aicode.saas.service.TenantAssignmentConfigService;
import com.aicode.saas.service.TenantAssignmentRuleService;
import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.beans.factory.ObjectProvider;

import java.util.Arrays;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * 租户区域队列配置服务测试，验证配置总览只读取当前租户并输出规则影响范围。
 */
class TenantAssignmentConfigServiceTest {

    /**
     * 验证总览聚合区域、队列、队列成员和规则预览，并对 Mapper 返回的跨租户数据做二次过滤。
     */
    @Test
    @SuppressWarnings("unchecked")
    void shouldBuildOverviewWithCurrentTenantResourcesAndRuleImpact() {
        SalesRegionMapper regionMapper = mock(SalesRegionMapper.class);
        LeadQueueMapper queueMapper = mock(LeadQueueMapper.class);
        QueueMemberMapper memberMapper = mock(QueueMemberMapper.class);
        TenantAssignmentRuleService ruleService = mock(TenantAssignmentRuleService.class);
        SalesRegion east = new SalesRegion(1L, 88L, "east", "华东区", 20L, 10L);
        LeadQueue inbound = queue(11L, 88L, "inbound", "官网线索", 1L, "lead", 10);
        QueueMember primary = member(101L, 88L, 11L, 20L, 30, 8, 3, "active");
        when(regionMapper.selectList(any(QueryWrapper.class))).thenReturn(Arrays.asList(east,
                new SalesRegion(9L, 99L, "other", "外部区域", 90L, 9L)));
        when(queueMapper.selectList(any(QueryWrapper.class))).thenReturn(Arrays.asList(inbound,
                queue(99L, 99L, "other", "外部队列", 9L, "lead", 99)));
        when(memberMapper.selectList(any(QueryWrapper.class))).thenReturn(Arrays.asList(primary,
                member(999L, 99L, 99L, 90L, 1, 0, 1, "active")));
        when(ruleService.calculateTenantAssignmentCandidates(eq(88L), any(Map.class))).thenReturn(row(
                "candidates", Collections.singletonList(row("memberUserId", 20L)),
                "excludedCandidates", Collections.singletonList(row("memberUserId", 21L, "excludeReason", "成员容量已满"))
        ));
        TenantAssignmentConfigService service = new TenantAssignmentConfigService(provider(regionMapper),
                provider(queueMapper), provider(memberMapper), ruleService);

        Map<String, Object> overview = service.assignmentConfigOverview(88L, "lead", 11L);

        List<Map<String, Object>> regions = (List<Map<String, Object>>) overview.get("regions");
        List<Map<String, Object>> queues = (List<Map<String, Object>>) overview.get("queues");
        List<Map<String, Object>> members = (List<Map<String, Object>>) overview.get("members");
        Map<String, Object> impact = (Map<String, Object>) overview.get("ruleImpact");
        Map<String, Object> summary = (Map<String, Object>) overview.get("summary");
        assertEquals(1, regions.size());
        assertEquals("华东区", regions.get(0).get("regionName"));
        assertEquals(1, queues.size());
        assertEquals("官网线索", queues.get(0).get("queueName"));
        assertEquals(20, queues.get(0).get("claimLimit"));
        assertEquals("华东区", queues.get(0).get("regionName"));
        assertEquals(1, members.size());
        assertEquals(30, members.get(0).get("capacity"));
        assertEquals(8, members.get(0).get("currentLoad"));
        assertEquals(3, members.get(0).get("roundRobinWeight"));
        assertEquals(1, impact.get("eligibleCount"));
        assertEquals(1, impact.get("excludedCount"));
        assertEquals(1, summary.get("activeRegionCount"));
        assertEquals(1, summary.get("activeQueueCount"));
        assertEquals(1, summary.get("activeMemberCount"));
        assertTenantQuery(regionMapper);
        assertTenantQuery(queueMapper);
        assertTenantQuery(memberMapper);
        verify(ruleService).calculateTenantAssignmentCandidates(eq(88L), any(Map.class));
    }

    private LeadQueue queue(Long id, Long tenantId, String code, String name, Long regionId,
                            String objectScope, Integer priority) {
        LeadQueue queue = new LeadQueue(id, tenantId, code, name, regionId, 10L);
        queue.updateProfile(name, regionId, objectScope, priority, 50, 20, null);
        return queue;
    }

    private QueueMember member(Long id, Long tenantId, Long queueId, Long memberUserId, Integer capacity,
                               Integer currentLoad, Integer weight, String status) {
        QueueMember member = new QueueMember(id, tenantId, queueId, memberUserId);
        member.updateCapacity(capacity, currentLoad, weight);
        member.changeStatus(status);
        return member;
    }

    @SuppressWarnings({"unchecked", "rawtypes"})
    private void assertTenantQuery(Object mapper) {
        ArgumentCaptor<QueryWrapper> captor = ArgumentCaptor.forClass(QueryWrapper.class);
        if (mapper instanceof SalesRegionMapper) {
            verify((SalesRegionMapper) mapper).selectList(captor.capture());
        } else if (mapper instanceof LeadQueueMapper) {
            verify((LeadQueueMapper) mapper).selectList(captor.capture());
        } else {
            verify((QueueMemberMapper) mapper).selectList(captor.capture());
        }
        assertTrue(captor.getValue().getSqlSegment().contains("tenant_id"));
    }

    @SuppressWarnings("unchecked")
    private <T> ObjectProvider<T> provider(T value) {
        ObjectProvider<T> provider = mock(ObjectProvider.class);
        when(provider.getIfAvailable()).thenReturn(value);
        return provider;
    }

    private Map<String, Object> row(Object... values) {
        Map<String, Object> data = new LinkedHashMap<>();
        for (int i = 0; i < values.length; i += 2) {
            data.put(String.valueOf(values[i]), values[i + 1]);
        }
        return data;
    }
}
