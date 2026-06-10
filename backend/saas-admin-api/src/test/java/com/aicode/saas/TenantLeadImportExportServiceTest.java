package com.aicode.saas;

import com.aicode.saas.module.audit.mapper.AuditLogMapper;
import com.aicode.saas.module.audit.model.AuditLog;
import com.aicode.saas.module.crm.mapper.LeadMapper;
import com.aicode.saas.module.crm.model.Lead;
import com.aicode.saas.service.PlanEntitlementService;
import com.aicode.saas.service.TenantLeadImportExportService;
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
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * 租户线索导入导出服务测试，验证 CSV 解析、导出权益和冲突清洗从旧控制台门面迁入独立领域服务。
 */
class TenantLeadImportExportServiceTest {

    /**
     * 验证线索导出先消耗套餐导出权益，再按当前租户和普通成员负责人范围生成 CSV。
     */
    @Test
    @SuppressWarnings("unchecked")
    void shouldExportTenantLeadsWithinTenantAndOwnerScope() {
        LeadMapper leadMapper = mock(LeadMapper.class);
        AuditLogMapper auditLogMapper = mock(AuditLogMapper.class);
        PlanEntitlementService entitlementService = mock(PlanEntitlementService.class);
        Lead websiteLead = new Lead(301L, 88L, "未来线索", "官网表单", 10L);
        websiteLead.updateContactInfo("13800000001", "lead@example.com");
        when(leadMapper.selectList(any(QueryWrapper.class))).thenReturn(Arrays.asList(
                websiteLead,
                new Lead(302L, 88L, "北辰线索", "展会", 10L)
        ));
        TenantLeadImportExportService service = new TenantLeadImportExportService(provider(leadMapper),
                provider(auditLogMapper), provider(entitlementService));

        Map<String, Object> result = service.exportTenantLeads(88L, 10L, "member");

        assertEquals("leads-88.csv", result.get("filename"));
        assertEquals(2, result.get("count"));
        String content = String.valueOf(result.get("content"));
        assertTrue(content.contains("线索ID,线索名称,来源,电话,邮箱,负责人ID,状态,转化客户ID"));
        assertTrue(content.contains("301,未来线索,官网表单,13800000001,lead@example.com,10,new,"));
        verify(entitlementService).ensureFeatureEnabled(88L, "export");
        verify(entitlementService).consumeMonthlyExportQuota(88L);
        ArgumentCaptor<QueryWrapper> queryCaptor = ArgumentCaptor.forClass(QueryWrapper.class);
        verify(leadMapper).selectList(queryCaptor.capture());
        String sqlSegment = queryCaptor.getValue().getSqlSegment();
        assertTrue(sqlSegment.contains("tenant_id"));
        assertTrue(sqlSegment.contains("owner_user_id"));
        assertTrue(queryCaptor.getValue().getParamNameValuePairs().containsValue(10L));
        ArgumentCaptor<AuditLog> auditCaptor = ArgumentCaptor.forClass(AuditLog.class);
        verify(auditLogMapper).insert(auditCaptor.capture());
        assertEquals("lead.exported", auditCaptor.getValue().getAction());
        assertEquals("导出线索 2 条", auditCaptor.getValue().getDetail());
    }

    /**
     * 验证正式导入可跳过服务端识别出的冲突行，只写入无冲突线索并按实际写入数校验容量。
     */
    @Test
    @SuppressWarnings("unchecked")
    void shouldImportTenantLeadsWithConflictSummaryAndSkipConflicts() {
        LeadMapper leadMapper = mock(LeadMapper.class);
        AuditLogMapper auditLogMapper = mock(AuditLogMapper.class);
        PlanEntitlementService entitlementService = mock(PlanEntitlementService.class);
        when(leadMapper.selectList(any(QueryWrapper.class))).thenReturn(Arrays.asList(
                new Lead(301L, 88L, "已有重复", "历史导入", 10L)
        ));
        TenantLeadImportExportService service = new TenantLeadImportExportService(provider(leadMapper),
                provider(auditLogMapper), provider(entitlementService));

        Map<String, Object> result = service.importTenantLeads(88L, 10L, map(
                "tenantId", 999L,
                "skipConflictRows", true,
                "content", "name,source,phone,email\n已有重复,官网表单,13800000001,\n本批重复,展会,,same@example.com\n本批重复,广告投放,,SAME@EXAMPLE.COM\n安全线索,官网表单,,\n"
        ));

        assertEquals(1, result.get("count"));
        Map<String, Object> summary = (Map<String, Object>) result.get("summary");
        assertEquals(1, summary.get("createdCount"));
        assertEquals(3, summary.get("skippedConflictCount"));
        assertEquals(3, summary.get("conflictCount"));
        verify(entitlementService).ensureLeadCapacity(88L, 1);
        ArgumentCaptor<Lead> leadCaptor = ArgumentCaptor.forClass(Lead.class);
        verify(leadMapper).insert(leadCaptor.capture());
        assertEquals(88L, leadCaptor.getValue().getTenantId());
        assertEquals(10L, leadCaptor.getValue().getOwnerUserId());
        assertEquals("安全线索", leadCaptor.getValue().getName());
        ArgumentCaptor<AuditLog> auditCaptor = ArgumentCaptor.forClass(AuditLog.class);
        verify(auditLogMapper).insert(auditCaptor.capture());
        assertEquals("lead.imported", auditCaptor.getValue().getAction());
        assertEquals("导入线索 1 条，跳过冲突 3 条", auditCaptor.getValue().getDetail());
    }

    /**
     * 验证导入预览只解析 CSV 和读取冲突摘要，不占用容量、不写入线索、不记录成功导入审计。
     */
    @Test
    @SuppressWarnings("unchecked")
    void shouldPreviewTenantLeadImportWithoutWritingOrConsumingCapacity() {
        LeadMapper leadMapper = mock(LeadMapper.class);
        AuditLogMapper auditLogMapper = mock(AuditLogMapper.class);
        PlanEntitlementService entitlementService = mock(PlanEntitlementService.class);
        when(leadMapper.selectList(any(QueryWrapper.class))).thenReturn(Arrays.asList(
                new Lead(301L, 88L, "已有重复", "历史导入", 10L)
        ));
        TenantLeadImportExportService service = new TenantLeadImportExportService(provider(leadMapper),
                provider(auditLogMapper), provider(entitlementService));

        Map<String, Object> result = service.previewTenantLeadImport(88L, 10L, map(
                "tenantId", 999L,
                "content", "name,source\n已有重复,官网表单\n新增线索,展会\n"
        ));

        assertEquals(88L, result.get("tenantId"));
        assertEquals(2, result.get("previewCount"));
        assertEquals(false, result.get("imported"));
        Map<String, Object> summary = (Map<String, Object>) result.get("summary");
        assertEquals(2, summary.get("createdCount"));
        assertEquals(1, summary.get("conflictCount"));
        verify(entitlementService, never()).ensureLeadCapacity(anyLong(), anyInt());
        verify(leadMapper, never()).insert(any(Lead.class));
        verify(auditLogMapper, never()).insert(any(AuditLog.class));
    }

    /**
     * 验证导入预览支持自定义字段映射，并返回识别字段和冲突字段。
     */
    @Test
    @SuppressWarnings("unchecked")
    void shouldPreviewLeadImportWithFieldMappingAndConflictFields() {
        LeadMapper leadMapper = mock(LeadMapper.class);
        when(leadMapper.selectList(any(QueryWrapper.class))).thenReturn(Arrays.asList(
                new Lead(301L, 88L, "已有重复", "历史导入", 10L)
        ));
        TenantLeadImportExportService service = new TenantLeadImportExportService(provider(leadMapper),
                provider(mock(AuditLogMapper.class)), provider(mock(PlanEntitlementService.class)));

        Map<String, Object> result = service.previewTenantLeadImport(88L, 10L, map(
                "content", "公司,渠道,手机号,广告来源\n已有重复,官网表单,13800000001,baidu\n",
                "fieldMapping", map(
                        "name", "公司",
                        "source", "渠道",
                        "phone", "手机号",
                        "utmSource", "广告来源"
                )
        ));

        Map<String, Object> summary = (Map<String, Object>) result.get("summary");
        assertTrue(((List<String>) summary.get("recognizedFields")).contains("utmSource"));
        assertTrue(((List<String>) summary.get("conflictFields")).contains("name"));
    }

    /**
     * 验证正式导入会按字段映射落库，支持映射到归因字段。
     */
    @Test
    @SuppressWarnings("unchecked")
    void shouldImportLeadRowsByFieldMapping() {
        LeadMapper leadMapper = mock(LeadMapper.class);
        when(leadMapper.selectList(any(QueryWrapper.class))).thenReturn(java.util.Collections.emptyList());
        TenantLeadImportExportService service = new TenantLeadImportExportService(provider(leadMapper),
                provider(mock(AuditLogMapper.class)), provider(mock(PlanEntitlementService.class)));

        service.importTenantLeads(88L, 10L, map(
                "content", "公司,渠道,手机号,广告来源,活动ID,培育阶段,评分,SLA截止,首次响应,无效原因\n"
                        + "映射线索,官网表单,13800000001,baidu,501,nurturing,72,2026-06-11T09:30:00,2026-06-10T10:00:00,\n",
                "fieldMapping", map(
                        "name", "公司",
                        "source", "渠道",
                        "phone", "手机号",
                        "utmSource", "广告来源",
                        "campaignId", "活动ID",
                        "nurtureStage", "培育阶段",
                        "leadScore", "评分",
                        "slaDeadlineAt", "SLA截止",
                        "firstResponseAt", "首次响应",
                        "invalidReason", "无效原因"
                )
        ));

        ArgumentCaptor<Lead> leadCaptor = ArgumentCaptor.forClass(Lead.class);
        verify(leadMapper).insert(leadCaptor.capture());
        assertEquals("映射线索", leadCaptor.getValue().getName());
        assertEquals("官网表单", leadCaptor.getValue().getSource());
        assertEquals("13800000001", leadCaptor.getValue().getPhone());
        assertEquals("baidu", leadCaptor.getValue().getUtmSource());
        assertEquals(501L, leadCaptor.getValue().getCampaignId());
        assertEquals("nurturing", leadCaptor.getValue().getNurtureStage());
        assertEquals(72, leadCaptor.getValue().getLeadScore());
        assertEquals(java.time.LocalDateTime.parse("2026-06-11T09:30:00"), leadCaptor.getValue().getSlaDeadlineAt());
        assertEquals(java.time.LocalDateTime.parse("2026-06-10T10:00:00"), leadCaptor.getValue().getFirstResponseAt());
    }

    /**
     * 构造可返回指定 Bean 的 ObjectProvider，贴近服务构造器的依赖注入方式。
     */
    @SuppressWarnings("unchecked")
    private <T> ObjectProvider<T> provider(T value) {
        ObjectProvider<T> provider = mock(ObjectProvider.class);
        when(provider.getIfAvailable()).thenReturn(value);
        return provider;
    }

    /**
     * 按顺序构造测试入参，保持用例里的业务字段更容易阅读。
     */
    private Map<String, Object> map(Object... values) {
        java.util.Map<String, Object> data = new java.util.LinkedHashMap<>();
        for (int i = 0; i < values.length; i += 2) {
            data.put(String.valueOf(values[i]), values[i + 1]);
        }
        return data;
    }
}
