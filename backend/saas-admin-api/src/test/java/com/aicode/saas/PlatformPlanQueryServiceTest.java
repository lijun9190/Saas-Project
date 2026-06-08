package com.aicode.saas;

import com.aicode.saas.module.billing.mapper.PlanEntitlementMapper;
import com.aicode.saas.module.billing.mapper.PlanMapper;
import com.aicode.saas.module.billing.model.PlanEntitlementDefinition;
import com.aicode.saas.module.billing.model.Plan;
import com.aicode.saas.service.PlatformPlanQueryService;
import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.ObjectProvider;

import java.util.Arrays;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

/**
 * 平台套餐查询服务测试，验证套餐列表和套餐展示字段从控制台巨型服务中独立出来。
 */
class PlatformPlanQueryServiceTest {

    /**
     * 验证独立服务优先读取真实套餐表，并返回前端所需的完整权益字段。
     */
    @Test
    @SuppressWarnings("unchecked")
    void shouldLoadPlansFromDedicatedQueryService() {
        PlanMapper planMapper = mock(PlanMapper.class);
        ObjectProvider<PlanMapper> planMapperProvider = mock(ObjectProvider.class);
        when(planMapperProvider.getIfAvailable()).thenReturn(planMapper);
        when(planMapper.selectList(null)).thenReturn(Arrays.asList(
                new Plan("enterprise", "企业版", 99900, 300, 20000, true, true)
        ));
        PlatformPlanQueryService service = new PlatformPlanQueryService(planMapperProvider);

        List<Map<String, Object>> plans = service.plans();

        assertEquals(1, plans.size());
        assertEquals("enterprise", plans.get(0).get("code"));
        assertEquals("企业版", plans.get(0).get("name"));
        assertEquals(99900, plans.get(0).get("priceCent"));
        assertEquals(300, plans.get(0).get("memberLimit"));
        assertEquals(20000, plans.get(0).get("customerLimit"));
        assertEquals(true, plans.get(0).get("exportEnabled"));
        assertEquals(true, plans.get(0).get("analyticsEnabled"));
    }

    /**
     * 验证套餐列表会附带正式商用权益摘要，平台页面可直接展示当前套餐的权益定义。
     */
    @Test
    @SuppressWarnings("unchecked")
    void shouldAttachCommercialEntitlementsToPlanRows() {
        PlanMapper planMapper = mock(PlanMapper.class);
        PlanEntitlementMapper entitlementMapper = mock(PlanEntitlementMapper.class);
        ObjectProvider<PlanMapper> planMapperProvider = mock(ObjectProvider.class);
        ObjectProvider<PlanEntitlementMapper> entitlementMapperProvider = mock(ObjectProvider.class);
        when(planMapperProvider.getIfAvailable()).thenReturn(planMapper);
        when(entitlementMapperProvider.getIfAvailable()).thenReturn(entitlementMapper);
        when(planMapper.selectList(null)).thenReturn(Arrays.asList(
                new Plan("professional", "专业版", 29900, 100, 5000, true, true)
        ));
        when(entitlementMapper.selectList(any(QueryWrapper.class))).thenReturn(Arrays.asList(
                new PlanEntitlementDefinition(1L, "professional", "automation.enabled", "自动化",
                        "feature", true, null, "开关", false, 10),
                new PlanEntitlementDefinition(2L, "basic", "report.export", "报表导出",
                        "feature", true, null, "开关", false, 20)
        ));
        PlatformPlanQueryService service = new PlatformPlanQueryService(planMapperProvider, entitlementMapperProvider);

        List<Map<String, Object>> plans = service.plans();

        List<Map<String, Object>> entitlements = (List<Map<String, Object>>) plans.get(0).get("entitlements");
        assertEquals(1, entitlements.size());
        assertEquals("automation.enabled", entitlements.get(0).get("entitlementCode"));
        assertEquals(true, entitlements.get(0).get("enabled"));
    }

    /**
     * 验证独立服务在套餐表不可用时仍能提供演示套餐兜底，并支持按编码读取套餐实体。
     */
    @Test
    void shouldFindFallbackPlanWhenMapperUnavailable() {
        PlatformPlanQueryService service = new PlatformPlanQueryService(missingProvider());

        Plan plan = service.findPlan("professional");

        assertEquals("professional", plan.getCode());
        assertEquals("专业版", plan.getName());
        assertEquals(29900, plan.getPriceCent());
        assertEquals("专业版", service.planName("professional"));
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
