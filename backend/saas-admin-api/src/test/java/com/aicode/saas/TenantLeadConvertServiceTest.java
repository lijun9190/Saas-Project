package com.aicode.saas;

import com.aicode.saas.module.audit.mapper.AuditLogMapper;
import com.aicode.saas.module.audit.model.AuditLog;
import com.aicode.saas.module.crm.mapper.CustomerMapper;
import com.aicode.saas.module.crm.mapper.FollowTaskMapper;
import com.aicode.saas.module.crm.mapper.LeadMapper;
import com.aicode.saas.module.crm.model.Customer;
import com.aicode.saas.module.crm.model.FollowTask;
import com.aicode.saas.module.crm.model.Lead;
import com.aicode.saas.service.TenantLeadConvertService;
import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.test.util.ReflectionTestUtils;

import java.time.LocalDateTime;
import java.util.Arrays;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * 租户线索转客户服务测试，验证转化流程从旧控制台门面迁入独立领域服务。
 */
class TenantLeadConvertServiceTest {

    /**
     * 验证线索转客户只使用服务端租户边界，转化后关闭当前线索仍未完成的待办并写入审计。
     */
    @Test
    @SuppressWarnings("unchecked")
    void shouldConvertTenantLeadWithinCurrentTenantAndClosePendingLeadTasks() {
        LeadMapper leadMapper = mock(LeadMapper.class);
        CustomerMapper customerMapper = mock(CustomerMapper.class);
        FollowTaskMapper followTaskMapper = mock(FollowTaskMapper.class);
        AuditLogMapper auditLogMapper = mock(AuditLogMapper.class);
        Lead lead = new Lead(301L, 88L, "未来科技", "官网", 20L);
        lead.updateCampaignNurture(501L, "春季投放", "qualified", 88,
                null, LocalDateTime.parse("2026-06-10T10:00:00"), null);
        when(leadMapper.selectOne(any(QueryWrapper.class))).thenReturn(lead);
        doAnswer(invocation -> {
            Customer customer = invocation.getArgument(0);
            ReflectionTestUtils.setField(customer, "id", 501L);
            return 1;
        }).when(customerMapper).insert(any(Customer.class));
        FollowTask pendingTask = new FollowTask(801L, 88L, 20L, "lead", 301L,
                "跟进线索：未来科技", "线索分配后自动生成首次跟进任务", LocalDateTime.now().plusDays(1));
        FollowTask completedTask = new FollowTask(802L, 88L, 20L, "lead", 301L,
                "历史线索任务", "已经完成的任务不应被关闭", LocalDateTime.now().minusDays(1));
        completedTask.complete(LocalDateTime.now().minusHours(1));
        FollowTask foreignTenantTask = new FollowTask(803L, 99L, 20L, "lead", 301L,
                "其他租户任务", "防御异常 Mapper 返回", LocalDateTime.now().plusDays(1));
        when(followTaskMapper.selectList(any(QueryWrapper.class))).thenReturn(Arrays.asList(
                pendingTask, completedTask, foreignTenantTask
        ));
        TenantLeadConvertService service = new TenantLeadConvertService(provider(leadMapper),
                provider(customerMapper), provider(auditLogMapper), missingProvider());
        service.setFollowTaskMapper(followTaskMapper);

        Map<String, Object> result = service.convertTenantLead(88L, 10L, 301L, map("tenantId", 999L));

        assertEquals(501L, result.get("customerId"));
        assertEquals("converted", result.get("status"));
        assertEquals(10L, result.get("actorUserId"));
        assertEquals(301L, result.get("sourceLeadId"));
        assertEquals("官网", result.get("sourceLeadSource"));
        assertEquals(501L, result.get("sourceLeadCampaignId"));
        assertEquals("春季投放", result.get("sourceLeadCampaign"));
        assertEquals("qualified", result.get("sourceLeadNurtureStage"));
        assertEquals(88, result.get("sourceLeadScore"));
        ArgumentCaptor<QueryWrapper> leadUpdateCaptor = ArgumentCaptor.forClass(QueryWrapper.class);
        verify(leadMapper).update(any(Lead.class), leadUpdateCaptor.capture());
        assertTrue(leadUpdateCaptor.getValue().getSqlSegment().contains("tenant_id"));
        assertTrue(leadUpdateCaptor.getValue().getParamNameValuePairs().containsValue(88L));
        ArgumentCaptor<FollowTask> taskCaptor = ArgumentCaptor.forClass(FollowTask.class);
        ArgumentCaptor<QueryWrapper> taskUpdateCaptor = ArgumentCaptor.forClass(QueryWrapper.class);
        verify(followTaskMapper).update(taskCaptor.capture(), taskUpdateCaptor.capture());
        assertEquals(801L, taskCaptor.getValue().getId());
        assertEquals("closed", taskCaptor.getValue().getStatus());
        assertTrue(taskUpdateCaptor.getValue().getSqlSegment().contains("tenant_id"));
        assertTrue(taskUpdateCaptor.getValue().getParamNameValuePairs().containsValue(88L));
        verify(followTaskMapper, never()).updateById(any(FollowTask.class));
        ArgumentCaptor<AuditLog> auditCaptor = ArgumentCaptor.forClass(AuditLog.class);
        verify(auditLogMapper).insert(auditCaptor.capture());
        assertEquals("follow_task.closed", auditCaptor.getValue().getAction());
        assertTrue(auditCaptor.getValue().getDetail().contains("301"));
    }

    /**
     * 验证线索转客户显式传入下次跟进时间时，会在新客户上创建承接任务避免销售动作断档。
     */
    @Test
    @SuppressWarnings("unchecked")
    void shouldCreateCustomerFollowTaskAfterConvertingLeadWhenNextFollowAtProvided() {
        LeadMapper leadMapper = mock(LeadMapper.class);
        CustomerMapper customerMapper = mock(CustomerMapper.class);
        FollowTaskMapper followTaskMapper = mock(FollowTaskMapper.class);
        AuditLogMapper auditLogMapper = mock(AuditLogMapper.class);
        Lead lead = new Lead(301L, 88L, "未来科技", "官网", 20L);
        when(leadMapper.selectOne(any(QueryWrapper.class))).thenReturn(lead);
        doAnswer(invocation -> {
            Customer customer = invocation.getArgument(0);
            ReflectionTestUtils.setField(customer, "id", 501L);
            return 1;
        }).when(customerMapper).insert(any(Customer.class));
        when(followTaskMapper.selectList(any(QueryWrapper.class))).thenReturn(Arrays.asList());
        TenantLeadConvertService service = new TenantLeadConvertService(provider(leadMapper),
                provider(customerMapper), provider(auditLogMapper), missingProvider());
        service.setFollowTaskMapper(followTaskMapper);
        LocalDateTime nextFollowAt = LocalDateTime.now().plusDays(2);

        service.convertTenantLead(88L, 10L, 301L, map(
                "tenantId", 999L,
                "ownerUserId", 999L,
                "sourceType", "manual",
                "sourceId", 999L,
                "nextFollowAt", nextFollowAt.toString()
        ));

        ArgumentCaptor<FollowTask> taskCaptor = ArgumentCaptor.forClass(FollowTask.class);
        verify(followTaskMapper).insert(taskCaptor.capture());
        FollowTask task = taskCaptor.getValue();
        assertEquals(88L, task.getTenantId());
        assertEquals(20L, task.getOwnerUserId());
        assertEquals("customer", task.getSourceType());
        assertEquals(501L, task.getSourceId());
        assertEquals(nextFollowAt, task.getDueAt());
        ArgumentCaptor<AuditLog> auditCaptor = ArgumentCaptor.forClass(AuditLog.class);
        verify(auditLogMapper).insert(auditCaptor.capture());
        assertEquals("follow_task.created", auditCaptor.getValue().getAction());
        assertTrue(auditCaptor.getValue().getDetail().contains("501"));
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
