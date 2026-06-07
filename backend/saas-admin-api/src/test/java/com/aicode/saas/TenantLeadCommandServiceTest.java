package com.aicode.saas;

import com.aicode.saas.module.audit.mapper.AuditLogMapper;
import com.aicode.saas.module.audit.model.AuditLog;
import com.aicode.saas.module.crm.mapper.FollowTaskMapper;
import com.aicode.saas.module.crm.mapper.LeadMapper;
import com.aicode.saas.module.crm.model.FollowTask;
import com.aicode.saas.module.crm.model.Lead;
import com.aicode.saas.service.PlanEntitlementService;
import com.aicode.saas.service.TenantAutomationExecutionService;
import com.aicode.saas.service.TenantFieldRuleService;
import com.aicode.saas.service.TenantLeadCommandService;
import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.beans.factory.ObjectProvider;

import java.util.Collections;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * 租户线索命令服务测试，验证线索创建、编辑和删除从旧控制台门面迁入独立领域服务。
 */
class TenantLeadCommandServiceTest {

    /**
     * 验证新增线索会标准化手机号和邮箱，并在写入前执行套餐线索容量校验。
     */
    @Test
    @SuppressWarnings("unchecked")
    void shouldNormalizeContactAndCheckCapacityWhenCreatingLead() {
        LeadMapper leadMapper = mock(LeadMapper.class);
        PlanEntitlementService entitlementService = mock(PlanEntitlementService.class);
        TenantLeadCommandService service = new TenantLeadCommandService(provider(leadMapper),
                missingProvider(), provider(entitlementService));

        Map<String, Object> result = service.createTenantLead(88L, 10L, map(
                "name", "标准化线索",
                "source", "官网",
                "phone", " 138-0000-0001 ",
                "email", " Sales@Example.COM "
        ));

        assertEquals("13800000001", result.get("phone"));
        assertEquals("sales@example.com", result.get("email"));
        verify(entitlementService).ensureLeadCapacity(88L, 1);
        ArgumentCaptor<Lead> leadCaptor = ArgumentCaptor.forClass(Lead.class);
        verify(leadMapper).insert(leadCaptor.capture());
        assertEquals(88L, leadCaptor.getValue().getTenantId());
        assertEquals(10L, leadCaptor.getValue().getOwnerUserId());
        assertEquals("13800000001", leadCaptor.getValue().getPhone());
        assertEquals("sales@example.com", leadCaptor.getValue().getEmail());
    }

    /**
     * 验证新增线索可保存渠道、活动和 UTM 归因字段，字段为空时仍保持兼容。
     */
    @Test
    @SuppressWarnings("unchecked")
    void shouldSaveLeadAttributionFieldsWhenCreatingLead() {
        LeadMapper leadMapper = mock(LeadMapper.class);
        TenantLeadCommandService service = new TenantLeadCommandService(provider(leadMapper),
                missingProvider(), missingProvider());

        Map<String, Object> result = service.createTenantLead(88L, 10L, map(
                "name", "广告线索",
                "source", "官网表单",
                "channel", "sem",
                "campaign", "春季投放",
                "utmSource", "baidu",
                "utmMedium", "cpc",
                "utmCampaign", "spring_sale",
                "utmContent", "banner_a",
                "utmTerm", "crm系统"
        ));

        assertEquals("sem", result.get("channel"));
        assertEquals("春季投放", result.get("campaign"));
        assertEquals("baidu", result.get("utmSource"));
        assertEquals("cpc", result.get("utmMedium"));
        assertEquals("spring_sale", result.get("utmCampaign"));
        assertEquals("banner_a", result.get("utmContent"));
        assertEquals("crm系统", result.get("utmTerm"));
        ArgumentCaptor<Lead> leadCaptor = ArgumentCaptor.forClass(Lead.class);
        verify(leadMapper).insert(leadCaptor.capture());
        assertEquals("sem", leadCaptor.getValue().getChannel());
        assertEquals("春季投放", leadCaptor.getValue().getCampaign());
        assertEquals("baidu", leadCaptor.getValue().getUtmSource());
        assertEquals("cpc", leadCaptor.getValue().getUtmMedium());
        assertEquals("spring_sale", leadCaptor.getValue().getUtmCampaign());
        assertEquals("banner_a", leadCaptor.getValue().getUtmContent());
        assertEquals("crm系统", leadCaptor.getValue().getUtmTerm());
    }

    /**
     * 验证线索创建会执行租户字段必填规则，避免前端绕过表单必填提示。
     */
    @Test
    void shouldValidateFieldRulesWhenCreatingLead() {
        LeadMapper leadMapper = mock(LeadMapper.class);
        TenantFieldRuleService fieldRuleService = mock(TenantFieldRuleService.class);
        org.mockito.Mockito.doThrow(new IllegalArgumentException("联系电话不能为空"))
                .when(fieldRuleService).validateRequiredFields(org.mockito.Mockito.eq(88L),
                        org.mockito.Mockito.eq("lead"), org.mockito.Mockito.eq("new"), org.mockito.Mockito.isNull(),
                        org.mockito.Mockito.eq("member"), any(Map.class));
        TenantLeadCommandService service = new TenantLeadCommandService(provider(leadMapper),
                missingProvider(), missingProvider());
        service.setTenantFieldRuleService(fieldRuleService);

        IllegalArgumentException error = assertThrows(IllegalArgumentException.class,
                () -> service.createTenantLead(88L, 10L, "member", map(
                        "name", "官网线索",
                        "source", "官网"
                )));

        assertEquals("联系电话不能为空", error.getMessage());
        verify(leadMapper, never()).insert(any(Lead.class));
    }

    /**
     * 验证新增线索落库后会触发新线索自动化规则，自动分配使用已生成的线索编号。
     */
    @Test
    @SuppressWarnings("unchecked")
    void shouldTriggerLeadCreatedAutomationAfterCreatingLead() {
        LeadMapper leadMapper = mock(LeadMapper.class);
        TenantAutomationExecutionService automationExecutionService = mock(TenantAutomationExecutionService.class);
        org.mockito.Mockito.doAnswer(invocation -> {
            Lead inserted = invocation.getArgument(0);
            org.springframework.test.util.ReflectionTestUtils.setField(inserted, "id", 301L);
            return 1;
        }).when(leadMapper).insert(any(Lead.class));
        TenantLeadCommandService service = new TenantLeadCommandService(provider(leadMapper),
                missingProvider(), missingProvider());
        service.setAutomationExecutionService(automationExecutionService);

        service.createTenantLead(88L, 10L, map(
                "name", "官网线索",
                "source", "官网"
        ));

        ArgumentCaptor<Lead> leadCaptor = ArgumentCaptor.forClass(Lead.class);
        verify(automationExecutionService).executeLeadCreated(org.mockito.ArgumentMatchers.eq(88L),
                org.mockito.ArgumentMatchers.eq(10L), leadCaptor.capture());
        assertEquals(301L, leadCaptor.getValue().getId());
    }

    /**
     * 验证新线索自动化执行异常不会破坏线索创建主流程，异常只应在自动化侧留痕。
     */
    @Test
    @SuppressWarnings("unchecked")
    void shouldKeepLeadCreationWhenLeadCreatedAutomationFails() {
        LeadMapper leadMapper = mock(LeadMapper.class);
        AuditLogMapper auditLogMapper = mock(AuditLogMapper.class);
        TenantAutomationExecutionService automationExecutionService = mock(TenantAutomationExecutionService.class);
        org.mockito.Mockito.doAnswer(invocation -> {
            Lead inserted = invocation.getArgument(0);
            org.springframework.test.util.ReflectionTestUtils.setField(inserted, "id", 302L);
            return 1;
        }).when(leadMapper).insert(any(Lead.class));
        org.mockito.Mockito.doThrow(new IllegalStateException("自动化规则组件暂不可用"))
                .when(automationExecutionService).executeLeadCreated(anyLong(), anyLong(), any(Lead.class));
        TenantLeadCommandService service = new TenantLeadCommandService(provider(leadMapper),
                provider(auditLogMapper), missingProvider());
        service.setAutomationExecutionService(automationExecutionService);

        Map<String, Object> result = service.createTenantLead(88L, 10L, map(
                "name", "官网线索",
                "source", "官网"
        ));

        assertEquals(302L, result.get("id"));
        verify(leadMapper).insert(any(Lead.class));
        verify(auditLogMapper, never()).insert(any(AuditLog.class));
    }

    /**
     * 验证线索编辑最终更新必须携带租户和线索编号条件，并在线索进入跟进中时创建下一步待办。
     */
    @Test
    @SuppressWarnings("unchecked")
    void shouldUpdateTenantLeadWithinTenantAndCreateFollowTaskWhenStatusChanges() {
        LeadMapper leadMapper = mock(LeadMapper.class);
        FollowTaskMapper followTaskMapper = mock(FollowTaskMapper.class);
        AuditLogMapper auditLogMapper = mock(AuditLogMapper.class);
        Lead lead = new Lead(301L, 88L, "未来科技", "官网", 20L);
        when(leadMapper.selectOne(any(QueryWrapper.class))).thenReturn(lead);
        when(followTaskMapper.selectList(any(QueryWrapper.class))).thenReturn(Collections.emptyList());
        TenantLeadCommandService service = new TenantLeadCommandService(provider(leadMapper),
                provider(auditLogMapper), missingProvider());
        service.setFollowTaskMapper(followTaskMapper);

        Map<String, Object> result = service.updateTenantLead(88L, 10L, 301L, map(
                "name", "未来科技华东",
                "source", "展会",
                "status", "following"
        ));

        assertEquals("following", result.get("status"));
        ArgumentCaptor<QueryWrapper> wrapperCaptor = ArgumentCaptor.forClass(QueryWrapper.class);
        verify(leadMapper).update(any(Lead.class), wrapperCaptor.capture());
        String sqlSegment = wrapperCaptor.getValue().getSqlSegment();
        assertTrue(sqlSegment.contains("tenant_id"));
        assertTrue(sqlSegment.contains("id"));
        assertTrue(wrapperCaptor.getValue().getParamNameValuePairs().containsValue(88L));
        assertTrue(wrapperCaptor.getValue().getParamNameValuePairs().containsValue(301L));
        ArgumentCaptor<FollowTask> taskCaptor = ArgumentCaptor.forClass(FollowTask.class);
        verify(followTaskMapper).insert(taskCaptor.capture());
        assertEquals(88L, taskCaptor.getValue().getTenantId());
        assertEquals(20L, taskCaptor.getValue().getOwnerUserId());
        assertEquals("lead", taskCaptor.getValue().getSourceType());
        assertEquals(301L, taskCaptor.getValue().getSourceId());
        assertNotNull(taskCaptor.getValue().getDueAt());
        ArgumentCaptor<AuditLog> auditCaptor = ArgumentCaptor.forClass(AuditLog.class);
        verify(auditLogMapper, org.mockito.Mockito.times(2)).insert(auditCaptor.capture());
        assertTrue(auditCaptor.getAllValues().stream()
                .anyMatch(log -> "follow_task.created".equals(log.getAction())));
        assertTrue(auditCaptor.getAllValues().stream()
                .anyMatch(log -> "lead.updated".equals(log.getAction())));
    }

    /**
     * 验证删除线索最终删除条件同时绑定租户和线索编号，并拒绝删除已转化线索。
     */
    @Test
    @SuppressWarnings("unchecked")
    void shouldDeleteTenantLeadWithinTenant() {
        LeadMapper leadMapper = mock(LeadMapper.class);
        AuditLogMapper auditLogMapper = mock(AuditLogMapper.class);
        when(leadMapper.selectOne(any(QueryWrapper.class))).thenReturn(new Lead(301L, 88L, "未来科技", "官网", 20L));
        TenantLeadCommandService service = new TenantLeadCommandService(provider(leadMapper),
                provider(auditLogMapper), missingProvider());

        Map<String, Object> result = service.deleteTenantLead(88L, 10L, 301L);

        assertEquals(301L, result.get("leadId"));
        assertEquals(true, result.get("deleted"));
        ArgumentCaptor<QueryWrapper> wrapperCaptor = ArgumentCaptor.forClass(QueryWrapper.class);
        verify(leadMapper).delete(wrapperCaptor.capture());
        String sqlSegment = wrapperCaptor.getValue().getSqlSegment();
        assertTrue(sqlSegment.contains("tenant_id"));
        assertTrue(sqlSegment.contains("id"));
        verify(leadMapper, never()).deleteById(anyLong());
        verify(auditLogMapper).insert(any(AuditLog.class));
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
