package com.aicode.saas;

import com.aicode.saas.module.audit.mapper.AuditLogMapper;
import com.aicode.saas.module.crm.mapper.ReportViewMapper;
import com.aicode.saas.module.crm.mapper.TenantBusinessConfigMapper;
import com.aicode.saas.module.crm.mapper.TenantDictionaryItemMapper;
import com.aicode.saas.module.crm.mapper.TenantInitializationStatusMapper;
import com.aicode.saas.module.crm.mapper.TenantNumberingRuleMapper;
import com.aicode.saas.module.crm.mapper.TenantStageConfigMapper;
import com.aicode.saas.module.crm.model.ReportView;
import com.aicode.saas.module.crm.model.TenantBusinessConfig;
import com.aicode.saas.module.crm.model.TenantDictionaryItem;
import com.aicode.saas.module.crm.model.TenantInitializationStatus;
import com.aicode.saas.module.crm.model.TenantNumberingRule;
import com.aicode.saas.module.crm.model.TenantStageConfig;
import com.aicode.saas.service.TenantInitializationTemplateService;
import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.beans.factory.ObjectProvider;

import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.atLeastOnce;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * 租户初始化模板服务测试，验证平台默认模板内容完整且初始化应用可幂等重试。
 */
class TenantInitializationTemplateServiceTest {

    /**
     * 验证平台默认模板包含新租户启动所需的字典、阶段、编号规则、业务规则和默认报表视图。
     */
    @Test
    @SuppressWarnings("unchecked")
    void shouldExposeCompletePlatformDefaultTemplateForPlatformAndTenantView() {
        TenantInitializationTemplateService service = service(null, null, null, null, null, null, null);

        Map<String, Object> platformTemplate = service.defaultTemplate("platform", "platform_admin");
        Map<String, Object> tenantTemplate = service.defaultTemplate("tenant", "tenant_admin");

        assertEquals("platform", platformTemplate.get("source"));
        assertEquals(Boolean.TRUE, platformTemplate.get("maintainable"));
        assertEquals(Boolean.FALSE, tenantTemplate.get("maintainable"));
        assertTrue(((List<Map<String, Object>>) platformTemplate.get("dictionaryItems")).stream()
                .anyMatch(item -> "customer_level".equals(item.get("dictionaryType"))
                        && "vip".equals(item.get("itemCode"))));
        assertTrue(((List<Map<String, Object>>) platformTemplate.get("stageConfigs")).stream()
                .anyMatch(stage -> "opportunity_stage".equals(stage.get("stageGroup"))
                        && "qualified".equals(stage.get("stageCode"))
                        && Boolean.TRUE.equals(stage.get("defaultStage"))));
        assertTrue(((List<Map<String, Object>>) platformTemplate.get("stageConfigs")).stream()
                .anyMatch(stage -> "customer_lifecycle".equals(stage.get("stageGroup"))
                        && "active".equals(stage.get("stageCode"))));
        assertTrue(((List<Map<String, Object>>) platformTemplate.get("numberingRules")).stream()
                .anyMatch(rule -> "customer".equals(rule.get("objectType")) && "CUST".equals(rule.get("prefix"))));
        assertTrue(((List<Map<String, Object>>) platformTemplate.get("businessRules")).stream()
                .anyMatch(rule -> "renewal_reminder_days".equals(rule.get("ruleKey"))));
        assertTrue(((List<Map<String, Object>>) platformTemplate.get("businessRules")).stream()
                .anyMatch(rule -> "public_pool_claim_limit".equals(rule.get("ruleKey"))));
        assertTrue(((List<Map<String, Object>>) platformTemplate.get("businessRules")).stream()
                .anyMatch(rule -> "public_pool_owner_protect_days".equals(rule.get("ruleKey"))));
        assertTrue(((List<Map<String, Object>>) platformTemplate.get("reportViews")).stream()
                .anyMatch(view -> "sales".equals(view.get("reportType")) && Boolean.TRUE.equals(view.get("shared"))));
    }

    /**
     * 验证初始化会补齐缺失配置并记录成功状态，便于新租户首次进入后立即可用。
     */
    @Test
    @SuppressWarnings("unchecked")
    void shouldApplyDefaultTemplateAndRecordSuccessStatus() {
        TenantDictionaryItemMapper dictionaryMapper = mock(TenantDictionaryItemMapper.class);
        TenantStageConfigMapper stageMapper = mock(TenantStageConfigMapper.class);
        TenantNumberingRuleMapper numberingRuleMapper = mock(TenantNumberingRuleMapper.class);
        TenantBusinessConfigMapper businessConfigMapper = mock(TenantBusinessConfigMapper.class);
        ReportViewMapper reportViewMapper = mock(ReportViewMapper.class);
        TenantInitializationStatusMapper statusMapper = mock(TenantInitializationStatusMapper.class);
        when(dictionaryMapper.selectOne(any(QueryWrapper.class))).thenReturn(null);
        when(stageMapper.selectOne(any(QueryWrapper.class))).thenReturn(null);
        when(numberingRuleMapper.selectOne(any(QueryWrapper.class))).thenReturn(null);
        when(businessConfigMapper.selectOne(any(QueryWrapper.class))).thenReturn(null);
        when(reportViewMapper.selectOne(any(QueryWrapper.class))).thenReturn(null);
        when(statusMapper.selectOne(any(QueryWrapper.class))).thenReturn(null);
        TenantInitializationTemplateService service = service(dictionaryMapper, stageMapper, numberingRuleMapper,
                businessConfigMapper, reportViewMapper, statusMapper, null);

        Map<String, Object> status = service.applyDefaultTemplate(88L, 10L, "新租户创建后自动初始化");

        assertEquals("success", status.get("status"));
        assertTrue(((Integer) status.get("createdCount")) > 0);
        verify(dictionaryMapper, atLeastOnce()).insert(any(TenantDictionaryItem.class));
        verify(stageMapper, atLeastOnce()).insert(any(TenantStageConfig.class));
        verify(numberingRuleMapper, atLeastOnce()).insert(any(TenantNumberingRule.class));
        verify(businessConfigMapper, atLeastOnce()).insert(any(TenantBusinessConfig.class));
        verify(reportViewMapper, atLeastOnce()).insert(any(ReportView.class));
        ArgumentCaptor<TenantInitializationStatus> statusCaptor =
                ArgumentCaptor.forClass(TenantInitializationStatus.class);
        verify(statusMapper).insert(statusCaptor.capture());
        assertEquals(88L, statusCaptor.getValue().getTenantId());
        assertEquals("success", statusCaptor.getValue().getStatus());
        assertEquals("新租户创建后自动初始化", statusCaptor.getValue().getReason());
    }

    /**
     * 验证重复初始化遇到已有租户覆盖配置时只跳过不覆盖，避免破坏租户已调整口径。
     */
    @Test
    @SuppressWarnings("unchecked")
    void shouldSkipExistingTenantConfigWhenApplyingTemplateAgain() {
        TenantDictionaryItemMapper dictionaryMapper = mock(TenantDictionaryItemMapper.class);
        TenantStageConfigMapper stageMapper = mock(TenantStageConfigMapper.class);
        TenantNumberingRuleMapper numberingRuleMapper = mock(TenantNumberingRuleMapper.class);
        TenantBusinessConfigMapper businessConfigMapper = mock(TenantBusinessConfigMapper.class);
        ReportViewMapper reportViewMapper = mock(ReportViewMapper.class);
        TenantInitializationStatusMapper statusMapper = mock(TenantInitializationStatusMapper.class);
        when(dictionaryMapper.selectOne(any(QueryWrapper.class))).thenReturn(
                new TenantDictionaryItem(1L, 88L, "customer_level", "vip", "重点客户", 20, true, true));
        when(stageMapper.selectOne(any(QueryWrapper.class))).thenReturn(
                new TenantStageConfig(2L, 88L, "opportunity_stage", "qualified", "需求确认", "open", 10, true, true, true));
        when(numberingRuleMapper.selectOne(any(QueryWrapper.class))).thenReturn(
                new TenantNumberingRule(3L, 88L, "customer", "CUS", "yyyy", 12, 4, true));
        when(businessConfigMapper.selectOne(any(QueryWrapper.class))).thenReturn(
                new TenantBusinessConfig(4L, 88L, "business_rule", "renewal_reminder_days", "45", true, 2, "tenant"));
        when(reportViewMapper.selectOne(any(QueryWrapper.class))).thenReturn(
                new ReportView(5L, 88L, 0L, "销售漏斗默认视图", "sales", "bar", "{}", "{}", "{}", true));
        TenantInitializationStatus existing = new TenantInitializationStatus(6L, 88L, "v1", "success",
                0, 10, null, "重复初始化");
        when(statusMapper.selectOne(any(QueryWrapper.class))).thenReturn(existing);
        TenantInitializationTemplateService service = service(dictionaryMapper, stageMapper, numberingRuleMapper,
                businessConfigMapper, reportViewMapper, statusMapper, null);

        Map<String, Object> status = service.applyDefaultTemplate(88L, 10L, "首次进入配置中心补偿初始化");

        assertEquals("success", status.get("status"));
        assertEquals(0, status.get("createdCount"));
        assertTrue(((Integer) status.get("skippedCount")) > 0);
        verify(dictionaryMapper, never()).insert(any(TenantDictionaryItem.class));
        verify(stageMapper, never()).insert(any(TenantStageConfig.class));
        verify(numberingRuleMapper, never()).insert(any(TenantNumberingRule.class));
        verify(businessConfigMapper, never()).insert(any(TenantBusinessConfig.class));
        verify(reportViewMapper, never()).insert(any(ReportView.class));
        verify(statusMapper).updateById(existing);
    }

    /**
     * 验证初始化失败会保留 failed 状态和脱敏错误摘要，后续仍可再次执行初始化。
     */
    @Test
    @SuppressWarnings("unchecked")
    void shouldRecordFailedStatusWhenInitializationFails() {
        TenantDictionaryItemMapper dictionaryMapper = mock(TenantDictionaryItemMapper.class);
        TenantInitializationStatusMapper statusMapper = mock(TenantInitializationStatusMapper.class);
        when(dictionaryMapper.selectOne(any(QueryWrapper.class))).thenReturn(null);
        when(dictionaryMapper.insert(any(TenantDictionaryItem.class))).thenThrow(new RuntimeException("连接超时"));
        when(statusMapper.selectOne(any(QueryWrapper.class))).thenReturn(null);
        TenantInitializationTemplateService service = service(dictionaryMapper, null, null, null, null, statusMapper, null);

        IllegalStateException error = assertThrows(IllegalStateException.class,
                () -> service.applyDefaultTemplate(88L, 10L, "初始化失败重试"));

        assertTrue(error.getMessage().contains("租户初始化失败"));
        ArgumentCaptor<TenantInitializationStatus> statusCaptor =
                ArgumentCaptor.forClass(TenantInitializationStatus.class);
        verify(statusMapper).insert(statusCaptor.capture());
        assertEquals("failed", statusCaptor.getValue().getStatus());
        assertTrue(statusCaptor.getValue().getLastError().contains("连接超时"));
    }

    private TenantInitializationTemplateService service(TenantDictionaryItemMapper dictionaryMapper,
                                                       TenantStageConfigMapper stageMapper,
                                                       TenantNumberingRuleMapper numberingRuleMapper,
                                                       TenantBusinessConfigMapper businessConfigMapper,
                                                       ReportViewMapper reportViewMapper,
                                                       TenantInitializationStatusMapper statusMapper,
                                                       AuditLogMapper auditLogMapper) {
        return new TenantInitializationTemplateService(provider(dictionaryMapper), provider(stageMapper),
                provider(numberingRuleMapper), provider(businessConfigMapper), provider(reportViewMapper),
                provider(statusMapper), provider(auditLogMapper));
    }

    @SuppressWarnings("unchecked")
    private <T> ObjectProvider<T> provider(T value) {
        ObjectProvider<T> provider = mock(ObjectProvider.class);
        when(provider.getIfAvailable()).thenReturn(value);
        return provider;
    }
}
