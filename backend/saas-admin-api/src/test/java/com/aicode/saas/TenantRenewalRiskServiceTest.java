package com.aicode.saas;

import com.aicode.saas.module.crm.mapper.RenewalRiskHandleRecordMapper;
import com.aicode.saas.module.crm.model.RenewalRiskHandleRecord;
import com.aicode.saas.service.TenantBusinessRuleConfigService;
import com.aicode.saas.service.TenantCustomerHealthService;
import com.aicode.saas.service.TenantAutomationExecutionService;
import com.aicode.saas.service.TenantRenewalRiskService;
import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.beans.factory.ObjectProvider;

import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.ArgumentMatchers.anyMap;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * 续约风险服务测试，验证风险识别入口复用客户健康度统一读模型。
 */
class TenantRenewalRiskServiceTest {

    /**
     * 验证续约风险服务透传租户、当前用户、角色和筛选条件，避免风险口径另起一套。
     */
    @Test
    void shouldReuseCustomerHealthRenewalRiskModel() {
        TenantCustomerHealthService healthService = mock(TenantCustomerHealthService.class);
        Map<String, Object> filters = Collections.singletonMap("riskLevel", "high");
        when(healthService.renewalRisks(88L, 10L, "member", filters)).thenReturn(Collections.singletonList(
                Collections.singletonMap("riskLevel", "high")
        ));
        TenantRenewalRiskService service = new TenantRenewalRiskService(provider(healthService));

        List<Map<String, Object>> risks = service.renewalRisks(88L, 10L, "member", filters);

        assertEquals(1, risks.size());
        assertEquals("high", risks.get(0).get("riskLevel"));
        verify(healthService).renewalRisks(eq(88L), eq(10L), eq("member"), eq(filters));
    }

    /**
     * 验证续约风险默认窗口来自租户业务规则，调用方未传窗口时也保持租户隔离口径。
     */
    @Test
    void shouldUseTenantBusinessRuleForRenewalReminderWindow() {
        TenantCustomerHealthService healthService = mock(TenantCustomerHealthService.class);
        TenantBusinessRuleConfigService ruleConfigService = mock(TenantBusinessRuleConfigService.class);
        when(ruleConfigService.intValue(88L, "renewal_reminder_days")).thenReturn(45);
        when(healthService.renewalRisks(eq(88L), eq(10L), eq("member"), anyMap()))
                .thenReturn(Collections.emptyList());
        TenantRenewalRiskService service = new TenantRenewalRiskService(provider(healthService));
        service.setTenantBusinessRuleConfigService(ruleConfigService);

        service.renewalRisks(88L, 10L, "member", map());

        ArgumentCaptor<Map> filtersCaptor = ArgumentCaptor.forClass(Map.class);
        verify(healthService).renewalRisks(eq(88L), eq(10L), eq("member"), filtersCaptor.capture());
        assertEquals(45, filtersCaptor.getValue().get("expireWindowDays"));
        verify(ruleConfigService).intValue(88L, "renewal_reminder_days");
    }

    /**
     * 验证高风险续约客户会触发站内自动化动作，facts 只携带业务摘要和风险窗口。
     */
    @Test
    void shouldTriggerAutomationForHighRenewalRisks() {
        TenantCustomerHealthService healthService = mock(TenantCustomerHealthService.class);
        TenantAutomationExecutionService automationExecutionService = mock(TenantAutomationExecutionService.class);
        when(healthService.renewalRisks(eq(88L), eq(10L), eq("member"), anyMap())).thenReturn(Arrays.asList(
                map("customerId", 501L, "customerName", "重点客户", "ownerUserId", 20L,
                        "riskLevel", "high", "riskAmountCent", 580000L,
                        "riskReasons", Collections.singletonList(map("code", "contract_expiring",
                                "objectType", "contract", "objectId", 701L, "message", "合同即将到期"))),
                map("customerId", 502L, "customerName", "普通风险", "ownerUserId", 21L,
                        "riskLevel", "medium", "riskAmountCent", 120000L)
        ));
        TenantRenewalRiskService service = new TenantRenewalRiskService(provider(healthService));
        service.setAutomationExecutionService(automationExecutionService);

        Map<String, Object> result = service.triggerHighRiskRenewalActions(88L, 10L, "member", map());

        assertEquals(1, result.get("triggeredCount"));
        verify(automationExecutionService).executeObjectTriggeredRules(eq(88L), eq(10L),
                eq("renewal_risk_high"), eq("customer"), eq(501L), anyMap());
        verify(automationExecutionService, never()).executeObjectTriggeredRules(eq(88L), eq(10L),
                eq("renewal_risk_high"), eq("customer"), eq(502L), anyMap());
    }

    /**
     * 验证自动化不可用时直接暴露装配问题，避免误以为提醒和待办已经生成。
     */
    @Test
    void shouldRequireAutomationExecutorWhenTriggeringHighRiskActions() {
        TenantCustomerHealthService healthService = mock(TenantCustomerHealthService.class);
        TenantRenewalRiskService service = new TenantRenewalRiskService(provider(healthService));

        IllegalStateException error = Assertions.assertThrows(IllegalStateException.class,
                () -> service.triggerHighRiskRenewalActions(88L, 10L, "member", map()));

        assertEquals("自动化执行组件不可用", error.getMessage());
    }

    /**
     * 验证风险处理状态按客户和风险窗口记录处理人、时间和备注。
     */
    @Test
    @SuppressWarnings("unchecked")
    void shouldMarkRenewalRiskHandlingStatusWithWindowKey() {
        TenantCustomerHealthService healthService = mock(TenantCustomerHealthService.class);
        RenewalRiskHandleRecordMapper recordMapper = mock(RenewalRiskHandleRecordMapper.class);
        when(recordMapper.selectOne(any(QueryWrapper.class))).thenReturn(null);
        TenantRenewalRiskService service = new TenantRenewalRiskService(provider(healthService));
        service.setRenewalRiskHandleRecordMapper(recordMapper);

        Map<String, Object> result = service.markRiskHandlingStatus(88L, 10L, 501L,
                "2026-06", "processing", "已安排客户成功经理跟进");

        assertEquals("processing", result.get("status"));
        ArgumentCaptor<RenewalRiskHandleRecord> captor = ArgumentCaptor.forClass(RenewalRiskHandleRecord.class);
        verify(recordMapper).insert(captor.capture());
        assertEquals(88L, captor.getValue().getTenantId());
        assertEquals(501L, captor.getValue().getCustomerId());
        assertEquals("2026-06", captor.getValue().getRiskWindowKey());
        assertEquals(10L, captor.getValue().getHandledByUserId());
        assertEquals("已安排客户成功经理跟进", captor.getValue().getRemark());
    }

    /**
     * 验证同一客户进入新的风险窗口时会新建处理记录，不覆盖旧窗口处理结论。
     */
    @Test
    @SuppressWarnings("unchecked")
    void shouldCreateIndependentRecordForNewRiskWindow() {
        TenantCustomerHealthService healthService = mock(TenantCustomerHealthService.class);
        RenewalRiskHandleRecordMapper recordMapper = mock(RenewalRiskHandleRecordMapper.class);
        when(recordMapper.selectOne(any(QueryWrapper.class))).thenReturn(null);
        TenantRenewalRiskService service = new TenantRenewalRiskService(provider(healthService));
        service.setRenewalRiskHandleRecordMapper(recordMapper);

        service.markRiskHandlingStatus(88L, 10L, 501L, "2026-06", "resolved", "已续约");
        service.markRiskHandlingStatus(88L, 10L, 501L, "2026-07", "processing", "新一轮跟进");

        verify(recordMapper, org.mockito.Mockito.times(2)).insert(any(RenewalRiskHandleRecord.class));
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
