package com.aicode.saas;

import com.aicode.saas.module.audit.mapper.AuditLogMapper;
import com.aicode.saas.module.audit.model.AuditLog;
import com.aicode.saas.module.billing.mapper.PlanMapper;
import com.aicode.saas.module.billing.model.Plan;
import com.aicode.saas.service.PlatformPlanCommandService;
import com.aicode.saas.service.PlatformPlanQueryService;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.beans.factory.ObjectProvider;

import java.util.LinkedHashMap;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * 平台套餐命令服务测试，验证套餐编辑写操作从控制台巨型服务中独立出来。
 */
class PlatformPlanCommandServiceTest {

    /**
     * 验证独立服务会真实更新套餐定义，并写入平台审计日志。
     */
    @Test
    @SuppressWarnings("unchecked")
    void shouldUpdatePlatformPlanDefinitionAndWriteAuditLog() {
        PlanMapper planMapper = mock(PlanMapper.class);
        AuditLogMapper auditLogMapper = mock(AuditLogMapper.class);
        ObjectProvider<PlanMapper> planMapperProvider = mock(ObjectProvider.class);
        ObjectProvider<AuditLogMapper> auditLogMapperProvider = mock(ObjectProvider.class);
        Plan plan = new Plan("basic", "基础版", 9900, 20, 500, true, false);
        when(planMapperProvider.getIfAvailable()).thenReturn(planMapper);
        when(auditLogMapperProvider.getIfAvailable()).thenReturn(auditLogMapper);
        when(planMapper.selectById("basic")).thenReturn(plan);
        PlatformPlanCommandService service = new PlatformPlanCommandService(planMapperProvider,
                auditLogMapperProvider, new PlatformPlanQueryService(planMapperProvider));

        Map<String, Object> updatedPlan = service.updatePlatformPlan(2L, "basic", map(
                "name", "基础版 Plus",
                "priceCent", 12900,
                "memberLimit", 30,
                "customerLimit", 800,
                "exportEnabled", true,
                "analyticsEnabled", true
        ));

        assertEquals("basic", updatedPlan.get("code"));
        assertEquals("基础版 Plus", updatedPlan.get("name"));
        assertEquals(12900, updatedPlan.get("priceCent"));
        assertEquals(30, updatedPlan.get("memberLimit"));
        assertEquals(800, updatedPlan.get("customerLimit"));
        assertEquals(2000, updatedPlan.get("leadLimit"));
        assertEquals(true, updatedPlan.get("exportEnabled"));
        assertEquals(true, updatedPlan.get("analyticsEnabled"));
        verify(planMapper).updateById(plan);
        ArgumentCaptor<AuditLog> auditLogCaptor = ArgumentCaptor.forClass(AuditLog.class);
        verify(auditLogMapper).insert(auditLogCaptor.capture());
        assertEquals(null, auditLogCaptor.getValue().getTenantId());
        assertEquals(2L, auditLogCaptor.getValue().getActorUserId());
        assertEquals("plan.updated", auditLogCaptor.getValue().getAction());
        assertEquals("套餐 basic 更新为名称=基础版 Plus，价格=12900，成员上限=30，客户上限=800，线索上限=2000，导出=true，看板=true，月导出上限=20，自动化规则上限=3，报表等级=basic",
                auditLogCaptor.getValue().getDetail());
    }

    /**
     * 验证独立服务拒绝无效套餐价格和容量，避免破坏订单金额和权益校验基础。
     */
    @Test
    @SuppressWarnings("unchecked")
    void shouldRejectInvalidPlatformPlanDefinition() {
        PlanMapper planMapper = mock(PlanMapper.class);
        ObjectProvider<PlanMapper> planMapperProvider = mock(ObjectProvider.class);
        when(planMapperProvider.getIfAvailable()).thenReturn(planMapper);
        PlatformPlanCommandService service = new PlatformPlanCommandService(planMapperProvider,
                missingProvider(), new PlatformPlanQueryService(planMapperProvider));

        IllegalArgumentException exception = assertThrows(IllegalArgumentException.class,
                () -> service.updatePlatformPlan(2L, "basic", map(
                        "name", "基础版",
                        "priceCent", -1,
                        "memberLimit", 0,
                        "customerLimit", 0,
                        "exportEnabled", true,
                        "analyticsEnabled", false
                )));

        assertEquals("套餐价格不能小于 0", exception.getMessage());
        verify(planMapper, never()).updateById(any(Plan.class));
    }

    /**
     * 构造测试请求 Map，保持用例关注业务字段而不是集合初始化细节。
     */
    private Map<String, Object> map(Object... values) {
        Map<String, Object> data = new LinkedHashMap<>();
        for (int i = 0; i < values.length; i += 2) {
            data.put(String.valueOf(values[i]), values[i + 1]);
        }
        return data;
    }

    /**
     * 返回不可用的 Mapper Provider，模拟当前测试不关心的可选依赖。
     */
    private <T> ObjectProvider<T> missingProvider() {
        return new ObjectProvider<T>() {
            @Override
            public T getObject(Object... args) {
                return null;
            }

            @Override
            public T getIfAvailable() {
                return null;
            }

            @Override
            public T getIfUnique() {
                return null;
            }

            @Override
            public T getObject() {
                return null;
            }
        };
    }
}
