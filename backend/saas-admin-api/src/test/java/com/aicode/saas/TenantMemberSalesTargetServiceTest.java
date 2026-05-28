package com.aicode.saas;

import com.aicode.saas.module.audit.mapper.AuditLogMapper;
import com.aicode.saas.module.audit.model.AuditLog;
import com.aicode.saas.module.crm.mapper.MemberSalesTargetMapper;
import com.aicode.saas.module.crm.model.MemberSalesTarget;
import com.aicode.saas.module.tenant.mapper.TenantMemberMapper;
import com.aicode.saas.module.tenant.model.TenantMember;
import com.aicode.saas.service.TenantMemberSalesTargetService;
import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.beans.factory.ObjectProvider;

import java.util.Arrays;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * 租户成员销售目标服务测试，验证目标查询、保存和权限校验从旧控制台门面迁入独立领域服务。
 */
class TenantMemberSalesTargetServiceTest {

    /**
     * 验证主管只能为当前租户 active 成员保存月度成交目标，租户编号由服务端登录态写入。
     */
    @Test
    @SuppressWarnings("unchecked")
    void shouldSaveMemberSalesTargetForCurrentTenantActiveMemberAndWriteAuditLog() {
        TenantMemberMapper tenantMemberMapper = mock(TenantMemberMapper.class);
        MemberSalesTargetMapper targetMapper = mock(MemberSalesTargetMapper.class);
        AuditLogMapper auditLogMapper = mock(AuditLogMapper.class);
        when(tenantMemberMapper.selectList(any(QueryWrapper.class))).thenReturn(Arrays.asList(
                new TenantMember(201L, 88L, 10L, "owner"),
                new TenantMember(202L, 88L, 11L, "member")
        ));
        when(targetMapper.selectOne(any(QueryWrapper.class))).thenReturn(null);
        TenantMemberSalesTargetService service = new TenantMemberSalesTargetService(
                provider(tenantMemberMapper), provider(targetMapper), provider(auditLogMapper));

        List<Map<String, Object>> rows = service.saveTenantMemberSalesTargets(88L, 10L, "owner", "2026-05",
                Arrays.asList(map("ownerUserId", 11L, "targetAmountCent", 900000L)));

        assertEquals(1, rows.size());
        assertEquals(88L, rows.get(0).get("tenantId"));
        assertEquals(11L, rows.get(0).get("ownerUserId"));
        assertEquals("2026-05", rows.get(0).get("targetMonth"));
        assertEquals(900000L, rows.get(0).get("targetAmountCent"));
        ArgumentCaptor<MemberSalesTarget> targetCaptor = ArgumentCaptor.forClass(MemberSalesTarget.class);
        verify(targetMapper).insert(targetCaptor.capture());
        assertEquals(88L, targetCaptor.getValue().getTenantId());
        assertEquals(11L, targetCaptor.getValue().getOwnerUserId());
        assertEquals("2026-05", targetCaptor.getValue().getTargetMonth());
        assertEquals(900000L, targetCaptor.getValue().getTargetAmountCent());
        assertEquals(10L, targetCaptor.getValue().getUpdatedBy());
        ArgumentCaptor<AuditLog> auditCaptor = ArgumentCaptor.forClass(AuditLog.class);
        verify(auditLogMapper).insert(auditCaptor.capture());
        assertEquals("member_sales_target.updated", auditCaptor.getValue().getAction());
    }

    /**
     * 验证普通成员查询个人销售目标时，成员目标读取条件必须同时包含租户、成员和月份。
     */
    @Test
    @SuppressWarnings("unchecked")
    void shouldQueryMemberSalesTargetWithinTenantOwnerAndMonth() {
        TenantMemberMapper tenantMemberMapper = mock(TenantMemberMapper.class);
        MemberSalesTargetMapper targetMapper = mock(MemberSalesTargetMapper.class);
        when(tenantMemberMapper.selectList(any(QueryWrapper.class))).thenReturn(Arrays.asList(
                new TenantMember(201L, 88L, 10L, "member"),
                new TenantMember(202L, 88L, 11L, "member")
        ));
        when(targetMapper.selectList(any(QueryWrapper.class))).thenReturn(Arrays.asList(
                new MemberSalesTarget(301L, 88L, 10L, "2026-05", 700000L, 10L),
                new MemberSalesTarget(302L, 99L, 10L, "2026-05", 990000L, 10L)
        ));
        TenantMemberSalesTargetService service = new TenantMemberSalesTargetService(
                provider(tenantMemberMapper), provider(targetMapper), missingProvider());

        List<Map<String, Object>> rows = service.tenantMemberSalesTargets(88L, 10L, "member", "2026-05");

        assertEquals(1, rows.size());
        assertEquals(88L, rows.get(0).get("tenantId"));
        assertEquals(10L, rows.get(0).get("ownerUserId"));
        assertEquals(700000L, rows.get(0).get("targetAmountCent"));
        ArgumentCaptor<QueryWrapper> targetQueryCaptor = ArgumentCaptor.forClass(QueryWrapper.class);
        verify(targetMapper).selectList(targetQueryCaptor.capture());
        assertTenantOwnerMonthScoped(targetQueryCaptor.getValue(), 88L, 10L, "2026-05");
    }

    /**
     * 验证更新已存在成员销售目标时必须使用租户、成员和月份条件，禁止只按主键更新。
     */
    @Test
    @SuppressWarnings("unchecked")
    void shouldUpdateMemberSalesTargetWithinTenantOwnerAndMonth() {
        TenantMemberMapper tenantMemberMapper = mock(TenantMemberMapper.class);
        MemberSalesTargetMapper targetMapper = mock(MemberSalesTargetMapper.class);
        AuditLogMapper auditLogMapper = mock(AuditLogMapper.class);
        when(tenantMemberMapper.selectList(any(QueryWrapper.class))).thenReturn(Arrays.asList(
                new TenantMember(201L, 88L, 10L, "owner"),
                new TenantMember(202L, 88L, 11L, "member")
        ));
        when(targetMapper.selectOne(any(QueryWrapper.class))).thenReturn(
                new MemberSalesTarget(301L, 88L, 11L, "2026-05", 500000L, 10L));
        when(targetMapper.update(any(MemberSalesTarget.class), any(QueryWrapper.class))).thenReturn(1);
        TenantMemberSalesTargetService service = new TenantMemberSalesTargetService(
                provider(tenantMemberMapper), provider(targetMapper), provider(auditLogMapper));

        List<Map<String, Object>> rows = service.saveTenantMemberSalesTargets(88L, 10L, "owner", "2026-05",
                Arrays.asList(map("ownerUserId", 11L, "targetAmountCent", 900000L)));

        assertEquals(1, rows.size());
        assertEquals(900000L, rows.get(0).get("targetAmountCent"));
        ArgumentCaptor<QueryWrapper> updateQueryCaptor = ArgumentCaptor.forClass(QueryWrapper.class);
        verify(targetMapper).update(any(MemberSalesTarget.class), updateQueryCaptor.capture());
        assertTenantOwnerMonthScoped(updateQueryCaptor.getValue(), 88L, 11L, "2026-05");
        verify(targetMapper, never()).updateById(any(MemberSalesTarget.class));
    }

    /**
     * 验证普通成员不能为他人配置目标，避免绕过前端入口扩大团队管理权限。
     */
    @Test
    @SuppressWarnings("unchecked")
    void shouldRejectMemberSavingOtherMemberSalesTarget() {
        TenantMemberMapper tenantMemberMapper = mock(TenantMemberMapper.class);
        MemberSalesTargetMapper targetMapper = mock(MemberSalesTargetMapper.class);
        when(tenantMemberMapper.selectList(any(QueryWrapper.class))).thenReturn(Arrays.asList(
                new TenantMember(201L, 88L, 10L, "member"),
                new TenantMember(202L, 88L, 11L, "member")
        ));
        TenantMemberSalesTargetService service = new TenantMemberSalesTargetService(
                provider(tenantMemberMapper), provider(targetMapper), missingProvider());

        IllegalArgumentException thrown = assertThrows(IllegalArgumentException.class,
                () -> service.saveTenantMemberSalesTargets(88L, 10L, "member", "2026-05",
                        Arrays.asList(map("ownerUserId", 11L, "targetAmountCent", 900000L))));

        assertEquals("普通成员只能配置自己的销售目标", thrown.getMessage());
        verify(targetMapper, never()).insert(any(MemberSalesTarget.class));
    }

    /**
     * 断言成员销售目标查询条件同时包含租户、成员和月份，防止目标读取或更新跨企业命中。
     */
    private void assertTenantOwnerMonthScoped(QueryWrapper<?> wrapper, Long tenantId, Long ownerUserId,
                                              String targetMonth) {
        String sqlSegment = wrapper.getSqlSegment();
        assertTrue(sqlSegment.contains("tenant_id"));
        assertTrue(sqlSegment.contains("owner_user_id"));
        assertTrue(sqlSegment.contains("target_month"));
        assertTrue(wrapper.getParamNameValuePairs().containsValue(tenantId));
        assertTrue(wrapper.getParamNameValuePairs().containsValue(ownerUserId));
        assertTrue(wrapper.getParamNameValuePairs().containsValue(targetMonth));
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
        Map<String, Object> data = new java.util.LinkedHashMap<>();
        for (int i = 0; i < values.length; i += 2) {
            data.put(String.valueOf(values[i]), values[i + 1]);
        }
        return data;
    }
}
