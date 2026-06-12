package com.aicode.saas;

import com.aicode.saas.module.crm.mapper.BackgroundTaskMapper;
import com.aicode.saas.service.BackgroundTaskService;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.ObjectProvider;

import java.time.LocalDateTime;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

/**
 * 统一后台任务服务测试，验证多实例认领、心跳、超时回收和有限人工重试。
 */
class BackgroundTaskServiceTest {

    /**
     * 验证数据库条件更新只有一个节点能认领同一任务。
     */
    @Test
    void shouldAllowOnlyOneClaimNode() {
        BackgroundTaskMapper mapper = mock(BackgroundTaskMapper.class);
        when(mapper.claim(org.mockito.ArgumentMatchers.eq("task-1"),
                org.mockito.ArgumentMatchers.eq("node-a"), org.mockito.ArgumentMatchers.any())).thenReturn(1);
        when(mapper.claim(org.mockito.ArgumentMatchers.eq("task-1"),
                org.mockito.ArgumentMatchers.eq("node-b"), org.mockito.ArgumentMatchers.any())).thenReturn(0);
        BackgroundTaskService service = new BackgroundTaskService(provider(mapper));

        assertTrue(service.claim("task-1", "node-a"));
        assertFalse(service.claim("task-1", "node-b"));
    }

    /**
     * 验证执行节点只能更新自己认领任务的心跳。
     */
    @Test
    void shouldProtectHeartbeatByClaimNode() {
        BackgroundTaskMapper mapper = mock(BackgroundTaskMapper.class);
        when(mapper.heartbeat(org.mockito.ArgumentMatchers.eq("task-1"),
                org.mockito.ArgumentMatchers.eq("node-a"), org.mockito.ArgumentMatchers.eq(99),
                org.mockito.ArgumentMatchers.any())).thenReturn(1);
        BackgroundTaskService service = new BackgroundTaskService(provider(mapper));

        assertTrue(service.heartbeat("task-1", "node-a", 120));
    }

    /**
     * 验证超时任务回收数量由数据库原子更新结果决定。
     */
    @Test
    void shouldRecoverTimedOutTasks() {
        BackgroundTaskMapper mapper = mock(BackgroundTaskMapper.class);
        when(mapper.recoverTimedOut(org.mockito.ArgumentMatchers.any(), org.mockito.ArgumentMatchers.any()))
                .thenReturn(3);
        BackgroundTaskService service = new BackgroundTaskService(provider(mapper));

        assertEquals(3, service.recoverTimedOut(LocalDateTime.now().minusMinutes(5)));
    }

    /**
     * 验证达到重试上限或状态不匹配时拒绝人工重跑。
     */
    @Test
    void shouldRejectRetryBeyondLimit() {
        BackgroundTaskMapper mapper = mock(BackgroundTaskMapper.class);
        when(mapper.retryFailed(org.mockito.ArgumentMatchers.eq(88L),
                org.mockito.ArgumentMatchers.eq("task-1"), org.mockito.ArgumentMatchers.any())).thenReturn(0);
        BackgroundTaskService service = new BackgroundTaskService(provider(mapper));

        assertThrows(IllegalStateException.class, () -> service.retryFailed(88L, "task-1"));
    }

    @SuppressWarnings("unchecked")
    private <T> ObjectProvider<T> provider(T value) {
        ObjectProvider<T> provider = mock(ObjectProvider.class);
        when(provider.getIfAvailable()).thenReturn(value);
        return provider;
    }
}
