package com.aicode.saas;

import com.aicode.saas.module.audit.mapper.AuditLogMapper;
import com.aicode.saas.module.audit.model.AuditLog;
import com.aicode.saas.module.system.mapper.UserAccountMapper;
import com.aicode.saas.module.system.model.UserAccount;
import com.aicode.saas.module.tenant.mapper.TenantMemberMapper;
import com.aicode.saas.module.tenant.model.TenantMember;
import com.aicode.saas.service.CommercialLimitExceededException;
import com.aicode.saas.service.CommercialLimitGuardService;
import com.aicode.saas.service.CrmDataScopeResolver;
import com.aicode.saas.service.PlanEntitlementService;
import com.aicode.saas.service.RuntimeModeGuard;
import com.aicode.saas.service.TenantMemberService;
import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.beans.factory.ObjectProvider;

import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * 租户成员服务测试，验证成员管理业务从旧控制台门面迁入独立领域服务。
 */
class TenantMemberServiceTest {

    /**
     * 验证普通成员邀请入口拒绝 owner，防止 member.manage 被用于创建最高权限成员。
     */
    @Test
    void shouldRejectOwnerRoleFromRegularInvitationFlow() {
        TenantMemberService service = new TenantMemberService(provider(mock(TenantMemberMapper.class)),
                provider(mock(UserAccountMapper.class)), missingProvider(), missingProvider());

        IllegalArgumentException error = assertThrows(IllegalArgumentException.class,
                () -> service.inviteTenantMember(88L, 20L, map(
                        "email", "owner-candidate@example.com",
                        "roleCode", "owner"
                )));

        assertEquals("owner 必须通过所有者专属流程授予", error.getMessage());
    }

    /**
     * 验证普通角色修改入口不能把 admin 或自己提升为 owner。
     */
    @Test
    void shouldRejectOwnerRoleFromRegularRoleChangeFlow() {
        TenantMemberService service = new TenantMemberService(provider(mock(TenantMemberMapper.class)),
                provider(mock(UserAccountMapper.class)), missingProvider(), missingProvider());

        IllegalArgumentException error = assertThrows(IllegalArgumentException.class,
                () -> service.updateTenantMemberRole(88L, 20L, 701L, map("roleCode", "owner")));

        assertEquals("owner 必须通过所有者专属流程授予", error.getMessage());
    }

    /**
     * 验证 owner 专属流程仍会从数据库确认操作者是当前启用 owner。
     */
    @Test
    void shouldRejectOwnerGrantWhenActorIsActiveAdmin() {
        TenantMemberMapper memberMapper = mock(TenantMemberMapper.class);
        when(memberMapper.selectActiveOwnersForUpdate(88L))
                .thenReturn(java.util.Collections.singletonList(new TenantMember(700L, 88L, 10L, "owner")));
        TenantMemberService service = new TenantMemberService(provider(memberMapper),
                provider(mock(UserAccountMapper.class)), missingProvider(), missingProvider());

        IllegalStateException error = assertThrows(IllegalStateException.class,
                () -> service.updateTenantOwnerRole(88L, 20L, 701L, map("roleCode", "owner")));

        assertEquals("仅当前启用 owner 可执行所有者治理", error.getMessage());
    }

    /**
     * 验证最后一个启用 owner 不能被停用。
     */
    @Test
    void shouldRejectDisablingLastActiveOwner() {
        TenantMemberMapper memberMapper = mock(TenantMemberMapper.class);
        TenantMember owner = new TenantMember(701L, 88L, 10L, "owner");
        when(memberMapper.selectOne(any(QueryWrapper.class))).thenReturn(owner);
        when(memberMapper.selectActiveOwnersForUpdate(88L)).thenReturn(java.util.Collections.singletonList(owner));
        TenantMemberService service = new TenantMemberService(provider(memberMapper),
                provider(mock(UserAccountMapper.class)), missingProvider(), missingProvider());

        IllegalStateException error = assertThrows(IllegalStateException.class,
                () -> service.updateTenantOwnerStatus(88L, 10L, 701L, map("status", "inactive")));

        assertEquals("租户必须至少保留一个启用 owner", error.getMessage());
    }

    /**
     * 验证最后一个启用 owner 不能通过 owner 专属角色流程自降级。
     */
    @Test
    void shouldRejectDowngradingLastActiveOwner() {
        TenantMemberMapper memberMapper = mock(TenantMemberMapper.class);
        TenantMember owner = new TenantMember(701L, 88L, 10L, "owner");
        when(memberMapper.selectActiveOwnersForUpdate(88L)).thenReturn(java.util.Collections.singletonList(owner));
        when(memberMapper.selectOne(any(QueryWrapper.class))).thenReturn(owner);
        TenantMemberService service = new TenantMemberService(provider(memberMapper),
                provider(mock(UserAccountMapper.class)), missingProvider(), missingProvider());

        IllegalStateException error = assertThrows(IllegalStateException.class,
                () -> service.updateTenantOwnerRole(88L, 10L, 701L, map("roleCode", "admin")));

        assertEquals("租户必须至少保留一个启用 owner", error.getMessage());
    }

    /**
     * 验证 owner 转移在同一服务事务中先提升目标成员，再降级原 owner。
     */
    @Test
    void shouldTransferOwnerAndDowngradePreviousOwnerAtomically() {
        TenantMemberMapper memberMapper = mock(TenantMemberMapper.class);
        TenantMember currentOwner = new TenantMember(701L, 88L, 10L, "owner");
        TenantMember target = new TenantMember(702L, 88L, 20L, "admin");
        when(memberMapper.selectActiveOwnersForUpdate(88L))
                .thenReturn(java.util.Collections.singletonList(currentOwner));
        when(memberMapper.selectOne(any(QueryWrapper.class))).thenReturn(target);
        TenantMemberService service = new TenantMemberService(provider(memberMapper),
                provider(mock(UserAccountMapper.class)), missingProvider(), missingProvider());

        Map<String, Object> result = service.transferTenantOwner(88L, 10L, 702L,
                map("previousOwnerRole", "admin"));

        assertEquals("owner", result.get("roleCode"));
        assertEquals("owner", target.getRoleCode());
        assertEquals("admin", currentOwner.getRoleCode());
        verify(memberMapper).updateById(target);
        verify(memberMapper).updateById(currentOwner);
    }

    /**
     * 验证成员列表按当前租户读取真实成员关系，并补齐用户基础信息。
     */
    @Test
    @SuppressWarnings("unchecked")
    void shouldLoadTenantMembersFromMappersWhenAvailable() {
        TenantMemberMapper tenantMemberMapper = mock(TenantMemberMapper.class);
        UserAccountMapper userAccountMapper = mock(UserAccountMapper.class);
        when(tenantMemberMapper.selectList(any(QueryWrapper.class))).thenReturn(Arrays.asList(
                new TenantMember(701L, 88L, 10L, "owner"),
                new TenantMember(702L, 88L, 11L, "member")
        ));
        when(userAccountMapper.selectById(10L)).thenReturn(new UserAccount(10L, "企业负责人",
                "owner@example.com", "[REDACTED]"));
        when(userAccountMapper.selectById(11L)).thenReturn(new UserAccount(11L, "销售成员",
                "sales@example.com", "[REDACTED]"));
        TenantMemberService service = new TenantMemberService(provider(tenantMemberMapper),
                provider(userAccountMapper), missingProvider(), missingProvider());

        List<Map<String, Object>> members = service.tenantMembers(88L);

        assertEquals(2, members.size());
        assertEquals(701L, members.get(0).get("memberId"));
        assertEquals(88L, members.get(0).get("tenantId"));
        assertEquals(10L, members.get(0).get("userId"));
        assertEquals("企业负责人", members.get(0).get("name"));
        assertEquals("owner@example.com", members.get(0).get("email"));
        assertEquals("owner", members.get(0).get("roleCode"));
        assertEquals("active", members.get(0).get("status"));
        assertFalse(members.get(0).containsKey("passwordHash"));
        assertEquals("销售成员", members.get(1).get("name"));
    }

    /**
     * 验证真实模式成员表为空时返回空集合，不再伪造固定成员。
     */
    @Test
    @SuppressWarnings("unchecked")
    void shouldReturnEmptyMembersWhenRealDatabaseIsEmpty() {
        TenantMemberMapper tenantMemberMapper = mock(TenantMemberMapper.class);
        when(tenantMemberMapper.selectList(any(QueryWrapper.class))).thenReturn(Collections.emptyList());
        TenantMemberService service = new TenantMemberService(provider(tenantMemberMapper),
                missingProvider(), missingProvider(), missingProvider());
        service.setRuntimeModeGuard(new RuntimeModeGuard("real"));

        assertEquals(Collections.emptyList(), service.tenantMembers(88L));
    }

    /**
     * 验证真实模式成员 Mapper 缺失时明确失败，不用固定成员掩盖装配故障。
     */
    @Test
    void shouldRejectMissingMemberMapperInRealMode() {
        TenantMemberService service = new TenantMemberService(missingProvider(),
                missingProvider(), missingProvider(), missingProvider());
        service.setRuntimeModeGuard(new RuntimeModeGuard("real"));

        com.aicode.saas.common.RuntimeDependencyUnavailableException error = assertThrows(
                com.aicode.saas.common.RuntimeDependencyUnavailableException.class,
                () -> service.tenantMembers(88L));

        assertEquals("租户成员数据源不可用", error.getMessage());
    }

    /**
     * 验证显式演示模式在成员 Mapper 缺失时仍可使用受控固定成员。
     */
    @Test
    void shouldKeepDemoMembersInExplicitDemoMode() {
        TenantMemberService service = new TenantMemberService(missingProvider(),
                missingProvider(), missingProvider(), missingProvider());
        service.setRuntimeModeGuard(new RuntimeModeGuard("demo"));

        List<Map<String, Object>> members = service.tenantMembers(88L);

        assertEquals(2, members.size());
        assertEquals("tenant-admin@example.com", members.get(0).get("email"));
    }

    /**
     * 验证成员选择器只返回当前租户启用且在当前用户可分配范围内的成员。
     */
    @Test
    @SuppressWarnings("unchecked")
    void shouldReturnSelectableMembersWithinAssignableScope() {
        TenantMemberMapper tenantMemberMapper = mock(TenantMemberMapper.class);
        UserAccountMapper userAccountMapper = mock(UserAccountMapper.class);
        CrmDataScopeResolver dataScopeResolver = mock(CrmDataScopeResolver.class);
        TenantMember allowedMember = new TenantMember(701L, 88L, 11L, "member");
        allowedMember.assignDepartment(30L);
        TenantMember blockedMember = new TenantMember(702L, 88L, 12L, "member");
        blockedMember.assignDepartment(31L);
        TenantMember inactiveMember = new TenantMember(703L, 88L, 13L, "member");
        inactiveMember.changeStatus("inactive");
        TenantMember otherTenantMember = new TenantMember(704L, 99L, 14L, "member");
        when(tenantMemberMapper.selectList(any(QueryWrapper.class))).thenReturn(Arrays.asList(
                allowedMember, blockedMember, inactiveMember, otherTenantMember
        ));
        when(userAccountMapper.selectById(11L)).thenReturn(new UserAccount(11L, "王销售",
                "wang@example.com", "[REDACTED]"));
        when(userAccountMapper.selectById(12L)).thenReturn(new UserAccount(12L, "李销售",
                "li@example.com", "[REDACTED]"));
        when(dataScopeResolver.readableOwnerUserIds(88L, 10L, "member", null))
                .thenReturn(Arrays.asList(10L, 11L));
        TenantMemberService service = new TenantMemberService(provider(tenantMemberMapper),
                provider(userAccountMapper), missingProvider(), missingProvider());
        service.setCrmDataScopeResolverProvider(provider(dataScopeResolver));

        List<Map<String, Object>> options = service.selectableMembers(88L, 10L, "member", map(
                "scope", "assignable",
                "limit", 20
        ));

        assertEquals(1, options.size());
        assertEquals(11L, options.get(0).get("userId"));
        assertEquals("王销售", options.get(0).get("label"));
        assertEquals("wang@example.com", options.get(0).get("subtitle"));
        assertFalse(options.get(0).containsKey("passwordHash"));
    }

    /**
     * 验证成员选择器支持部门和关键词筛选，筛选仍不能越过服务端允许的负责人范围。
     */
    @Test
    @SuppressWarnings("unchecked")
    void shouldFilterSelectableMembersByDepartmentAndKeyword() {
        TenantMemberMapper tenantMemberMapper = mock(TenantMemberMapper.class);
        UserAccountMapper userAccountMapper = mock(UserAccountMapper.class);
        CrmDataScopeResolver dataScopeResolver = mock(CrmDataScopeResolver.class);
        TenantMember firstMember = new TenantMember(701L, 88L, 11L, "member");
        firstMember.assignDepartment(30L);
        TenantMember secondMember = new TenantMember(702L, 88L, 12L, "member");
        secondMember.assignDepartment(30L);
        when(tenantMemberMapper.selectList(any(QueryWrapper.class))).thenReturn(Arrays.asList(firstMember, secondMember));
        when(userAccountMapper.selectById(11L)).thenReturn(new UserAccount(11L, "王销售",
                "wang@example.com", "[REDACTED]"));
        when(userAccountMapper.selectById(12L)).thenReturn(new UserAccount(12L, "李销售",
                "li@example.com", "[REDACTED]"));
        when(dataScopeResolver.readableOwnerUserIds(88L, 10L, "admin", null)).thenReturn(null);
        TenantMemberService service = new TenantMemberService(provider(tenantMemberMapper),
                provider(userAccountMapper), missingProvider(), missingProvider());
        service.setCrmDataScopeResolverProvider(provider(dataScopeResolver));

        List<Map<String, Object>> options = service.selectableMembers(88L, 10L, "admin", map(
                "scope", "department",
                "departmentId", 30L,
                "keyword", "王",
                "limit", 20
        ));

        assertEquals(1, options.size());
        assertEquals(11L, options.get(0).get("id"));
        assertEquals(30L, options.get(0).get("departmentId"));
    }

    /**
     * 验证邀请成员会先校验套餐成员容量，再写入成员关系和租户审计。
     */
    @Test
    @SuppressWarnings("unchecked")
    void shouldInviteTenantMemberAndWriteAuditLog() {
        TenantMemberMapper tenantMemberMapper = mock(TenantMemberMapper.class);
        UserAccountMapper userAccountMapper = mock(UserAccountMapper.class);
        AuditLogMapper auditLogMapper = mock(AuditLogMapper.class);
        PlanEntitlementService entitlementService = mock(PlanEntitlementService.class);
        UserAccount account = new UserAccount(11L, "销售成员", "sales@example.com", "[REDACTED]");
        when(userAccountMapper.selectOne(any(QueryWrapper.class))).thenReturn(account);
        when(tenantMemberMapper.selectOne(any(QueryWrapper.class))).thenReturn(null);
        TenantMemberService service = new TenantMemberService(provider(tenantMemberMapper),
                provider(userAccountMapper), provider(auditLogMapper), provider(entitlementService));

        Map<String, Object> result = service.inviteTenantMember(88L, 10L, map(
                "email", "sales@example.com",
                "roleCode", "member"
        ));

        assertEquals(88L, result.get("tenantId"));
        assertEquals(11L, result.get("userId"));
        assertEquals("销售成员", result.get("name"));
        assertEquals("member", result.get("roleCode"));
        verify(entitlementService).ensureMemberCapacity(88L);
        ArgumentCaptor<TenantMember> memberCaptor = ArgumentCaptor.forClass(TenantMember.class);
        verify(tenantMemberMapper).insert(memberCaptor.capture());
        assertEquals(88L, memberCaptor.getValue().getTenantId());
        assertEquals(11L, memberCaptor.getValue().getUserId());
        ArgumentCaptor<AuditLog> auditLogCaptor = ArgumentCaptor.forClass(AuditLog.class);
        verify(auditLogMapper).insert(auditLogCaptor.capture());
        assertEquals("member.invited", auditLogCaptor.getValue().getAction());
    }

    /**
     * 验证邀请成员入口先执行正式商用限额守卫，超限时不写入成员关系。
     */
    @Test
    @SuppressWarnings("unchecked")
    void shouldBlockInviteWhenCommercialMemberLimitExceeded() {
        TenantMemberMapper tenantMemberMapper = mock(TenantMemberMapper.class);
        UserAccountMapper userAccountMapper = mock(UserAccountMapper.class);
        CommercialLimitGuardService limitGuardService = mock(CommercialLimitGuardService.class);
        doThrow(new CommercialLimitExceededException("member.create", "member.limit", "成员数",
                20L, 20L, 1L, "请升级套餐或联系平台设置短期豁免后再邀请成员。"))
                .when(limitGuardService).assertQuotaAvailable(88L, "member.create", 1L);
        TenantMemberService service = new TenantMemberService(provider(tenantMemberMapper),
                provider(userAccountMapper), missingProvider(), missingProvider());
        service.setCommercialLimitGuardServiceProvider(provider(limitGuardService));

        CommercialLimitExceededException exception = assertThrows(CommercialLimitExceededException.class,
                () -> service.inviteTenantMember(88L, 10L, map(
                        "email", "sales@example.com",
                        "roleCode", "member"
                )));

        assertEquals("成员数已达套餐限制（当前 20，限制 20），请升级套餐或联系平台临时扩容。", exception.getMessage());
        verify(limitGuardService).assertQuotaAvailable(88L, "member.create", 1L);
        verify(userAccountMapper, never()).selectOne(any(QueryWrapper.class));
        verify(tenantMemberMapper, never()).insert(any(TenantMember.class));
    }

    /**
     * 验证更新成员状态时租户和成员编号共同限定，避免跨租户修改成员。
     */
    @Test
    @SuppressWarnings("unchecked")
    void shouldUpdateTenantMemberStatusWithinTenant() {
        TenantMemberMapper tenantMemberMapper = mock(TenantMemberMapper.class);
        UserAccountMapper userAccountMapper = mock(UserAccountMapper.class);
        AuditLogMapper auditLogMapper = mock(AuditLogMapper.class);
        TenantMember member = new TenantMember(701L, 88L, 11L, "member");
        UserAccount account = new UserAccount(11L, "销售成员", "sales@example.com", "[REDACTED]");
        when(tenantMemberMapper.selectOne(any(QueryWrapper.class))).thenReturn(member);
        when(userAccountMapper.selectById(11L)).thenReturn(account);
        TenantMemberService service = new TenantMemberService(provider(tenantMemberMapper),
                provider(userAccountMapper), provider(auditLogMapper), missingProvider());

        Map<String, Object> result = service.updateTenantMemberStatus(88L, 10L, 701L, map("status", "inactive"));

        assertEquals("inactive", result.get("status"));
        assertEquals(1L, account.getSessionVersion());
        verify(tenantMemberMapper).updateById(member);
        verify(userAccountMapper).updateById(account);
        ArgumentCaptor<AuditLog> auditLogCaptor = ArgumentCaptor.forClass(AuditLog.class);
        verify(auditLogMapper).insert(auditLogCaptor.capture());
        assertEquals(88L, auditLogCaptor.getValue().getTenantId());
        assertEquals(10L, auditLogCaptor.getValue().getActorUserId());
        assertEquals("member.status_changed", auditLogCaptor.getValue().getAction());
    }

    /**
     * 验证成员角色变更会递增账号会话版本，确保旧 JWT 不再沿用旧租户角色。
     */
    @Test
    @SuppressWarnings("unchecked")
    void shouldBumpSessionVersionWhenUpdateTenantMemberRole() {
        TenantMemberMapper tenantMemberMapper = mock(TenantMemberMapper.class);
        UserAccountMapper userAccountMapper = mock(UserAccountMapper.class);
        AuditLogMapper auditLogMapper = mock(AuditLogMapper.class);
        TenantMember member = new TenantMember(701L, 88L, 11L, "member");
        UserAccount account = new UserAccount(11L, "销售成员", "sales@example.com", "[REDACTED]");
        when(tenantMemberMapper.selectOne(any(QueryWrapper.class))).thenReturn(member);
        when(userAccountMapper.selectById(11L)).thenReturn(account);
        TenantMemberService service = new TenantMemberService(provider(tenantMemberMapper),
                provider(userAccountMapper), provider(auditLogMapper), missingProvider());

        Map<String, Object> result = service.updateTenantMemberRole(88L, 10L, 701L, map("roleCode", "admin"));

        assertEquals("admin", result.get("roleCode"));
        assertEquals(1L, account.getSessionVersion());
        verify(tenantMemberMapper).updateById(member);
        verify(userAccountMapper).updateById(account);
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
