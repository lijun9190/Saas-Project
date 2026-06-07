package com.aicode.saas;

import com.aicode.saas.module.audit.mapper.AuditLogMapper;
import com.aicode.saas.module.crm.mapper.TenantStageConfigMapper;
import com.aicode.saas.module.crm.model.TenantStageConfig;
import com.aicode.saas.service.TenantStageConfigService;
import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.beans.factory.ObjectProvider;

import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * 租户阶段配置服务测试，验证销售、客户生命周期、工单和合同阶段口径按租户维护。
 */
class TenantStageConfigServiceTest {

    /**
     * 验证阶段列表按当前租户和阶段组过滤，未覆盖项保留平台默认口径。
     */
    @Test
    @SuppressWarnings("unchecked")
    void shouldListStagesWithinTenantAndStageGroup() {
        TenantStageConfigMapper stageMapper = mock(TenantStageConfigMapper.class);
        when(stageMapper.selectList(any(QueryWrapper.class))).thenReturn(Arrays.asList(
                new TenantStageConfig(1L, null, "opportunity_stage", "qualified", "需求确认", "open", 10, true, true, true),
                new TenantStageConfig(2L, 88L, "opportunity_stage", "proposal", "方案报价", "open", 20, false, true, false),
                new TenantStageConfig(3L, 99L, "opportunity_stage", "secret", "外部阶段", "open", 30, false, true, false)
        ));
        TenantStageConfigService service = new TenantStageConfigService(provider(stageMapper), missingProvider());

        List<Map<String, Object>> stages = service.stages(88L, "opportunity_stage");

        assertEquals(4, stages.size());
        assertTrue(stages.stream().anyMatch(stage -> "qualified".equals(stage.get("stageCode"))
                && Boolean.TRUE.equals(stage.get("defaultStage"))));
        assertTrue(stages.stream().anyMatch(stage -> "proposal".equals(stage.get("stageCode"))
                && "方案报价".equals(stage.get("stageName"))));
        assertTrue(stages.stream().noneMatch(stage -> "外部阶段".equals(stage.get("stageName"))));
    }

    /**
     * 验证阶段表暂无平台种子数据时，仍返回当前阶段组的内置默认阶段。
     */
    @Test
    @SuppressWarnings("unchecked")
    void shouldFallbackToBuiltInStagesWhenTableIsEmpty() {
        TenantStageConfigMapper stageMapper = mock(TenantStageConfigMapper.class);
        when(stageMapper.selectList(any(QueryWrapper.class))).thenReturn(Collections.emptyList());
        TenantStageConfigService service = new TenantStageConfigService(provider(stageMapper), missingProvider());

        List<Map<String, Object>> stages = service.stages(88L, "contract_status");

        assertEquals(3, stages.size());
        assertTrue(stages.stream().anyMatch(stage -> "active".equals(stage.get("stageCode"))));
        assertTrue(stages.stream().allMatch(stage -> Boolean.TRUE.equals(stage.get("readonly"))));
    }

    /**
     * 验证保存阶段时限制阶段组和阶段类型，并写入当前租户边界。
     */
    @Test
    @SuppressWarnings("unchecked")
    void shouldSaveStageConfigWithinCurrentTenant() {
        TenantStageConfigMapper stageMapper = mock(TenantStageConfigMapper.class);
        AuditLogMapper auditLogMapper = mock(AuditLogMapper.class);
        TenantStageConfigService service = new TenantStageConfigService(provider(stageMapper), provider(auditLogMapper));

        Map<String, Object> row = service.saveStage(88L, 20L, map(
                "tenantId", 999L,
                "stageGroup", "ticket_status",
                "stageCode", "waiting_customer",
                "stageName", "等待客户",
                "stageType", "open",
                "sortOrder", 30,
                "defaultStage", false,
                "enabled", true
        ));

        ArgumentCaptor<TenantStageConfig> captor = ArgumentCaptor.forClass(TenantStageConfig.class);
        verify(stageMapper).insert(captor.capture());
        assertEquals(88L, captor.getValue().getTenantId());
        assertEquals("ticket_status", row.get("stageGroup"));
        verify(auditLogMapper).insert(any());
    }

    /**
     * 验证默认阶段仍被有效流程依赖时禁止停用，避免破坏业务流转入口。
     */
    @Test
    @SuppressWarnings("unchecked")
    void shouldRejectDisablingDefaultStageWithActiveDependencies() {
        TenantStageConfigMapper stageMapper = mock(TenantStageConfigMapper.class);
        when(stageMapper.selectOne(any(QueryWrapper.class))).thenReturn(
                new TenantStageConfig(6L, 88L, "customer_lifecycle", "active", "活跃客户", "open", 10, true, true, false)
        );
        TenantStageConfigService service = new TenantStageConfigService(provider(stageMapper), missingProvider());

        IllegalArgumentException error = assertThrows(IllegalArgumentException.class,
                () -> service.changeStageStatus(88L, 20L, "customer_lifecycle", "active", false, 12));

        assertEquals("默认阶段仍被有效业务流程依赖，不能停用", error.getMessage());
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
