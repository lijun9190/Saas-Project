package com.aicode.saas;

import com.aicode.saas.module.crm.mapper.BusinessGoalMapper;
import com.aicode.saas.module.crm.mapper.ContractMapper;
import com.aicode.saas.module.crm.mapper.FollowTaskMapper;
import com.aicode.saas.module.crm.mapper.TicketMapper;
import com.aicode.saas.module.crm.mapper.VisitResultMapper;
import com.aicode.saas.module.crm.model.BusinessGoal;
import com.aicode.saas.module.crm.model.Contract;
import com.aicode.saas.module.crm.model.VisitResult;
import com.aicode.saas.service.RbacPermissionService;
import com.aicode.saas.service.TenantBusinessGoalProgressService;
import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.ObjectProvider;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.Arrays;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

/**
 * 经营目标达成率服务测试，验证目标完成值、差距、排名和金额权限脱敏。
 */
class TenantBusinessGoalProgressServiceTest {

    /**
     * 验证金额类目标按合同金额口径计算完成率，完成率超过 100% 不截断。
     */
    @Test
    @SuppressWarnings("unchecked")
    void shouldCalculateAmountGoalProgressWithoutCappingRate() {
        BusinessGoalMapper goalMapper = mock(BusinessGoalMapper.class);
        ContractMapper contractMapper = mock(ContractMapper.class);
        RbacPermissionService permissionService = mock(RbacPermissionService.class);
        when(permissionService.permissionCodes("tenant", "owner")).thenReturn(Arrays.asList("crm.metrics.amount.view"));
        when(goalMapper.selectList(any(QueryWrapper.class))).thenReturn(Arrays.asList(
                new BusinessGoal(1L, 88L, "new_contract_amount", "month", "2026-06",
                        "tenant", null, null, 1000000L, 10L)
        ));
        when(contractMapper.selectList(any(QueryWrapper.class))).thenReturn(Arrays.asList(
                new Contract(11L, 88L, 1L, null, null, "C-1", "新签一", 800000L,
                        LocalDate.of(2026, 6, 5), null, null, "active", 10L),
                new Contract(12L, 88L, 2L, null, null, "C-2", "新签二", 500000L,
                        LocalDate.of(2026, 6, 6), null, null, "active", 11L)
        ));
        TenantBusinessGoalProgressService service = service(goalMapper, contractMapper, null, null, null, permissionService);

        List<Map<String, Object>> rows = service.progress(88L, 10L, "owner", map("periodType", "month", "periodKey", "2026-06"));

        assertEquals(1, rows.size());
        assertEquals(1300000L, rows.get(0).get("actualValue"));
        assertEquals(130, rows.get(0).get("completionRate"));
        assertEquals(-300000L, rows.get(0).get("gapValue"));
        assertEquals(1, rows.get(0).get("rank"));
        assertEquals(false, rows.get(0).get("amountMasked"));
    }

    /**
     * 验证负责人拜访数目标按完成值降序排名。
     */
    @Test
    @SuppressWarnings("unchecked")
    void shouldRankOwnerVisitGoalsByActualValue() {
        BusinessGoalMapper goalMapper = mock(BusinessGoalMapper.class);
        VisitResultMapper visitResultMapper = mock(VisitResultMapper.class);
        when(goalMapper.selectList(any(QueryWrapper.class))).thenReturn(Arrays.asList(
                new BusinessGoal(1L, 88L, "visit_count", "month", "2026-06",
                        "owner", null, 10L, 2L, 10L),
                new BusinessGoal(2L, 88L, "visit_count", "month", "2026-06",
                        "owner", null, 11L, 2L, 10L)
        ));
        when(visitResultMapper.selectList(any(QueryWrapper.class))).thenReturn(Arrays.asList(
                visit(1L, 88L, 10L), visit(2L, 88L, 11L), visit(3L, 88L, 11L), visit(4L, 88L, 11L)
        ));
        TenantBusinessGoalProgressService service = service(goalMapper, null, visitResultMapper, null, null, null);

        List<Map<String, Object>> rows = service.progress(88L, 10L, "tenant_manager",
                map("periodType", "month", "periodKey", "2026-06"));

        assertEquals(2, rows.size());
        assertEquals(11L, rows.get(0).get("ownerUserId"));
        assertEquals(3L, rows.get(0).get("actualValue"));
        assertEquals(150, rows.get(0).get("completionRate"));
        assertEquals(1, rows.get(0).get("rank"));
        assertEquals(10L, rows.get(1).get("ownerUserId"));
        assertEquals(2, rows.get(1).get("rank"));
    }

    /**
     * 验证无金额权限用户只能看到金额目标脱敏状态，不能看到实际金额和缺口。
     */
    @Test
    @SuppressWarnings("unchecked")
    void shouldMaskAmountGoalWhenUserLacksAmountPermission() {
        BusinessGoalMapper goalMapper = mock(BusinessGoalMapper.class);
        ContractMapper contractMapper = mock(ContractMapper.class);
        RbacPermissionService permissionService = mock(RbacPermissionService.class);
        when(permissionService.permissionCodes("tenant", "member")).thenReturn(Arrays.asList("crm.report.view"));
        when(goalMapper.selectList(any(QueryWrapper.class))).thenReturn(Arrays.asList(
                new BusinessGoal(1L, 88L, "payment_amount", "month", "2026-06",
                        "tenant", null, null, 1000000L, 10L)
        ));
        when(contractMapper.selectList(any(QueryWrapper.class))).thenReturn(Arrays.asList(
                new Contract(11L, 88L, 1L, null, null, "C-1", "回款口径", 800000L,
                        LocalDate.of(2026, 6, 5), null, null, "active", 10L)
        ));
        TenantBusinessGoalProgressService service = service(goalMapper, contractMapper, null, null, null, permissionService);

        List<Map<String, Object>> rows = service.progress(88L, 10L, "member", map("periodType", "month", "periodKey", "2026-06"));

        assertEquals(true, rows.get(0).get("amountMasked"));
        assertEquals("需金额权限", rows.get(0).get("actualValueText"));
        assertEquals(null, rows.get(0).get("actualValue"));
        assertEquals(null, rows.get(0).get("gapValue"));
    }

    private VisitResult visit(Long id, Long tenantId, Long ownerUserId) {
        return new VisitResult(id, tenantId, id, 100L + id, ownerUserId,
                "拜访完成", "正常", "继续跟进", LocalDateTime.of(2026, 6, 20, 9, 0), ownerUserId);
    }

    private TenantBusinessGoalProgressService service(BusinessGoalMapper goalMapper, ContractMapper contractMapper,
                                                      VisitResultMapper visitResultMapper, TicketMapper ticketMapper,
                                                      FollowTaskMapper followTaskMapper,
                                                      RbacPermissionService permissionService) {
        return new TenantBusinessGoalProgressService(provider(goalMapper), provider(contractMapper),
                provider(visitResultMapper), provider(ticketMapper), provider(followTaskMapper), permissionService);
    }

    @SuppressWarnings("unchecked")
    private <T> ObjectProvider<T> provider(T value) {
        ObjectProvider<T> provider = mock(ObjectProvider.class);
        when(provider.getIfAvailable()).thenReturn(value);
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
