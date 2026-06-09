package com.aicode.saas;

import com.aicode.saas.module.audit.mapper.AuditLogMapper;
import com.aicode.saas.module.crm.mapper.FollowTaskMapper;
import com.aicode.saas.module.crm.mapper.VisitPlanMapper;
import com.aicode.saas.module.crm.mapper.VisitResultMapper;
import com.aicode.saas.module.crm.model.FollowTask;
import com.aicode.saas.module.crm.model.VisitPlan;
import com.aicode.saas.module.crm.model.VisitResult;
import com.aicode.saas.service.TenantActivitySyncService;
import com.aicode.saas.service.TenantVisitResultService;
import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.ObjectProvider;

import java.time.LocalDateTime;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * 拜访结果服务测试，验证拜访完成、客户反馈和下一步动作可沉淀为跟进任务。
 */
class TenantVisitResultServiceTest {

    /**
     * 验证填写拜访结果会写入结果表、创建后续跟进任务并记录审计。
     */
    @Test
    @SuppressWarnings("unchecked")
    void shouldCompleteVisitAndCreateNextFollowTask() throws Exception {
        VisitPlanMapper planMapper = mock(VisitPlanMapper.class);
        VisitResultMapper resultMapper = mock(VisitResultMapper.class);
        FollowTaskMapper followTaskMapper = mock(FollowTaskMapper.class);
        AuditLogMapper auditLogMapper = mock(AuditLogMapper.class);
        TenantActivitySyncService activitySyncService = mock(TenantActivitySyncService.class);
        when(planMapper.selectOne(any(QueryWrapper.class))).thenReturn(new VisitPlan(801L, 88L, 501L, 301L,
                10L, LocalDateTime.now(), "续约沟通", "checked_in", 10L));
        when(resultMapper.insert(any(VisitResult.class))).thenAnswer(invocation -> {
            setId(invocation.getArgument(0), 901L);
            return 1;
        });
        TenantVisitResultService service = new TenantVisitResultService(provider(planMapper), provider(resultMapper),
                provider(followTaskMapper), provider(auditLogMapper));
        service.setTenantActivitySyncService(activitySyncService);

        Map<String, Object> row = service.completeVisit(88L, 10L, "member", map(
                "visitPlanId", 801L, "resultSummary", "客户认可方案", "customerFeedback", "预算确认中",
                "nextAction", "三天后提交报价", "nextFollowAt", "2026-06-05T10:00:00",
                "createFollowTask", true));

        assertEquals(901L, row.get("id"));
        assertEquals("客户认可方案", row.get("resultSummary"));
        verify(resultMapper).insert(any(VisitResult.class));
        verify(followTaskMapper).insert(any(FollowTask.class));
        verify(auditLogMapper).insert(any());
        verify(activitySyncService).syncVisitResult(any(VisitResult.class));
        verify(activitySyncService).syncFollowTask(any(FollowTask.class), org.mockito.Mockito.eq(10L));
    }

    private void setId(Object target, Long value) throws Exception {
        java.lang.reflect.Field field = target.getClass().getDeclaredField("id");
        field.setAccessible(true);
        field.set(target, value);
    }

    @SuppressWarnings("unchecked")
    private <T> ObjectProvider<T> provider(T value) {
        ObjectProvider<T> provider = mock(ObjectProvider.class);
        when(provider.getIfAvailable()).thenReturn(value);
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
