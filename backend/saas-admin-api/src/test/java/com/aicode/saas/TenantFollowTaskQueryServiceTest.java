package com.aicode.saas;

import com.aicode.saas.module.crm.mapper.FollowTaskMapper;
import com.aicode.saas.module.crm.model.FollowTask;
import com.aicode.saas.service.TenantFollowTaskQueryService;
import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.ObjectProvider;

import java.time.LocalDateTime;
import java.util.Arrays;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * 租户跟进任务查询服务测试，验证任务列表读取从旧控制台门面拆入独立跟进任务领域服务。
 */
class TenantFollowTaskQueryServiceTest {

    /**
     * 验证普通成员查询跟进任务时会固定当前负责人范围，并按服务端优先级返回待办顺序。
     */
    @Test
    @SuppressWarnings("unchecked")
    void shouldReturnFollowTasksWithinMemberScopeAndSortByPriority() {
        FollowTaskMapper followTaskMapper = mock(FollowTaskMapper.class);
        ObjectProvider<FollowTaskMapper> followTaskMapperProvider = mock(ObjectProvider.class);
        when(followTaskMapperProvider.getIfAvailable()).thenReturn(followTaskMapper);
        FollowTask normalTask = new FollowTask(801L, 88L, 10L, "manual", null,
                "整理客户资料", "普通任务", LocalDateTime.now().plusDays(2));
        FollowTask highScoreTask = new FollowTask(802L, 88L, 10L, "customer", 901L,
                "跟进重点客户", "客户评分 92，重点客户", LocalDateTime.now().plusDays(1));
        FollowTask overdueTask = new FollowTask(803L, 88L, 10L, "manual", null,
                "补跟进逾期客户", "逾期任务", LocalDateTime.now().minusDays(1));
        when(followTaskMapper.selectList(any(QueryWrapper.class)))
                .thenReturn(Arrays.asList(normalTask, highScoreTask, overdueTask));
        TenantFollowTaskQueryService service = new TenantFollowTaskQueryService(followTaskMapperProvider,
                missingProvider());

        List<Map<String, Object>> rows = service.tenantFollowTasks(88L, 10L, "member", "pending", 20L);

        QueryWrapper<FollowTask> query = (QueryWrapper<FollowTask>) org.mockito.Mockito.mockingDetails(followTaskMapper)
                .getInvocations().stream().filter(invocation -> "selectList".equals(invocation.getMethod().getName()))
                .findFirst().orElseThrow(AssertionError::new).getArgument(0);
        String sql = query.getSqlSegment();
        assertTrue(sql.contains("tenant_id"));
        assertTrue(sql.contains("status"));
        assertTrue(sql.contains("owner_user_id"));
        assertEquals(803L, rows.get(0).get("id"));
        assertEquals("urgent", rows.get(0).get("priorityLevel"));
        assertEquals("最高", rows.get(0).get("priorityName"));
        assertEquals(802L, rows.get(1).get("id"));
        assertEquals("high", rows.get(1).get("priorityLevel"));
        assertEquals(801L, rows.get(2).get("id"));
        verify(followTaskMapper).selectList(any(QueryWrapper.class));
    }

    /**
     * 构造缺省 Provider，单元测试只注入当前行为需要的 Mapper。
     */
    private <T> ObjectProvider<T> missingProvider() {
        ObjectProvider<T> provider = mock(ObjectProvider.class);
        when(provider.getIfAvailable()).thenReturn(null);
        return provider;
    }
}
