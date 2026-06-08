package com.aicode.saas;

import com.aicode.saas.module.billing.mapper.EntitlementUsageMapper;
import com.aicode.saas.module.billing.mapper.PlanEntitlementMapper;
import com.aicode.saas.module.billing.mapper.SubscriptionMapper;
import com.aicode.saas.module.billing.model.EntitlementUsage;
import com.aicode.saas.module.billing.model.PlanEntitlementDefinition;
import com.aicode.saas.module.billing.model.Subscription;
import com.aicode.saas.module.crm.mapper.AttachmentMapper;
import com.aicode.saas.module.crm.mapper.AutomationRuleMapper;
import com.aicode.saas.module.crm.mapper.ContractMapper;
import com.aicode.saas.module.crm.mapper.CustomerMapper;
import com.aicode.saas.module.crm.mapper.LeadMapper;
import com.aicode.saas.module.crm.mapper.OpportunityMapper;
import com.aicode.saas.module.crm.mapper.TenantImportBatchMapper;
import com.aicode.saas.module.crm.model.Attachment;
import com.aicode.saas.module.tenant.mapper.TenantMemberMapper;
import com.aicode.saas.service.CommercialUsageMeterService;
import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.ObjectProvider;

import java.time.YearMonth;
import java.util.Arrays;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

/**
 * 正式商用用量计量服务测试，验证数量限额和用量口径统一来自业务元数据。
 */
class CommercialUsageMeterServiceTest {

    /**
     * 验证租户用量摘要覆盖成员、客户、线索、商机、合同、附件、自动化、导出和导入批次口径。
     */
    @Test
    @SuppressWarnings("unchecked")
    void shouldBuildTenantUsageSummaryFromMetadataAndPlanEntitlements() {
        SubscriptionMapper subscriptionMapper = mock(SubscriptionMapper.class);
        PlanEntitlementMapper entitlementMapper = mock(PlanEntitlementMapper.class);
        TenantMemberMapper memberMapper = mock(TenantMemberMapper.class);
        CustomerMapper customerMapper = mock(CustomerMapper.class);
        LeadMapper leadMapper = mock(LeadMapper.class);
        OpportunityMapper opportunityMapper = mock(OpportunityMapper.class);
        ContractMapper contractMapper = mock(ContractMapper.class);
        AttachmentMapper attachmentMapper = mock(AttachmentMapper.class);
        AutomationRuleMapper automationRuleMapper = mock(AutomationRuleMapper.class);
        EntitlementUsageMapper usageMapper = mock(EntitlementUsageMapper.class);
        TenantImportBatchMapper importBatchMapper = mock(TenantImportBatchMapper.class);
        when(subscriptionMapper.selectOne(any(QueryWrapper.class)))
                .thenReturn(new Subscription(1L, 88L, "professional", "manual"));
        when(entitlementMapper.selectList(any(QueryWrapper.class))).thenReturn(Arrays.asList(
                quantity("member.limit", "成员数", 20, "人", 10),
                quantity("customer.limit", "客户数", 500, "个", 20),
                quantity("lead.limit", "线索数", 2000, "条", 30),
                quantity("opportunity.limit", "商机数", 200, "个", 40),
                quantity("contract.limit", "合同数", 100, "份", 50),
                quantity("attachment.storage.mb", "附件容量", 1024, "MB", 60),
                quantity("automation.rule.limit", "自动化规则数", 10, "条", 70),
                usage("export.monthly", "月导出次数", 100, "次/月", 80),
                usage("import.batch.monthly", "月导入批次数", 20, "批/月", 90)
        ));
        when(memberMapper.selectCount(any(QueryWrapper.class))).thenReturn(6L);
        when(customerMapper.selectCount(any(QueryWrapper.class))).thenReturn(80L);
        when(leadMapper.selectCount(any(QueryWrapper.class))).thenReturn(120L);
        when(opportunityMapper.selectCount(any(QueryWrapper.class))).thenReturn(12L);
        when(contractMapper.selectCount(any(QueryWrapper.class))).thenReturn(5L);
        when(automationRuleMapper.selectCount(any(QueryWrapper.class))).thenReturn(3L);
        when(importBatchMapper.selectCount(any(QueryWrapper.class))).thenReturn(4L);
        when(usageMapper.selectOne(any(QueryWrapper.class))).thenReturn(
                new EntitlementUsage(7L, 88L, "export", YearMonth.now().toString(), 7));
        when(attachmentMapper.selectList(any(QueryWrapper.class))).thenReturn(Arrays.asList(
                attachment(1L, 88L, 1024L * 1024L),
                attachment(2L, 88L, 2L * 1024L * 1024L),
                attachment(3L, 99L, 9L * 1024L * 1024L)
        ));
        CommercialUsageMeterService service = new CommercialUsageMeterService(
                provider(subscriptionMapper), provider(entitlementMapper), provider(memberMapper),
                provider(customerMapper), provider(leadMapper), provider(opportunityMapper),
                provider(contractMapper), provider(attachmentMapper), provider(automationRuleMapper),
                provider(usageMapper), provider(importBatchMapper));

        Map<String, Object> summary = service.tenantUsageSummary(88L);
        Map<String, Map<String, Object>> rows = indexRows((List<Map<String, Object>>) summary.get("rows"));

        assertEquals("professional", summary.get("planCode"));
        assertEquals(6L, rows.get("member.limit").get("usedValue"));
        assertEquals(14L, rows.get("member.limit").get("remainingValue"));
        assertEquals(80L, rows.get("customer.limit").get("usedValue"));
        assertEquals(120L, rows.get("lead.limit").get("usedValue"));
        assertEquals(12L, rows.get("opportunity.limit").get("usedValue"));
        assertEquals(5L, rows.get("contract.limit").get("usedValue"));
        assertEquals(3L, rows.get("attachment.storage.mb").get("usedValue"));
        assertEquals("crm_attachment.file_size", rows.get("attachment.storage.mb").get("usageSource"));
        assertEquals(3L, rows.get("automation.rule.limit").get("usedValue"));
        assertEquals(7L, rows.get("export.monthly").get("usedValue"));
        assertEquals(4L, rows.get("import.batch.monthly").get("usedValue"));
        assertTrue(((List<String>) summary.get("entitlementCodes")).contains("attachment.storage.mb"));
    }

    /**
     * 验证正式商用 formal 订阅也能生成用量摘要，避免限额守卫只兼容历史 active 状态。
     */
    @Test
    @SuppressWarnings("unchecked")
    void shouldBuildUsageSummaryForFormalCommercialSubscription() {
        SubscriptionMapper subscriptionMapper = mock(SubscriptionMapper.class);
        PlanEntitlementMapper entitlementMapper = mock(PlanEntitlementMapper.class);
        TenantMemberMapper memberMapper = mock(TenantMemberMapper.class);
        CustomerMapper customerMapper = mock(CustomerMapper.class);
        LeadMapper leadMapper = mock(LeadMapper.class);
        OpportunityMapper opportunityMapper = mock(OpportunityMapper.class);
        ContractMapper contractMapper = mock(ContractMapper.class);
        AttachmentMapper attachmentMapper = mock(AttachmentMapper.class);
        AutomationRuleMapper automationRuleMapper = mock(AutomationRuleMapper.class);
        EntitlementUsageMapper usageMapper = mock(EntitlementUsageMapper.class);
        TenantImportBatchMapper importBatchMapper = mock(TenantImportBatchMapper.class);
        when(subscriptionMapper.selectOne(any(QueryWrapper.class)))
                .thenReturn(new Subscription(1L, 88L, "professional", "formal",
                        java.time.LocalDateTime.now().minusDays(1),
                        java.time.LocalDateTime.now().plusDays(30),
                        false, java.time.LocalDateTime.now().plusDays(20), "正式订阅", "pilot_conversion"));
        when(entitlementMapper.selectList(any(QueryWrapper.class))).thenReturn(Collections.singletonList(
                quantity("member.limit", "成员数", 20, "人", 10)
        ));
        when(memberMapper.selectCount(any(QueryWrapper.class))).thenReturn(6L);
        when(customerMapper.selectCount(any(QueryWrapper.class))).thenReturn(0L);
        when(leadMapper.selectCount(any(QueryWrapper.class))).thenReturn(0L);
        when(opportunityMapper.selectCount(any(QueryWrapper.class))).thenReturn(0L);
        when(contractMapper.selectCount(any(QueryWrapper.class))).thenReturn(0L);
        when(automationRuleMapper.selectCount(any(QueryWrapper.class))).thenReturn(0L);
        when(importBatchMapper.selectCount(any(QueryWrapper.class))).thenReturn(0L);
        when(attachmentMapper.selectList(any(QueryWrapper.class))).thenReturn(Collections.emptyList());
        when(usageMapper.selectOne(any(QueryWrapper.class))).thenReturn(null);
        CommercialUsageMeterService service = new CommercialUsageMeterService(
                provider(subscriptionMapper), provider(entitlementMapper), provider(memberMapper),
                provider(customerMapper), provider(leadMapper), provider(opportunityMapper),
                provider(contractMapper), provider(attachmentMapper), provider(automationRuleMapper),
                provider(usageMapper), provider(importBatchMapper));

        Map<String, Object> summary = service.tenantUsageSummary(88L);

        assertEquals("professional", summary.get("planCode"));
        assertTrue(((List<String>) summary.get("entitlementCodes")).contains("member.limit"));
    }

    private PlanEntitlementDefinition quantity(String code, String name, int limit, String unit, int order) {
        return new PlanEntitlementDefinition(null, "professional", code, name,
                "quantity", true, limit, unit, false, order);
    }

    private PlanEntitlementDefinition usage(String code, String name, int limit, String unit, int order) {
        return new PlanEntitlementDefinition(null, "professional", code, name,
                "usage", true, limit, unit, false, order);
    }

    private Attachment attachment(Long id, Long tenantId, Long fileSize) {
        return new Attachment(id, tenantId, "customer", 501L, 501L,
                "file.pdf", "application/pdf", fileSize, "tenant/" + tenantId + "/file.pdf", 10L);
    }

    private Map<String, Map<String, Object>> indexRows(List<Map<String, Object>> rows) {
        Map<String, Map<String, Object>> result = new LinkedHashMap<>();
        for (Map<String, Object> row : rows) {
            result.put(String.valueOf(row.get("entitlementCode")), row);
        }
        return result;
    }

    @SuppressWarnings("unchecked")
    private <T> ObjectProvider<T> provider(T value) {
        ObjectProvider<T> provider = mock(ObjectProvider.class);
        when(provider.getIfAvailable()).thenReturn(value);
        return provider;
    }
}
