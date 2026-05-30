package com.aicode.saas;

import com.aicode.saas.module.audit.mapper.AuditLogMapper;
import com.aicode.saas.module.audit.model.AuditLog;
import com.aicode.saas.module.crm.mapper.LeadFollowRecordMapper;
import com.aicode.saas.module.crm.mapper.LeadMapper;
import com.aicode.saas.module.crm.model.Lead;
import com.aicode.saas.module.crm.model.LeadFollowRecord;
import com.aicode.saas.service.TenantLeadMergeService;
import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import com.baomidou.mybatisplus.core.conditions.update.UpdateWrapper;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.beans.factory.ObjectProvider;

import java.util.Arrays;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * 租户线索合并服务测试，验证重复线索合并从旧控制台门面迁入独立领域服务。
 */
class TenantLeadMergeServiceTest {

    /**
     * 验证重复线索合并只使用服务端租户和可见范围，合并后迁移跟进记录、删除重复线索并写入审计。
     */
    @Test
    @SuppressWarnings("unchecked")
    void shouldMergeTenantDuplicateLeadsWithinCurrentTenantAndWriteAuditLog() {
        LeadMapper leadMapper = mock(LeadMapper.class);
        LeadFollowRecordMapper leadFollowRecordMapper = mock(LeadFollowRecordMapper.class);
        AuditLogMapper auditLogMapper = mock(AuditLogMapper.class);
        when(leadMapper.selectOne(any(QueryWrapper.class))).thenReturn(
                new Lead(301L, 88L, "未来科技", null, null),
                new Lead(302L, 88L, " 未来科技 ", "展会", 10L)
        );
        TenantLeadMergeService service = new TenantLeadMergeService(provider(leadMapper), provider(auditLogMapper));
        service.setLeadFollowRecordMapper(leadFollowRecordMapper);

        Map<String, Object> result = service.mergeTenantLeads(88L, 10L, "admin", map(
                "tenantId", 999L,
                "masterLeadId", 301L,
                "mergedLeadIds", Arrays.asList(302L)
        ));

        assertEquals(301L, result.get("masterLeadId"));
        assertEquals(Arrays.asList(302L), result.get("mergedLeadIds"));
        assertEquals(1, result.get("mergedCount"));
        assertEquals("name", result.get("duplicateReason"));
        ArgumentCaptor<QueryWrapper> selectCaptor = ArgumentCaptor.forClass(QueryWrapper.class);
        verify(leadMapper, times(2)).selectOne(selectCaptor.capture());
        for (QueryWrapper wrapper : selectCaptor.getAllValues()) {
            assertTrue(wrapper.getSqlSegment().contains("tenant_id"));
            assertTrue(wrapper.getParamNameValuePairs().containsValue(88L));
        }
        ArgumentCaptor<UpdateWrapper> followUpdateCaptor = ArgumentCaptor.forClass(UpdateWrapper.class);
        verify(leadFollowRecordMapper).update(isNull(), followUpdateCaptor.capture());
        assertTrue(followUpdateCaptor.getValue().getSqlSegment().contains("tenant_id"));
        assertTrue(followUpdateCaptor.getValue().getSqlSegment().contains("lead_id"));
        assertTrue(followUpdateCaptor.getValue().getParamNameValuePairs().containsValue(88L));
        assertTrue(followUpdateCaptor.getValue().getParamNameValuePairs().containsValue(302L));
        ArgumentCaptor<QueryWrapper> deleteCaptor = ArgumentCaptor.forClass(QueryWrapper.class);
        verify(leadMapper).delete(deleteCaptor.capture());
        assertTrue(deleteCaptor.getValue().getSqlSegment().contains("tenant_id"));
        assertTrue(deleteCaptor.getValue().getParamNameValuePairs().containsValue(88L));
        assertTrue(deleteCaptor.getValue().getParamNameValuePairs().containsValue(302L));
        ArgumentCaptor<AuditLog> auditCaptor = ArgumentCaptor.forClass(AuditLog.class);
        verify(auditLogMapper).insert(auditCaptor.capture());
        assertEquals("lead.merged", auditCaptor.getValue().getAction());
        assertTrue(auditCaptor.getValue().getDetail().contains("301"));
        assertTrue(auditCaptor.getValue().getDetail().contains("302"));
    }

    /**
     * 验证手机号或邮箱重复的线索也可以合并，并补齐主线索缺失的来源、负责人和联系方式。
     */
    @Test
    @SuppressWarnings("unchecked")
    void shouldMergeDuplicateLeadsByEmailAndFillMissingContactInfo() {
        LeadMapper leadMapper = mock(LeadMapper.class);
        LeadFollowRecordMapper leadFollowRecordMapper = mock(LeadFollowRecordMapper.class);
        AuditLogMapper auditLogMapper = mock(AuditLogMapper.class);
        Lead masterLead = new Lead(301L, 88L, "未来科技", null, null);
        masterLead.updateContactInfo(null, "same@example.com");
        Lead mergedLead = new Lead(302L, 88L, "未来科技华东", "展会", 10L);
        mergedLead.updateContactInfo("13800000002", "same@example.com");
        when(leadMapper.selectOne(any(QueryWrapper.class))).thenReturn(masterLead, mergedLead);
        TenantLeadMergeService service = new TenantLeadMergeService(provider(leadMapper), provider(auditLogMapper));
        service.setLeadFollowRecordMapper(leadFollowRecordMapper);

        Map<String, Object> result = service.mergeTenantLeads(88L, 10L, "admin", map(
                "masterLeadId", 301L,
                "mergedLeadIds", Arrays.asList(302L),
                "duplicateType", "email"
        ));

        assertEquals("email", result.get("duplicateReason"));
        ArgumentCaptor<Lead> leadCaptor = ArgumentCaptor.forClass(Lead.class);
        verify(leadMapper).update(leadCaptor.capture(), any(QueryWrapper.class));
        assertEquals("展会", leadCaptor.getValue().getSource());
        assertEquals(10L, leadCaptor.getValue().getOwnerUserId());
        assertEquals("13800000002", leadCaptor.getValue().getPhone());
        assertEquals("same@example.com", leadCaptor.getValue().getEmail());
        ArgumentCaptor<AuditLog> auditCaptor = ArgumentCaptor.forClass(AuditLog.class);
        verify(auditLogMapper).insert(auditCaptor.capture());
        assertTrue(auditCaptor.getValue().getDetail().contains("重复原因=email"));
    }

    /**
     * 验证组合重复规则合并时会校验组合值一致，并在返回值和审计明细中保留组合重复类型。
     */
    @Test
    @SuppressWarnings("unchecked")
    void shouldMergeDuplicateLeadsByCompositeRuleAndKeepDuplicateType() {
        LeadMapper leadMapper = mock(LeadMapper.class);
        LeadFollowRecordMapper leadFollowRecordMapper = mock(LeadFollowRecordMapper.class);
        AuditLogMapper auditLogMapper = mock(AuditLogMapper.class);
        Lead masterLead = new Lead(301L, 88L, "未来科技", "官网表单", 10L);
        masterLead.updateContactInfo("13800000001", "master@example.com");
        Lead mergedLead = new Lead(302L, 88L, " 未来科技 ", "展会", 11L);
        mergedLead.updateContactInfo("138-0000-0001", "merged@example.com");
        when(leadMapper.selectOne(any(QueryWrapper.class))).thenReturn(masterLead, mergedLead);
        TenantLeadMergeService service = new TenantLeadMergeService(provider(leadMapper), provider(auditLogMapper));
        service.setLeadFollowRecordMapper(leadFollowRecordMapper);

        Map<String, Object> result = service.mergeTenantLeads(88L, 10L, "admin", map(
                "masterLeadId", 301L,
                "mergedLeadIds", Arrays.asList(302L),
                "duplicateType", "name_phone"
        ));

        assertEquals("name_phone", result.get("duplicateReason"));
        ArgumentCaptor<AuditLog> auditCaptor = ArgumentCaptor.forClass(AuditLog.class);
        verify(auditLogMapper).insert(auditCaptor.capture());
        assertTrue(auditCaptor.getValue().getDetail().contains("重复原因=name_phone"));
    }

    /**
     * 验证普通成员不能通过合并接口处理本人不可见线索，避免借合并动作跨负责人删除数据。
     */
    @Test
    @SuppressWarnings("unchecked")
    void shouldRejectMergeWhenMemberCannotReadMergedLead() {
        LeadMapper leadMapper = mock(LeadMapper.class);
        LeadFollowRecordMapper leadFollowRecordMapper = mock(LeadFollowRecordMapper.class);
        AuditLogMapper auditLogMapper = mock(AuditLogMapper.class);
        when(leadMapper.selectOne(any(QueryWrapper.class))).thenReturn(
                new Lead(301L, 88L, "未来科技", "官网表单", 10L),
                null
        );
        TenantLeadMergeService service = new TenantLeadMergeService(provider(leadMapper), provider(auditLogMapper));
        service.setLeadFollowRecordMapper(leadFollowRecordMapper);

        IllegalArgumentException exception = assertThrows(IllegalArgumentException.class,
                () -> service.mergeTenantLeads(88L, 10L, "member", map(
                        "masterLeadId", 301L,
                        "mergedLeadIds", Arrays.asList(302L)
                )));

        assertEquals("线索不存在或不属于当前企业", exception.getMessage());
        verify(leadFollowRecordMapper, never()).update(any(LeadFollowRecord.class), any(UpdateWrapper.class));
        verify(leadMapper, never()).delete(any(QueryWrapper.class));
        verify(auditLogMapper, never()).insert(any(AuditLog.class));
    }

    /**
     * 验证合并请求必须提供有效且不重复的被合并线索编号，不能把主线索放入被合并列表。
     */
    @Test
    void shouldRejectInvalidMergeLeadIds() {
        LeadMapper leadMapper = mock(LeadMapper.class);
        TenantLeadMergeService service = new TenantLeadMergeService(provider(leadMapper), missingProvider());

        IllegalArgumentException emptyException = assertThrows(IllegalArgumentException.class,
                () -> service.mergeTenantLeads(88L, 10L, "admin", map(
                        "masterLeadId", 301L,
                        "mergedLeadIds", Arrays.asList()
                )));
        IllegalArgumentException duplicatedException = assertThrows(IllegalArgumentException.class,
                () -> service.mergeTenantLeads(88L, 10L, "admin", map(
                        "masterLeadId", 301L,
                        "mergedLeadIds", Arrays.asList(302L, 302L)
                )));
        IllegalArgumentException masterException = assertThrows(IllegalArgumentException.class,
                () -> service.mergeTenantLeads(88L, 10L, "admin", map(
                        "masterLeadId", 301L,
                        "mergedLeadIds", Arrays.asList(301L)
                )));

        assertEquals("请选择要合并的线索", emptyException.getMessage());
        assertEquals("被合并线索编号不能重复", duplicatedException.getMessage());
        assertEquals("主线索不能同时作为被合并线索", masterException.getMessage());
        verify(leadMapper, never()).selectOne(any(QueryWrapper.class));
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
     * 构造不可用的 ObjectProvider，用于验证可选 Mapper 或审计缺失时的兼容路径。
     */
    @SuppressWarnings("unchecked")
    private <T> ObjectProvider<T> missingProvider() {
        ObjectProvider<T> provider = mock(ObjectProvider.class);
        when(provider.getIfAvailable()).thenReturn(null);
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
