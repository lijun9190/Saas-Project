package com.aicode.saas;

import com.aicode.saas.module.crm.mapper.FollowTaskMapper;
import com.aicode.saas.module.crm.mapper.LeadMapper;
import com.aicode.saas.module.crm.model.FollowTask;
import com.aicode.saas.module.system.mapper.UserAccountMapper;
import com.aicode.saas.module.system.model.UserAccount;
import com.aicode.saas.module.tenant.mapper.TenantMemberMapper;
import com.aicode.saas.module.tenant.model.TenantMember;
import com.aicode.saas.service.TenantLeadOwnerLoadService;
import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.ObjectProvider;

import java.time.LocalDateTime;
import java.util.Arrays;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * 租户线索负责人负载服务测试，验证分配负载聚合从旧控制台门面迁入独立领域服务。
 */
class TenantLeadOwnerLoadServiceTest {

    /**
     * 验证线索成员负载视图只统计当前租户可用成员，并单独返回未分配线索数。
     */
    @Test
    @SuppressWarnings("unchecked")
    void shouldBuildTenantLeadOwnerLoadsFromActiveMembers() {
        TenantMemberMapper tenantMemberMapper = mock(TenantMemberMapper.class);
        UserAccountMapper userAccountMapper = mock(UserAccountMapper.class);
        LeadMapper leadMapper = mock(LeadMapper.class);
        FollowTaskMapper followTaskMapper = mock(FollowTaskMapper.class);
        TenantMember owner = new TenantMember(701L, 88L, 10L, "owner");
        TenantMember member = new TenantMember(702L, 88L, 11L, "member");
        TenantMember inactiveMember = new TenantMember(703L, 88L, 12L, "member");
        inactiveMember.changeStatus("inactive");
        when(tenantMemberMapper.selectList(any(QueryWrapper.class))).thenReturn(Arrays.asList(owner, member, inactiveMember));
        when(userAccountMapper.selectById(10L)).thenReturn(new UserAccount(10L, "企业负责人",
                "owner@example.com", "[REDACTED]"));
        when(userAccountMapper.selectById(11L)).thenReturn(new UserAccount(11L, "销售成员",
                "sales@example.com", "[REDACTED]"));
        when(leadMapper.selectCount(any(QueryWrapper.class))).thenReturn(2L, 1L, 3L);
        FollowTask ownerPending = new FollowTask(801L, 88L, 10L, "lead", 301L,
                "跟进线索", "待办", LocalDateTime.now().plusDays(1));
        FollowTask memberOverdue = new FollowTask(802L, 88L, 11L, "lead", 302L,
                "逾期线索", "待办", LocalDateTime.now().minusDays(1));
        FollowTask customerTask = new FollowTask(803L, 88L, 11L, "customer", 501L,
                "客户待办", "待办", LocalDateTime.now().minusDays(1));
        when(followTaskMapper.selectList(any(QueryWrapper.class))).thenReturn(Arrays.asList(
                ownerPending, memberOverdue, customerTask));
        TenantLeadOwnerLoadService service = new TenantLeadOwnerLoadService(provider(tenantMemberMapper),
                provider(leadMapper), provider(userAccountMapper), followTaskMapper);

        Map<String, Object> result = service.tenantLeadOwnerLoads(88L);

        assertEquals(3L, result.get("assignedCount"));
        assertEquals(3L, result.get("unassignedCount"));
        List<Map<String, Object>> ownerLoads = (List<Map<String, Object>>) result.get("ownerLoads");
        assertEquals(2, ownerLoads.size());
        assertEquals(10L, ownerLoads.get(0).get("ownerUserId"));
        assertEquals("企业负责人", ownerLoads.get(0).get("ownerName"));
        assertEquals("owner", ownerLoads.get(0).get("roleCode"));
        assertEquals(2L, ownerLoads.get(0).get("leadCount"));
        assertEquals(1, ownerLoads.get(0).get("pendingLeadTaskCount"));
        assertEquals(0, ownerLoads.get(0).get("overdueLeadTaskCount"));
        assertEquals(11L, ownerLoads.get(1).get("ownerUserId"));
        assertEquals(1L, ownerLoads.get(1).get("leadCount"));
        assertEquals(1, ownerLoads.get(1).get("pendingLeadTaskCount"));
        assertEquals(1, ownerLoads.get(1).get("overdueLeadTaskCount"));
        verify(leadMapper, times(3)).selectCount(any(QueryWrapper.class));
    }

    @SuppressWarnings("unchecked")
    private <T> ObjectProvider<T> provider(T value) {
        ObjectProvider<T> provider = mock(ObjectProvider.class);
        when(provider.getIfAvailable()).thenReturn(value);
        return provider;
    }
}
