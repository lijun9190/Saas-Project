package com.aicode.saas;

import com.aicode.saas.module.audit.mapper.AuditLogMapper;
import com.aicode.saas.module.audit.model.AuditLog;
import com.aicode.saas.module.crm.mapper.LossReasonMapper;
import com.aicode.saas.module.crm.mapper.SalesPipelineMapper;
import com.aicode.saas.module.crm.mapper.SalesStageMapper;
import com.aicode.saas.module.crm.model.LossReason;
import com.aicode.saas.module.crm.model.SalesPipeline;
import com.aicode.saas.module.crm.model.SalesStage;
import com.aicode.saas.service.TenantSalesProcessService;
import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.beans.factory.ObjectProvider;

import java.util.Arrays;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * 租户销售流程配置服务测试，验证销售管道、阶段和输单原因可以按租户独立维护。
 */
class TenantSalesProcessServiceTest {

    /**
     * 验证租户尚未维护配置时返回默认销售流程，保证旧商机数据和新租户可直接使用。
     */
    @Test
    void shouldReturnDefaultSalesProcessWhenTenantHasNoCustomConfiguration() {
        TenantSalesProcessService service = new TenantSalesProcessService(missingProvider(),
                missingProvider(), missingProvider(), missingProvider());

        Map<String, Object> process = service.tenantSalesProcess(88L);

        assertEquals("default", process.get("defaultPipelineCode"));
        List<Map<String, Object>> stages = (List<Map<String, Object>>) process.get("stages");
        assertEquals(5, stages.size());
        assertTrue(stages.stream().anyMatch(stage -> "proposal".equals(stage.get("stageCode"))
                && "报价方案".equals(stage.get("stageName"))
                && Integer.valueOf(14).equals(stage.get("stayLimitDays"))
                && ((List<String>) stage.get("requiredFields")).isEmpty()));
        assertTrue(stages.stream().anyMatch(stage -> "won".equals(stage.get("stageCode"))
                && "won".equals(stage.get("stageType"))));
        List<Map<String, Object>> pipelines = (List<Map<String, Object>>) process.get("pipelines");
        assertEquals(1, pipelines.size());
        assertEquals("default", pipelines.get(0).get("pipelineCode"));
    }

    /**
     * 验证租户可以维护多个销售管道，每个管道读取各自阶段，默认管道继续兼容旧入口字段。
     */
    @Test
    @SuppressWarnings("unchecked")
    void shouldReturnMultipleTenantSalesPipelinesWithIndependentStages() {
        SalesPipelineMapper pipelineMapper = mock(SalesPipelineMapper.class);
        SalesStageMapper stageMapper = mock(SalesStageMapper.class);
        when(pipelineMapper.selectList(any(QueryWrapper.class))).thenReturn(Arrays.asList(
                new SalesPipeline(null, 88L, "default", "默认销售流程", "active"),
                new SalesPipeline(null, 88L, "renewal", "续费销售流程", "active")
        ));
        when(stageMapper.selectList(any(QueryWrapper.class))).thenReturn(
                Arrays.asList(
                        new SalesStage(null, 88L, "default", "discovery", "需求调研", "open", 20, 10, "active"),
                        new SalesStage(null, 88L, "default", "contract", "合同确认", "open", 80, 20, "active")
                ),
                Arrays.asList(
                        new SalesStage(null, 88L, "renewal", "renewal_check", "续费确认", "open", 60, 10, "active"),
                        new SalesStage(null, 88L, "renewal", "renewal_won", "续费成功", "won", 100, 20, "active")
                ),
                Arrays.asList(
                        new SalesStage(null, 88L, "default", "discovery", "需求调研", "open", 20, 10, "active"),
                        new SalesStage(null, 88L, "default", "contract", "合同确认", "open", 80, 20, "active")
                )
        );
        TenantSalesProcessService service = new TenantSalesProcessService(provider(pipelineMapper),
                provider(stageMapper), missingProvider(), missingProvider());

        Map<String, Object> process = service.tenantSalesProcess(88L);

        List<Map<String, Object>> pipelines = (List<Map<String, Object>>) process.get("pipelines");
        assertEquals(2, pipelines.size());
        Map<String, Object> renewal = pipelines.stream()
                .filter(pipeline -> "renewal".equals(pipeline.get("pipelineCode")))
                .findFirst()
                .orElseThrow(() -> new AssertionError("续费管道不存在"));
        List<Map<String, Object>> renewalStages = (List<Map<String, Object>>) renewal.get("stages");
        assertTrue(renewalStages.stream().anyMatch(stage -> "renewal_check".equals(stage.get("stageCode"))
                && "续费确认".equals(stage.get("stageName"))));
        List<Map<String, Object>> defaultStages = (List<Map<String, Object>>) process.get("stages");
        assertTrue(defaultStages.stream().anyMatch(stage -> "contract".equals(stage.get("stageCode"))));
    }

    /**
     * 验证保存销售流程时按当前租户重建配置并写入审计，前端提交的 tenantId 不参与落库。
     */
    @Test
    @SuppressWarnings("unchecked")
    void shouldSaveTenantSalesProcessWithinCurrentTenantAndWriteAudit() {
        SalesPipelineMapper pipelineMapper = mock(SalesPipelineMapper.class);
        SalesStageMapper stageMapper = mock(SalesStageMapper.class);
        LossReasonMapper lossReasonMapper = mock(LossReasonMapper.class);
        AuditLogMapper auditLogMapper = mock(AuditLogMapper.class);
        TenantSalesProcessService service = new TenantSalesProcessService(provider(pipelineMapper),
                provider(stageMapper), provider(lossReasonMapper), provider(auditLogMapper));

        Map<String, Object> result = service.saveTenantSalesProcess(88L, 20L, map(
                "tenantId", 999L,
                "pipelineName", "企业软件销售",
                "stages", Arrays.asList(
                        map("stageCode", "discovery", "stageName", "需求调研", "stageType", "open",
                                "winProbability", 20, "stayLimitDays", 7, "sortOrder", 10),
                        map("stageCode", "contract", "stageName", "合同确认", "stageType", "open",
                                "winProbability", 80, "stayLimitDays", 21,
                                "requiredFields", Arrays.asList("expectedCloseDate"), "sortOrder", 20),
                        map("stageCode", "won", "stageName", "赢单", "stageType", "won",
                                "winProbability", 100, "sortOrder", 30),
                        map("stageCode", "lost", "stageName", "输单", "stageType", "lost",
                                "winProbability", 0, "sortOrder", 40)
                ),
                "lossReasons", Arrays.asList(
                        map("reasonCode", "price", "reasonName", "价格过高", "sortOrder", 10),
                        map("reasonCode", "competitor", "reasonName", "选择竞品", "sortOrder", 20)
                )
        ));

        assertEquals("default", result.get("defaultPipelineCode"));
        ArgumentCaptor<QueryWrapper> pipelineDeleteCaptor = ArgumentCaptor.forClass(QueryWrapper.class);
        verify(pipelineMapper).delete(pipelineDeleteCaptor.capture());
        assertTenantScoped(pipelineDeleteCaptor.getValue(), 88L);
        ArgumentCaptor<SalesPipeline> pipelineCaptor = ArgumentCaptor.forClass(SalesPipeline.class);
        verify(pipelineMapper).insert(pipelineCaptor.capture());
        assertEquals(88L, pipelineCaptor.getValue().getTenantId());
        assertEquals("default", pipelineCaptor.getValue().getPipelineCode());
        assertEquals("企业软件销售", pipelineCaptor.getValue().getPipelineName());
        ArgumentCaptor<SalesStage> stageCaptor = ArgumentCaptor.forClass(SalesStage.class);
        verify(stageMapper, org.mockito.Mockito.times(4)).insert(stageCaptor.capture());
        assertTrue(stageCaptor.getAllValues().stream().allMatch(stage -> Long.valueOf(88L).equals(stage.getTenantId())));
        assertTrue(stageCaptor.getAllValues().stream().anyMatch(stage -> "contract".equals(stage.getStageCode())
                && Integer.valueOf(80).equals(stage.getWinProbability())
                && Integer.valueOf(21).equals(stage.getStayLimitDays())
                && "expectedCloseDate".equals(stage.getRequiredFields())));
        ArgumentCaptor<LossReason> lossReasonCaptor = ArgumentCaptor.forClass(LossReason.class);
        verify(lossReasonMapper, org.mockito.Mockito.times(2)).insert(lossReasonCaptor.capture());
        assertTrue(lossReasonCaptor.getAllValues().stream().allMatch(reason -> Long.valueOf(88L).equals(reason.getTenantId())));
        verify(auditLogMapper).insert(any(AuditLog.class));
    }

    /**
     * 验证保存多个销售管道时按管道分别写入阶段，前端提交的租户编号不会参与落库。
     */
    @Test
    @SuppressWarnings("unchecked")
    void shouldSaveMultipleSalesPipelinesWithIndependentStages() {
        SalesPipelineMapper pipelineMapper = mock(SalesPipelineMapper.class);
        SalesStageMapper stageMapper = mock(SalesStageMapper.class);
        LossReasonMapper lossReasonMapper = mock(LossReasonMapper.class);
        TenantSalesProcessService service = new TenantSalesProcessService(provider(pipelineMapper),
                provider(stageMapper), provider(lossReasonMapper), missingProvider());

        service.saveTenantSalesProcess(88L, 20L, map(
                "tenantId", 999L,
                "defaultPipelineCode", "default",
                "pipelines", Arrays.asList(
                        map("pipelineCode", "default", "pipelineName", "默认销售流程",
                                "stages", Arrays.asList(
                                        map("stageCode", "discovery", "stageName", "需求调研", "stageType", "open",
                                                "winProbability", 20, "sortOrder", 10)
                                )),
                        map("pipelineCode", "renewal", "pipelineName", "续费销售流程",
                                "stages", Arrays.asList(
                                        map("stageCode", "renewal_check", "stageName", "续费确认", "stageType", "open",
                                                "winProbability", 60, "sortOrder", 10),
                                        map("stageCode", "renewal_won", "stageName", "续费成功", "stageType", "won",
                                                "winProbability", 100, "sortOrder", 20)
                                ))
                )
        ));

        ArgumentCaptor<SalesPipeline> pipelineCaptor = ArgumentCaptor.forClass(SalesPipeline.class);
        verify(pipelineMapper, org.mockito.Mockito.times(2)).insert(pipelineCaptor.capture());
        assertTrue(pipelineCaptor.getAllValues().stream().allMatch(pipeline -> Long.valueOf(88L).equals(pipeline.getTenantId())));
        assertTrue(pipelineCaptor.getAllValues().stream().anyMatch(pipeline -> "renewal".equals(pipeline.getPipelineCode())
                && "续费销售流程".equals(pipeline.getPipelineName())));
        ArgumentCaptor<SalesStage> stageCaptor = ArgumentCaptor.forClass(SalesStage.class);
        verify(stageMapper, org.mockito.Mockito.times(3)).insert(stageCaptor.capture());
        assertTrue(stageCaptor.getAllValues().stream().anyMatch(stage -> "renewal".equals(stage.getPipelineCode())
                && "renewal_check".equals(stage.getStageCode())));
    }

    /**
     * 断言查询或更新条件包含 tenant_id 及当前租户值，避免流程配置跨租户删除或读取。
     */
    private void assertTenantScoped(QueryWrapper<?> wrapper, Long tenantId) {
        assertTrue(wrapper.getSqlSegment().contains("tenant_id"));
        assertTrue(wrapper.getParamNameValuePairs().containsValue(tenantId));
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
