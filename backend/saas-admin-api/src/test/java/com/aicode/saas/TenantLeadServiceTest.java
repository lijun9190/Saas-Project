package com.aicode.saas;

import com.aicode.saas.module.crm.mapper.LeadMapper;
import com.aicode.saas.module.crm.model.Lead;
import com.aicode.saas.service.RuntimeModeGuard;
import com.aicode.saas.service.TenantLeadService;
import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.beans.factory.ObjectProvider;

import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * 租户线索服务测试，验证线索查询、分页、质量摘要和重复检测从旧控制台门面迁入独立领域服务。
 */
class TenantLeadServiceTest {

    /**
     * 验证真实模式线索表为空时返回空集合，不再回落固定线索。
     */
    @Test
    @SuppressWarnings("unchecked")
    void shouldReturnEmptyLeadsWhenRealDatabaseIsEmpty() {
        LeadMapper leadMapper = mock(LeadMapper.class);
        when(leadMapper.selectList(any(QueryWrapper.class))).thenReturn(Collections.emptyList());
        TenantLeadService service = new TenantLeadService(provider(leadMapper));
        service.setRuntimeModeGuard(new RuntimeModeGuard("real"));

        assertEquals(Collections.emptyList(), service.tenantLeads(88L));
    }

    /**
     * 验证真实模式线索 Mapper 缺失时明确失败，不用固定 CRM 对象掩盖故障。
     */
    @Test
    void shouldRejectMissingLeadMapperInRealMode() {
        TenantLeadService service = new TenantLeadService(missingProvider());
        service.setRuntimeModeGuard(new RuntimeModeGuard("real"));

        com.aicode.saas.common.RuntimeDependencyUnavailableException error = assertThrows(
                com.aicode.saas.common.RuntimeDependencyUnavailableException.class,
                () -> service.tenantLeads(88L));

        assertEquals("线索查询组件不可用", error.getMessage());
    }

    /**
     * 验证显式演示模式在线索 Mapper 缺失时仍可使用受控固定线索。
     */
    @Test
    void shouldKeepDemoLeadsInExplicitDemoMode() {
        TenantLeadService service = new TenantLeadService(missingProvider());
        service.setRuntimeModeGuard(new RuntimeModeGuard("demo"));

        List<Map<String, Object>> leads = service.tenantLeads(88L);

        assertEquals(2, leads.size());
        assertEquals("海风制造", leads.get(0).get("name"));
    }

    /**
     * 验证线索分页查询会保留租户隔离、关键字搜索、状态、来源和负责人筛选，并返回分页元数据。
     */
    @Test
    @SuppressWarnings("unchecked")
    void shouldPageTenantLeadsWithinCurrentTenant() {
        LeadMapper leadMapper = mock(LeadMapper.class);
        ObjectProvider<LeadMapper> leadMapperProvider = provider(leadMapper);
        Page<Lead> pageResult = new Page<>(2, 10);
        pageResult.setTotal(18);
        Lead lead = new Lead(301L, 88L, "未来线索", "官网表单", 10L);
        lead.updateAttribution("sem", "春季投放", "baidu", "cpc", "spring_sale", "banner_a", "crm");
        lead.updateCampaignNurture(501L, "春季投放", "nurturing", 72,
                java.time.LocalDateTime.parse("2026-06-11T09:30:00"),
                java.time.LocalDateTime.parse("2026-06-10T10:00:00"), null);
        pageResult.setRecords(Arrays.asList(lead));
        when(leadMapper.selectPage(any(Page.class), any(QueryWrapper.class))).thenReturn(pageResult);
        TenantLeadService service = new TenantLeadService(leadMapperProvider);

        Map<String, Object> result = service.tenantLeadsPage(88L, "官网", "following", "展会",
                10L, 2, 10);

        assertEquals(2L, result.get("page"));
        assertEquals(10L, result.get("pageSize"));
        assertEquals(18L, result.get("total"));
        List<Map<String, Object>> records = (List<Map<String, Object>>) result.get("records");
        assertEquals(1, records.size());
        assertEquals(301L, records.get(0).get("id"));
        assertEquals("sem", records.get(0).get("channel"));
        assertEquals("春季投放", records.get(0).get("campaign"));
        assertEquals(501L, records.get(0).get("campaignId"));
        assertEquals("nurturing", records.get(0).get("nurtureStage"));
        assertEquals(72, records.get(0).get("leadScore"));
        assertEquals(java.time.LocalDateTime.parse("2026-06-11T09:30:00"), records.get(0).get("slaDeadlineAt"));
        assertEquals(java.time.LocalDateTime.parse("2026-06-10T10:00:00"), records.get(0).get("firstResponseAt"));
        ArgumentCaptor<QueryWrapper> queryCaptor = ArgumentCaptor.forClass(QueryWrapper.class);
        verify(leadMapper).selectPage(any(Page.class), queryCaptor.capture());
        String sqlSegment = queryCaptor.getValue().getSqlSegment();
        assertTrue(sqlSegment.contains("tenant_id"));
        assertTrue(sqlSegment.contains("name"));
        assertTrue(sqlSegment.contains("source"));
        assertTrue(sqlSegment.contains("status"));
        assertTrue(sqlSegment.contains("owner_user_id"));
        assertTrue(queryCaptor.getValue().getParamNameValuePairs().containsValue("展会"));
        assertTrue(queryCaptor.getValue().getParamNameValuePairs().containsValue(10L));
    }

    /**
     * 验证线索质量摘要按当前租户真实线索聚合来源和重复名称，普通成员只能统计本人负责范围。
     */
    @Test
    @SuppressWarnings("unchecked")
    void shouldBuildLeadQualitySummaryWithinCurrentTenantAndOwnerScope() {
        LeadMapper leadMapper = mock(LeadMapper.class);
        ObjectProvider<LeadMapper> leadMapperProvider = provider(leadMapper);
        Lead convertedWebsiteLead = new Lead(301L, 88L, "未来科技", "官网表单", 10L);
        convertedWebsiteLead.updateCampaignNurture(501L, "春季投放", "qualified", 80,
                java.time.LocalDateTime.parse("2026-06-11T18:00:00"),
                java.time.LocalDateTime.parse("2026-06-10T10:00:00"), null);
        convertedWebsiteLead.markConverted(401L);
        Lead exhibitionLead = new Lead(302L, 88L, "未来科技", "展会", 10L);
        exhibitionLead.updateCampaignNurture(502L, "展会批次", "nurturing", 20,
                null, null, null);
        Lead websiteLead = new Lead(303L, 88L, "北辰制造", "官网表单", 10L);
        websiteLead.updateCampaignNurture(501L, "春季投放", "nurturing", 60,
                java.time.LocalDateTime.parse("2026-06-11T18:00:00"),
                java.time.LocalDateTime.parse("2026-06-10T11:00:00"), null);
        when(leadMapper.selectList(any(QueryWrapper.class))).thenReturn(Arrays.asList(
                convertedWebsiteLead,
                exhibitionLead,
                websiteLead,
                new Lead(304L, 88L, "空来源线索", "   ", 10L)
        ));
        TenantLeadService service = new TenantLeadService(leadMapperProvider);

        Map<String, Object> result = service.tenantLeadQualitySummary(88L, 10L, "member");

        assertEquals(4, result.get("totalCount"));
        List<Map<String, Object>> sourceStats = (List<Map<String, Object>>) result.get("sourceStats");
        assertEquals("官网表单", sourceStats.get(0).get("source"));
        assertEquals(2, sourceStats.get(0).get("count"));
        assertEquals(1, sourceStats.get(0).get("convertedLeadCount"));
        assertEquals(50, sourceStats.get(0).get("conversionRatePercent"));
        assertEquals(140, sourceStats.get(0).get("totalLeadScore"));
        assertEquals("展会", sourceStats.get(1).get("source"));
        assertEquals(1, sourceStats.get(1).get("count"));
        assertEquals("未标注", sourceStats.get(2).get("source"));
        List<Map<String, Object>> campaignStats = (List<Map<String, Object>>) result.get("campaignStats");
        assertTrue(campaignStats.stream().anyMatch(row -> Long.valueOf(501L).equals(row.get("campaignId"))
                && "春季投放".equals(row.get("campaign"))
                && Integer.valueOf(2).equals(row.get("leadCount"))
                && Integer.valueOf(1).equals(row.get("convertedLeadCount"))
                && Integer.valueOf(50).equals(row.get("conversionRatePercent"))
                && Integer.valueOf(140).equals(row.get("totalLeadScore"))
                && Integer.valueOf(2).equals(row.get("firstRespondedLeadCount"))));
        Map<String, Object> responseMetrics = (Map<String, Object>) result.get("responseMetrics");
        assertEquals(4, responseMetrics.get("leadCount"));
        assertEquals(2, responseMetrics.get("slaDueLeadCount"));
        assertEquals(2, responseMetrics.get("firstRespondedLeadCount"));
        assertEquals(50, responseMetrics.get("responseRatePercent"));
        List<Map<String, Object>> duplicateNameGroups = (List<Map<String, Object>>) result.get("duplicateNameGroups");
        assertEquals(1, duplicateNameGroups.size());
        assertEquals("未来科技", duplicateNameGroups.get(0).get("name"));
        assertEquals(2, duplicateNameGroups.get(0).get("count"));
        assertEquals(Arrays.asList(301L, 302L), duplicateNameGroups.get(0).get("leadIds"));
        ArgumentCaptor<QueryWrapper> queryCaptor = ArgumentCaptor.forClass(QueryWrapper.class);
        verify(leadMapper).selectList(queryCaptor.capture());
        String sqlSegment = queryCaptor.getValue().getSqlSegment();
        assertTrue(sqlSegment.contains("tenant_id"));
        assertTrue(sqlSegment.contains("owner_user_id"));
        assertTrue(queryCaptor.getValue().getParamNameValuePairs().containsValue(10L));
    }

    /**
     * 验证重复线索检测支持名称、手机号和邮箱，并为 owner/admin 保留当前租户全量检测范围。
     */
    @Test
    @SuppressWarnings("unchecked")
    void shouldBuildTenantLeadDuplicatesForAdminWithinCurrentTenant() {
        LeadMapper leadMapper = mock(LeadMapper.class);
        ObjectProvider<LeadMapper> leadMapperProvider = provider(leadMapper);
        Lead websiteLead = new Lead(301L, 88L, "未来科技", "官网表单", 10L);
        websiteLead.updateContactInfo("13800000001", "same@example.com");
        Lead exhibitionLead = new Lead(302L, 88L, " 未来科技 ", "展会", 11L);
        exhibitionLead.updateContactInfo("13800000002", "same@example.com");
        Lead phoneLead = new Lead(303L, 88L, "北辰制造", "官网表单", 10L);
        phoneLead.updateContactInfo("13800000001", "beichen@example.com");
        when(leadMapper.selectList(any(QueryWrapper.class))).thenReturn(Arrays.asList(
                websiteLead,
                exhibitionLead,
                phoneLead
        ));
        TenantLeadService service = new TenantLeadService(leadMapperProvider);

        Map<String, Object> result = service.tenantLeadDuplicates(88L, 10L, "admin");

        assertEquals(Arrays.asList("name", "phone", "email", "name_phone", "name_email", "name_phone_email"),
                result.get("supportedTypes"));
        assertEquals("all", result.get("selectedRule"));
        List<Map<String, Object>> groups = (List<Map<String, Object>>) result.get("duplicateGroups");
        assertEquals(3, groups.size());
        assertTrue(hasDuplicateLeadGroup(groups, "name", "未来科技", Arrays.asList(301L, 302L)));
        assertTrue(hasDuplicateLeadGroup(groups, "phone", "13800000001", Arrays.asList(301L, 303L)));
        assertTrue(hasDuplicateLeadGroup(groups, "email", "same@example.com", Arrays.asList(301L, 302L)));
        List<Map<String, Object>> leads = (List<Map<String, Object>>) groups.get(0).get("leads");
        assertEquals(301L, leads.get(0).get("id"));
        assertEquals("官网表单", leads.get(0).get("source"));
        assertEquals("13800000001", leads.get(0).get("phone"));
        assertEquals("same@example.com", leads.get(0).get("email"));
        assertTrue(leads.get(0).containsKey("createdAt"));
        assertTrue(leads.get(0).containsKey("campaignId"));
        assertTrue(leads.get(0).containsKey("nurtureStage"));
        assertTrue(leads.get(0).containsKey("leadScore"));
        assertTrue(leads.get(0).containsKey("slaDeadlineAt"));
        assertTrue(leads.get(0).containsKey("firstResponseAt"));
        assertTrue(leads.get(0).containsKey("invalidReason"));
        assertTrue(leads.get(0).containsKey("lastFollowAt"));
        assertTrue(leads.get(0).containsKey("unfollowedDays"));
        ArgumentCaptor<QueryWrapper> queryCaptor = ArgumentCaptor.forClass(QueryWrapper.class);
        verify(leadMapper).selectList(queryCaptor.capture());
        String sqlSegment = queryCaptor.getValue().getSqlSegment();
        assertTrue(sqlSegment.contains("tenant_id"));
        assertFalse(sqlSegment.contains("owner_user_id"));
    }

    /**
     * 验证重复检测可按租户选择的组合规则收敛结果，避免只想按公司和电话判断时混入邮箱重复。
     */
    @Test
    @SuppressWarnings("unchecked")
    void shouldBuildTenantLeadDuplicatesBySelectedCompositeRule() {
        LeadMapper leadMapper = mock(LeadMapper.class);
        ObjectProvider<LeadMapper> leadMapperProvider = provider(leadMapper);
        Lead websiteLead = new Lead(301L, 88L, "未来科技", "官网表单", 10L);
        websiteLead.updateContactInfo("13800000001", "same@example.com");
        Lead sameCompanyPhoneLead = new Lead(302L, 88L, " 未来科技 ", "展会", 11L);
        sameCompanyPhoneLead.updateContactInfo("138-0000-0001", "east@example.com");
        Lead sameEmailLead = new Lead(303L, 88L, "北辰制造", "官网表单", 10L);
        sameEmailLead.updateContactInfo("13800000003", "same@example.com");
        when(leadMapper.selectList(any(QueryWrapper.class))).thenReturn(Arrays.asList(
                websiteLead,
                sameCompanyPhoneLead,
                sameEmailLead
        ));
        TenantLeadService service = new TenantLeadService(leadMapperProvider);

        Map<String, Object> result = service.tenantLeadDuplicates(88L, 10L, "admin", "name_phone");

        assertEquals("name_phone", result.get("selectedRule"));
        assertEquals(Arrays.asList("name", "phone", "email", "name_phone", "name_email", "name_phone_email"),
                result.get("supportedTypes"));
        List<Map<String, Object>> groups = (List<Map<String, Object>>) result.get("duplicateGroups");
        assertEquals(1, groups.size());
        assertTrue(hasDuplicateLeadGroup(groups, "name_phone", "未来科技 / 13800000001",
                Arrays.asList(301L, 302L)));
    }

    private boolean hasDuplicateLeadGroup(List<Map<String, Object>> groups, String type,
                                          String key, List<Long> leadIds) {
        for (Map<String, Object> group : groups) {
            if (type.equals(group.get("duplicateType"))
                    && key.equals(group.get("duplicateKey"))
                    && leadIds.equals(group.get("leadIds"))) {
                return true;
            }
        }
        return false;
    }

    @SuppressWarnings("unchecked")
    private <T> ObjectProvider<T> provider(T value) {
        ObjectProvider<T> provider = mock(ObjectProvider.class);
        when(provider.getIfAvailable()).thenReturn(value);
        return provider;
    }

    /**
     * 创建不提供线索 Mapper 的 Provider，用于验证运行模式下的依赖缺失语义。
     */
    @SuppressWarnings("unchecked")
    private <T> ObjectProvider<T> missingProvider() {
        ObjectProvider<T> provider = mock(ObjectProvider.class);
        when(provider.getIfAvailable()).thenReturn(null);
        return provider;
    }
}
