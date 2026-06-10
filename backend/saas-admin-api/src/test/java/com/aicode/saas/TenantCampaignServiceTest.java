package com.aicode.saas;

import com.aicode.saas.module.audit.mapper.AuditLogMapper;
import com.aicode.saas.module.audit.model.AuditLog;
import com.aicode.saas.module.crm.mapper.CampaignMapper;
import com.aicode.saas.module.crm.mapper.LeadMapper;
import com.aicode.saas.module.crm.model.Campaign;
import com.aicode.saas.module.crm.model.Lead;
import com.aicode.saas.service.TenantCampaignService;
import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.beans.factory.ObjectProvider;

import java.time.LocalDateTime;
import java.util.Arrays;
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
 * 租户 Campaign 服务测试，验证营销活动对象按登录态租户、负责人范围和状态规则收敛。
 */
class TenantCampaignServiceTest {

    /**
     * 验证 Campaign 列表按当前租户和普通成员本人负责人范围查询，不能因前端筛选扩大读取范围。
     */
    @Test
    @SuppressWarnings("unchecked")
    void shouldListCampaignsWithinTenantAndReadableOwnerScope() {
        CampaignMapper campaignMapper = mock(CampaignMapper.class);
        Campaign owned = campaign(101L, 88L, "CAMP-001", "官网试用", 20L, "active");
        when(campaignMapper.selectList(any(QueryWrapper.class))).thenReturn(Arrays.asList(
                owned,
                campaign(102L, 99L, "CAMP-OUT", "外部活动", 30L, "active")
        ));
        TenantCampaignService service = new TenantCampaignService(provider(campaignMapper), missingProvider());

        List<Map<String, Object>> rows = service.campaigns(88L, 20L, "member", null, null,
                999L, null, null, null, null);

        assertEquals(1, rows.size());
        assertEquals("CAMP-001", rows.get(0).get("campaignCode"));
        ArgumentCaptor<QueryWrapper> queryCaptor = ArgumentCaptor.forClass(QueryWrapper.class);
        verify(campaignMapper).selectList(queryCaptor.capture());
        String sql = queryCaptor.getValue().getTargetSql();
        assertTrue(sql.contains("tenant_id"));
        assertTrue(sql.contains("owner_user_id"));
    }

    /**
     * 验证创建 Campaign 忽略前端伪造租户，并校验编码、预算和时间窗口后写入审计。
     */
    @Test
    @SuppressWarnings("unchecked")
    void shouldCreateCampaignWithinCurrentTenantAndWriteAudit() {
        CampaignMapper campaignMapper = mock(CampaignMapper.class);
        AuditLogMapper auditLogMapper = mock(AuditLogMapper.class);
        TenantCampaignService service = new TenantCampaignService(provider(campaignMapper), provider(auditLogMapper));

        Map<String, Object> row = service.createCampaign(88L, 20L, map(
                "tenantId", 99L,
                "campaignCode", "CAMP-2026-001",
                "campaignName", "官网试用推广",
                "source", "官网表单",
                "channel", "web",
                "batchCode", "BATCH-001",
                "ownerUserId", 20L,
                "budgetCent", 120000L,
                "budgetType", "planned",
                "startAt", "2026-06-01T00:00:00",
                "endAt", "2026-06-30T23:59:59",
                "remark", "站内 Campaign"
        ));

        assertEquals(88L, row.get("tenantId"));
        assertEquals("CAMP-2026-001", row.get("campaignCode"));
        assertEquals("draft", row.get("status"));
        ArgumentCaptor<Campaign> campaignCaptor = ArgumentCaptor.forClass(Campaign.class);
        verify(campaignMapper).insert(campaignCaptor.capture());
        assertEquals(88L, campaignCaptor.getValue().getTenantId());
        assertEquals(20L, campaignCaptor.getValue().getCreatedByUserId());
        assertEquals("BATCH-001", campaignCaptor.getValue().getBatchCode());
        ArgumentCaptor<AuditLog> auditCaptor = ArgumentCaptor.forClass(AuditLog.class);
        verify(auditLogMapper).insert(auditCaptor.capture());
        assertEquals("campaign.created", auditCaptor.getValue().getAction());
        assertEquals("campaign", auditCaptor.getValue().getObjectType());
    }

    /**
     * 验证启停 Campaign 只更新当前租户内对象，并记录状态变更审计。
     */
    @Test
    @SuppressWarnings("unchecked")
    void shouldChangeCampaignStatusWithinTenantAndAudit() {
        CampaignMapper campaignMapper = mock(CampaignMapper.class);
        AuditLogMapper auditLogMapper = mock(AuditLogMapper.class);
        when(campaignMapper.selectOne(any(QueryWrapper.class))).thenReturn(
                campaign(101L, 88L, "CAMP-001", "官网试用", 20L, "draft"));
        TenantCampaignService service = new TenantCampaignService(provider(campaignMapper), provider(auditLogMapper));

        Map<String, Object> row = service.changeCampaignStatus(88L, 20L, 101L, "active");

        assertEquals("active", row.get("status"));
        verify(campaignMapper).update(any(Campaign.class), any(QueryWrapper.class));
        ArgumentCaptor<AuditLog> auditCaptor = ArgumentCaptor.forClass(AuditLog.class);
        verify(auditLogMapper).insert(auditCaptor.capture());
        assertEquals("campaign.status_changed", auditCaptor.getValue().getAction());
    }

    /**
     * 验证 Campaign 详情包含受控线索统计和转化结果，前端页面不自行扩大统计口径。
     */
    @Test
    @SuppressWarnings("unchecked")
    void shouldAttachLeadStatsWhenReadingCampaignDetail() {
        CampaignMapper campaignMapper = mock(CampaignMapper.class);
        LeadMapper leadMapper = mock(LeadMapper.class);
        when(campaignMapper.selectOne(any(QueryWrapper.class))).thenReturn(
                campaign(101L, 88L, "CAMP-001", "官网试用", 20L, "active"));
        Lead newLead = new Lead(301L, 88L, "官网线索", "官网表单", 20L);
        newLead.updateCampaignNurture(101L, "官网试用", "nurturing", 60,
                LocalDateTime.parse("2026-06-11T18:00:00"), null, null);
        Lead convertedLead = new Lead(302L, 88L, "转化线索", "官网表单", 20L);
        convertedLead.updateCampaignNurture(101L, "官网试用", "qualified", 90,
                LocalDateTime.parse("2026-06-11T18:00:00"),
                LocalDateTime.parse("2026-06-10T10:00:00"), null);
        convertedLead.markConverted(401L);
        when(leadMapper.selectList(any(QueryWrapper.class))).thenReturn(Arrays.asList(newLead, convertedLead,
                new Lead(303L, 99L, "外部线索", "官网表单", 20L)));
        TenantCampaignService service = new TenantCampaignService(provider(campaignMapper), missingProvider());
        service.setLeadMapper(leadMapper);

        Map<String, Object> detail = service.campaignDetail(88L, 20L, "tenant_admin", 101L);

        assertEquals(2, detail.get("leadCount"));
        assertEquals(1, detail.get("convertedLeadCount"));
        assertEquals(50, detail.get("conversionRatePercent"));
        assertEquals(150, detail.get("totalLeadScore"));
        assertEquals(75, detail.get("averageLeadScore"));
        assertEquals(2, detail.get("slaDueLeadCount"));
        assertEquals(1, detail.get("firstRespondedLeadCount"));
        assertEquals(50, detail.get("responseRatePercent"));
        ArgumentCaptor<QueryWrapper> queryCaptor = ArgumentCaptor.forClass(QueryWrapper.class);
        verify(leadMapper).selectList(queryCaptor.capture());
        String sql = queryCaptor.getValue().getTargetSql();
        assertTrue(sql.contains("tenant_id"));
        assertTrue(sql.contains("campaign_id"));
    }

    /**
     * 验证 Campaign 时间窗口必须合法，避免后续统计出现结束早于开始的活动。
     */
    @Test
    void shouldRejectInvalidCampaignTimeWindow() {
        TenantCampaignService service = new TenantCampaignService(provider(mock(CampaignMapper.class)), missingProvider());

        IllegalArgumentException exception = assertThrows(IllegalArgumentException.class,
                () -> service.createCampaign(88L, 20L, map(
                        "campaignCode", "CAMP-2026-001",
                        "campaignName", "官网试用推广",
                        "budgetCent", 0,
                        "startAt", "2026-06-30T00:00:00",
                        "endAt", "2026-06-01T00:00:00"
                )));

        assertEquals("Campaign 结束时间不能早于开始时间", exception.getMessage());
    }

    private Campaign campaign(Long id, Long tenantId, String code, String name, Long ownerUserId, String status) {
        Campaign campaign = new Campaign(id, tenantId, code, name, 10L);
        campaign.updateProfile(name, "官网表单", "web", "BATCH-001", ownerUserId, 1000L,
                "planned", LocalDateTime.now().minusDays(1), LocalDateTime.now().plusDays(10), null);
        campaign.changeStatus(status);
        return campaign;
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
