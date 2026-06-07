package com.aicode.saas;

import com.aicode.saas.module.audit.mapper.AuditLogMapper;
import com.aicode.saas.module.audit.model.AuditLog;
import com.aicode.saas.module.crm.mapper.BusinessGoalMapper;
import com.aicode.saas.module.crm.model.BusinessGoal;
import com.aicode.saas.service.TenantBusinessRuleConfigService;
import com.aicode.saas.service.TenantBusinessGoalService;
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
 * 经营目标服务测试，验证目标模型、维度约束和重复有效目标保护。
 */
class TenantBusinessGoalServiceTest {

    /**
     * 验证可创建月度部门回款目标，租户、周期、维度和创建人均由服务端写入。
     */
    @Test
    @SuppressWarnings("unchecked")
    void shouldCreateMonthlyDepartmentBusinessGoal() {
        BusinessGoalMapper goalMapper = mock(BusinessGoalMapper.class);
        AuditLogMapper auditLogMapper = mock(AuditLogMapper.class);
        when(goalMapper.selectOne(any(QueryWrapper.class))).thenReturn(null);
        TenantBusinessGoalService service = new TenantBusinessGoalService(provider(goalMapper), provider(auditLogMapper));

        Map<String, Object> row = service.createGoal(88L, 10L, map(
                "metricCode", "payment_amount",
                "periodType", "month",
                "periodKey", "2026-06",
                "dimensionType", "department",
                "departmentId", 300L,
                "targetValue", 1200000L));

        assertEquals(88L, row.get("tenantId"));
        assertEquals("payment_amount", row.get("metricCode"));
        assertEquals("month", row.get("periodType"));
        assertEquals("department", row.get("dimensionType"));
        assertEquals(300L, row.get("departmentId"));
        assertEquals("active", row.get("status"));
        ArgumentCaptor<BusinessGoal> captor = ArgumentCaptor.forClass(BusinessGoal.class);
        verify(goalMapper).insert(captor.capture());
        assertEquals(10L, captor.getValue().getCreatedBy());
        ArgumentCaptor<AuditLog> auditCaptor = ArgumentCaptor.forClass(AuditLog.class);
        verify(auditLogMapper).insert(auditCaptor.capture());
        assertEquals("business_goal.created", auditCaptor.getValue().getAction());
    }

    /**
     * 验证未传目标周期类型时读取租户业务规则默认周期，规则变更只影响后续新建目标。
     */
    @Test
    @SuppressWarnings("unchecked")
    void shouldUseTenantBusinessRuleDefaultGoalPeriodWhenCreatingGoal() {
        BusinessGoalMapper goalMapper = mock(BusinessGoalMapper.class);
        TenantBusinessRuleConfigService ruleConfigService = mock(TenantBusinessRuleConfigService.class);
        when(goalMapper.selectOne(any(QueryWrapper.class))).thenReturn(null);
        when(ruleConfigService.stringValue(88L, "default_goal_period")).thenReturn("quarter");
        TenantBusinessGoalService service = new TenantBusinessGoalService(provider(goalMapper), missingProvider());
        service.setTenantBusinessRuleConfigService(ruleConfigService);

        Map<String, Object> row = service.createGoal(88L, 10L, map(
                "metricCode", "payment_amount",
                "periodKey", "2026-Q2",
                "dimensionType", "tenant",
                "targetValue", 1200000L));

        assertEquals("quarter", row.get("periodType"));
        verify(ruleConfigService).stringValue(88L, "default_goal_period");
    }

    /**
     * 验证同一租户、周期、维度和指标不能重复创建 active 目标。
     */
    @Test
    @SuppressWarnings("unchecked")
    void shouldRejectDuplicateActiveGoalForSameMetricPeriodAndDimension() {
        BusinessGoalMapper goalMapper = mock(BusinessGoalMapper.class);
        when(goalMapper.selectOne(any(QueryWrapper.class))).thenReturn(new BusinessGoal(900L, 88L,
                "payment_amount", "quarter", "2026-Q2", "owner", null, 11L, 500000L, 10L));
        TenantBusinessGoalService service = new TenantBusinessGoalService(provider(goalMapper), missingProvider());

        IllegalArgumentException thrown = assertThrows(IllegalArgumentException.class,
                () -> service.createGoal(88L, 10L, map(
                        "metricCode", "payment_amount",
                        "periodType", "quarter",
                        "periodKey", "2026-Q2",
                        "dimensionType", "owner",
                        "ownerUserId", 11L,
                        "targetValue", 600000L)));

        assertEquals("同一周期同一维度已存在有效经营目标", thrown.getMessage());
        verify(goalMapper, never()).insert(any(BusinessGoal.class));
    }

    /**
     * 验证目标查询按租户、状态、周期和维度收敛，返回月度与季度目标的完整字段。
     */
    @Test
    @SuppressWarnings("unchecked")
    void shouldListActiveGoalsWithinTenantPeriodAndDimension() {
        BusinessGoalMapper goalMapper = mock(BusinessGoalMapper.class);
        when(goalMapper.selectList(any(QueryWrapper.class))).thenReturn(Arrays.asList(
                new BusinessGoal(1L, 88L, "new_contract_amount", "month", "2026-06",
                        "tenant", null, null, 800000L, 10L),
                new BusinessGoal(2L, 99L, "visit_count", "month", "2026-06",
                        "tenant", null, null, 30L, 12L)
        ));
        TenantBusinessGoalService service = new TenantBusinessGoalService(provider(goalMapper), missingProvider());

        List<Map<String, Object>> rows = service.goals(88L, map("periodType", "month", "periodKey", "2026-06"));

        assertEquals(1, rows.size());
        assertEquals("new_contract_amount", rows.get(0).get("metricCode"));
        assertEquals(800000L, rows.get(0).get("targetValue"));
        ArgumentCaptor<QueryWrapper> queryCaptor = ArgumentCaptor.forClass(QueryWrapper.class);
        verify(goalMapper).selectList(queryCaptor.capture());
        String sqlSegment = queryCaptor.getValue().getSqlSegment();
        assertTrue(sqlSegment.contains("tenant_id"));
        assertTrue(sqlSegment.contains("period_type"));
        assertTrue(sqlSegment.contains("period_key"));
        assertTrue(sqlSegment.contains("status"));
    }

    /**
     * 验证更新经营目标时必须限定当前租户，并保留同周期同维度唯一约束。
     */
    @Test
    @SuppressWarnings("unchecked")
    void shouldUpdateBusinessGoalWithinTenant() {
        BusinessGoalMapper goalMapper = mock(BusinessGoalMapper.class);
        when(goalMapper.selectById(900L)).thenReturn(new BusinessGoal(900L, 88L, "visit_count",
                "month", "2026-06", "owner", null, 11L, 20L, 10L));
        when(goalMapper.selectOne(any(QueryWrapper.class))).thenReturn(null);
        TenantBusinessGoalService service = new TenantBusinessGoalService(provider(goalMapper), missingProvider());

        Map<String, Object> row = service.updateGoal(88L, 10L, 900L, map("targetValue", 30L));

        assertEquals(30L, row.get("targetValue"));
        ArgumentCaptor<BusinessGoal> captor = ArgumentCaptor.forClass(BusinessGoal.class);
        verify(goalMapper).updateById(captor.capture());
        assertEquals(88L, captor.getValue().getTenantId());
        assertEquals(900L, captor.getValue().getId());
    }

    /**
     * 验证停用经营目标只修改当前租户目标状态，避免删除历史目标导致复盘不可追溯。
     */
    @Test
    void shouldDisableBusinessGoalWithinTenant() {
        BusinessGoalMapper goalMapper = mock(BusinessGoalMapper.class);
        when(goalMapper.selectById(901L)).thenReturn(new BusinessGoal(901L, 88L, "payment_amount",
                "quarter", "2026-Q2", "tenant", null, null, 1000000L, 10L));
        TenantBusinessGoalService service = new TenantBusinessGoalService(provider(goalMapper), missingProvider());

        Map<String, Object> row = service.updateGoalStatus(88L, 10L, 901L, "disabled");

        assertEquals("disabled", row.get("status"));
        verify(goalMapper).updateById(any(BusinessGoal.class));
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
