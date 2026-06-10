package com.aicode.saas;

import com.aicode.saas.module.audit.mapper.AuditLogMapper;
import com.aicode.saas.module.audit.model.AuditLog;
import com.aicode.saas.module.crm.mapper.CustomerOwnerHistoryMapper;
import com.aicode.saas.module.crm.mapper.CustomerMapper;
import com.aicode.saas.module.crm.mapper.FollowTaskMapper;
import com.aicode.saas.module.crm.mapper.LeadMapper;
import com.aicode.saas.module.crm.mapper.OpportunityMapper;
import com.aicode.saas.module.crm.mapper.HandoverBatchMapper;
import com.aicode.saas.module.crm.mapper.LeadAssignmentHistoryMapper;
import com.aicode.saas.module.crm.model.CustomerOwnerHistory;
import com.aicode.saas.module.crm.model.HandoverBatch;
import com.aicode.saas.module.crm.model.LeadAssignmentHistory;
import com.aicode.saas.module.system.mapper.UserAccountMapper;
import com.aicode.saas.module.system.model.UserAccount;
import com.aicode.saas.module.tenant.mapper.TenantMemberMapper;
import com.aicode.saas.module.tenant.model.TenantMember;
import com.aicode.saas.service.TenantHandoverService;
import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import com.baomidou.mybatisplus.core.conditions.update.UpdateWrapper;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.beans.factory.ObjectProvider;

import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * 租户批量交接服务测试，验证成员停用前可批量交接 CRM 负责数据并记录批次摘要。
 */
class TenantHandoverServiceTest {

    /**
     * 验证线索、客户、商机和开放任务会按旧负责人批量交接给新负责人，并记录批次结果。
     */
    @Test
    @SuppressWarnings("unchecked")
    void shouldHandoverCrmOwnedDataAndRecordBatchSummary() {
        LeadMapper leadMapper = mock(LeadMapper.class);
        CustomerMapper customerMapper = mock(CustomerMapper.class);
        OpportunityMapper opportunityMapper = mock(OpportunityMapper.class);
        FollowTaskMapper followTaskMapper = mock(FollowTaskMapper.class);
        HandoverBatchMapper handoverBatchMapper = mock(HandoverBatchMapper.class);
        LeadAssignmentHistoryMapper leadHistoryMapper = mock(LeadAssignmentHistoryMapper.class);
        CustomerOwnerHistoryMapper customerHistoryMapper = mock(CustomerOwnerHistoryMapper.class);
        AuditLogMapper auditLogMapper = mock(AuditLogMapper.class);
        TenantMemberMapper tenantMemberMapper = mock(TenantMemberMapper.class);
        UserAccountMapper userAccountMapper = mock(UserAccountMapper.class);
        when(tenantMemberMapper.selectOne(any(QueryWrapper.class))).thenReturn(
                new TenantMember(1L, 88L, 10L, "member"),
                new TenantMember(2L, 88L, 20L, "member")
        );
        when(userAccountMapper.selectById(20L)).thenReturn(new UserAccount(20L, "接收人", "to@example.com", "[REDACTED]"));
        when(leadMapper.selectCount(any(QueryWrapper.class))).thenReturn(2L);
        when(customerMapper.selectCount(any(QueryWrapper.class))).thenReturn(3L);
        when(opportunityMapper.selectCount(any(QueryWrapper.class))).thenReturn(4L);
        when(followTaskMapper.selectCount(any(QueryWrapper.class))).thenReturn(5L);
        TenantHandoverService service = new TenantHandoverService(provider(leadMapper), provider(customerMapper),
                provider(opportunityMapper), provider(followTaskMapper), provider(handoverBatchMapper),
                provider(tenantMemberMapper), provider(userAccountMapper));
        service.setLeadAssignmentHistoryMapper(leadHistoryMapper);
        service.setCustomerOwnerHistoryMapper(customerHistoryMapper);
        service.setAuditLogMapper(auditLogMapper);

        Map<String, Object> result = service.handoverMemberCrmData(88L, 99L, map(
                "fromOwnerUserId", 10L,
                "toOwnerUserId", 20L,
                "reason", "成员停用交接"
        ));

        assertEquals(2L, result.get("leadCount"));
        assertEquals(3L, result.get("customerCount"));
        assertEquals(4L, result.get("opportunityCount"));
        assertEquals(5L, result.get("taskCount"));
        ArgumentCaptor<UpdateWrapper> leadUpdateCaptor = ArgumentCaptor.forClass(UpdateWrapper.class);
        ArgumentCaptor<UpdateWrapper> customerUpdateCaptor = ArgumentCaptor.forClass(UpdateWrapper.class);
        verify(leadMapper).update(any(), leadUpdateCaptor.capture());
        verify(customerMapper).update(any(), customerUpdateCaptor.capture());
        verify(opportunityMapper).update(any(), any(UpdateWrapper.class));
        verify(followTaskMapper).update(any(), any(UpdateWrapper.class));
        assertTrue(leadUpdateCaptor.getValue().getSqlSegment().contains("tenant_id"));
        assertTrue(leadUpdateCaptor.getValue().getSqlSegment().contains("owner_user_id"));
        assertTrue(customerUpdateCaptor.getValue().getSqlSegment().contains("tenant_id"));
        assertTrue(customerUpdateCaptor.getValue().getSqlSegment().contains("owner_user_id"));
        ArgumentCaptor<HandoverBatch> batchCaptor = ArgumentCaptor.forClass(HandoverBatch.class);
        verify(handoverBatchMapper).insert(batchCaptor.capture());
        assertEquals(88L, batchCaptor.getValue().getTenantId());
        assertEquals(10L, batchCaptor.getValue().getFromOwnerUserId());
        assertEquals(20L, batchCaptor.getValue().getToOwnerUserId());
        assertEquals("成员停用交接", batchCaptor.getValue().getReason());
        ArgumentCaptor<LeadAssignmentHistory> leadHistoryCaptor = ArgumentCaptor.forClass(LeadAssignmentHistory.class);
        verify(leadHistoryMapper).insert(leadHistoryCaptor.capture());
        assertEquals(88L, leadHistoryCaptor.getValue().getTenantId());
        assertEquals(10L, leadHistoryCaptor.getValue().getFromOwnerUserId());
        assertEquals(20L, leadHistoryCaptor.getValue().getToOwnerUserId());
        assertEquals(99L, leadHistoryCaptor.getValue().getActorUserId());
        ArgumentCaptor<CustomerOwnerHistory> customerHistoryCaptor = ArgumentCaptor.forClass(CustomerOwnerHistory.class);
        verify(customerHistoryMapper).insert(customerHistoryCaptor.capture());
        assertEquals(88L, customerHistoryCaptor.getValue().getTenantId());
        assertEquals(10L, customerHistoryCaptor.getValue().getFromOwnerUserId());
        assertEquals(20L, customerHistoryCaptor.getValue().getToOwnerUserId());
        assertEquals("成员停用交接", customerHistoryCaptor.getValue().getTransferReason());
        ArgumentCaptor<AuditLog> auditCaptor = ArgumentCaptor.forClass(AuditLog.class);
        verify(auditLogMapper).insert(auditCaptor.capture());
        assertEquals("crm.handover.created", auditCaptor.getValue().getAction());
        assertEquals("handover", auditCaptor.getValue().getObjectType());
        assertEquals("high", auditCaptor.getValue().getRiskLevel());
        verify(tenantMemberMapper, times(2)).selectOne(any(QueryWrapper.class));
    }

    /**
     * 验证停用成员前可预检其名下线索、客户、开放商机和待办数量，不写入交接批次。
     */
    @Test
    @SuppressWarnings("unchecked")
    void shouldPreviewMemberHandoverBeforeDisablingMember() {
        LeadMapper leadMapper = mock(LeadMapper.class);
        CustomerMapper customerMapper = mock(CustomerMapper.class);
        OpportunityMapper opportunityMapper = mock(OpportunityMapper.class);
        FollowTaskMapper followTaskMapper = mock(FollowTaskMapper.class);
        HandoverBatchMapper handoverBatchMapper = mock(HandoverBatchMapper.class);
        TenantMemberMapper tenantMemberMapper = mock(TenantMemberMapper.class);
        when(tenantMemberMapper.selectOne(any(QueryWrapper.class))).thenReturn(new TenantMember(1L, 88L, 10L, "member"));
        when(leadMapper.selectCount(any(QueryWrapper.class))).thenReturn(2L);
        when(customerMapper.selectCount(any(QueryWrapper.class))).thenReturn(3L);
        when(opportunityMapper.selectCount(any(QueryWrapper.class))).thenReturn(4L);
        when(followTaskMapper.selectCount(any(QueryWrapper.class))).thenReturn(5L);
        TenantHandoverService service = new TenantHandoverService(provider(leadMapper), provider(customerMapper),
                provider(opportunityMapper), provider(followTaskMapper), provider(handoverBatchMapper),
                provider(tenantMemberMapper), provider(mock(UserAccountMapper.class)));

        Map<String, Object> preview = service.previewMemberHandover(88L, 10L);

        assertEquals(2L, preview.get("leadCount"));
        assertEquals(3L, preview.get("customerCount"));
        assertEquals(4L, preview.get("opportunityCount"));
        assertEquals(5L, preview.get("taskCount"));
        assertEquals(Boolean.TRUE, preview.get("handoverRequired"));
    }

    /**
     * 验证伪造交接批次编号不能跨租户或重复复核，更新失败时不返回成功结果。
     */
    @Test
    @SuppressWarnings("unchecked")
    void shouldRejectReviewingForgedHandoverBatchId() {
        HandoverBatchMapper handoverBatchMapper = mock(HandoverBatchMapper.class);
        when(handoverBatchMapper.update(any(), any(UpdateWrapper.class))).thenReturn(0);
        TenantHandoverService service = new TenantHandoverService(provider(mock(LeadMapper.class)),
                provider(mock(CustomerMapper.class)), provider(mock(OpportunityMapper.class)),
                provider(mock(FollowTaskMapper.class)), provider(handoverBatchMapper),
                provider(mock(TenantMemberMapper.class)), provider(mock(UserAccountMapper.class)));

        IllegalStateException exception = assertThrows(IllegalStateException.class,
                () -> service.confirmHandover(88L, 10L, 999L, map("remark", "伪造批次")));

        assertEquals("交接批次不存在或已复核", exception.getMessage());
        verify(handoverBatchMapper).update(any(), any(UpdateWrapper.class));
    }

    @SuppressWarnings("unchecked")
    private <T> ObjectProvider<T> provider(T value) {
        ObjectProvider<T> provider = mock(ObjectProvider.class);
        when(provider.getIfAvailable()).thenReturn(value);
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
