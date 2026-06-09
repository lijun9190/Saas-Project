package com.aicode.saas;

import com.aicode.saas.module.crm.mapper.CrmActivityMapper;
import com.aicode.saas.module.crm.mapper.CrmActivityRelationMapper;
import com.aicode.saas.module.crm.mapper.CustomerMapper;
import com.aicode.saas.module.crm.mapper.LeadMapper;
import com.aicode.saas.module.crm.mapper.OpportunityMapper;
import com.aicode.saas.module.crm.model.CrmActivity;
import com.aicode.saas.module.crm.model.CrmActivityRelation;
import com.aicode.saas.module.crm.model.Customer;
import com.aicode.saas.service.CrmDataScopeResolver;
import com.aicode.saas.service.TenantDataScopeService;
import com.aicode.saas.service.TenantActivityService;
import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.test.util.ReflectionTestUtils;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * 租户活动服务测试，验证统一活动查询和写入始终按登录态租户、负责人数据范围和对象读取权限收敛。
 */
class TenantActivityServiceTest {

    /**
     * 验证普通成员查询今日活动时只能看到本人负责人范围内的待处理活动。
     */
    @Test
    @SuppressWarnings("unchecked")
    void shouldReturnTodayActivitiesWithinMemberOwnerScope() {
        CrmActivityMapper activityMapper = mock(CrmActivityMapper.class);
        CrmDataScopeResolver dataScopeResolver = mock(CrmDataScopeResolver.class);
        when(dataScopeResolver.readableOwnerUserIds(88L, 10L, "member", null))
                .thenReturn(Collections.singletonList(10L));
        LocalDateTime todayNoon = LocalDate.now().atTime(12, 0);
        when(activityMapper.selectList(any(QueryWrapper.class))).thenReturn(Arrays.asList(
                activity(901L, 88L, 10L, "pending", todayNoon, null),
                activity(902L, 88L, 20L, "pending", todayNoon, null),
                activity(903L, 99L, 10L, "pending", todayNoon, null)
        ));
        TenantActivityService service = service(activityMapper, mock(CrmActivityRelationMapper.class),
                dataScopeResolver, mock(CustomerMapper.class), mock(LeadMapper.class), mock(OpportunityMapper.class));

        List<Map<String, Object>> rows = service.tenantActivities(88L, 10L, "member", map("scope", "today"));

        assertEquals(1, rows.size());
        assertEquals(901L, rows.get(0).get("id"));
        ArgumentCaptor<QueryWrapper> queryCaptor = ArgumentCaptor.forClass(QueryWrapper.class);
        verify(activityMapper).selectList(queryCaptor.capture());
        String sql = queryCaptor.getValue().getSqlSegment();
        assertTrue(sql.contains("tenant_id"));
        assertTrue(sql.contains("owner_user_id"));
        assertTrue(sql.contains("activity_status"));
        assertTrue(sql.contains("due_at"));
        assertTrue(queryCaptor.getValue().getParamNameValuePairs().containsValue(88L));
        assertTrue(queryCaptor.getValue().getParamNameValuePairs().containsValue(10L));
    }

    /**
     * 验证部门主管按请求负责人筛选时，服务端会把越界负责人收敛为空结果。
     */
    @Test
    @SuppressWarnings("unchecked")
    void shouldReturnNoActivitiesWhenDepartmentManagerRequestsOwnerOutsideScope() {
        CrmActivityMapper activityMapper = mock(CrmActivityMapper.class);
        CrmDataScopeResolver dataScopeResolver = mock(CrmDataScopeResolver.class);
        when(dataScopeResolver.readableOwnerUserIds(88L, 10L, "department_manager", 30L))
                .thenReturn(Collections.emptyList());
        when(activityMapper.selectList(any(QueryWrapper.class))).thenReturn(Collections.singletonList(
                activity(901L, 88L, 30L, "pending", LocalDateTime.now().plusHours(2), null)
        ));
        TenantActivityService service = service(activityMapper, mock(CrmActivityRelationMapper.class),
                dataScopeResolver, mock(CustomerMapper.class), mock(LeadMapper.class), mock(OpportunityMapper.class));

        List<Map<String, Object>> rows = service.tenantActivities(88L, 10L, "department_manager",
                map("scope", "pending", "ownerUserId", 30L));

        assertEquals(0, rows.size());
        ArgumentCaptor<QueryWrapper> queryCaptor = ArgumentCaptor.forClass(QueryWrapper.class);
        verify(activityMapper).selectList(queryCaptor.capture());
        assertTrue(queryCaptor.getValue().getSqlSegment().contains("1 = 0"));
    }

    /**
     * 验证租户管理员查询活动时可读取当前租户全部负责人活动，但仍过滤异常 Mapper 返回的其他租户数据。
     */
    @Test
    void shouldReturnAllTenantActivitiesForTenantAdminAndFilterCrossTenantRows() {
        CrmActivityMapper activityMapper = mock(CrmActivityMapper.class);
        CrmDataScopeResolver dataScopeResolver = mock(CrmDataScopeResolver.class);
        when(dataScopeResolver.readableOwnerUserIds(88L, 10L, "tenant_admin", null)).thenReturn(null);
        when(activityMapper.selectList(any(QueryWrapper.class))).thenReturn(Arrays.asList(
                activity(901L, 88L, 10L, "completed", null, LocalDateTime.now().minusHours(1)),
                activity(902L, 88L, 20L, "completed", null, LocalDateTime.now().minusHours(2)),
                activity(903L, 99L, 20L, "completed", null, LocalDateTime.now().minusHours(3))
        ));
        TenantActivityService service = service(activityMapper, mock(CrmActivityRelationMapper.class),
                dataScopeResolver, mock(CustomerMapper.class), mock(LeadMapper.class), mock(OpportunityMapper.class));

        List<Map<String, Object>> rows = service.tenantActivities(88L, 10L, "tenant_admin",
                map("scope", "completed"));

        assertEquals(2, rows.size());
        assertEquals(901L, rows.get(0).get("id"));
        assertEquals(902L, rows.get(1).get("id"));
    }

    /**
     * 验证普通成员创建手动活动时忽略前端伪造租户和负责人，只使用服务端当前租户与本人负责人。
     */
    @Test
    @SuppressWarnings("unchecked")
    void shouldCreateManualActivityWithinCurrentTenantAndIgnoreForgedOwnerForMember() {
        CrmActivityMapper activityMapper = mock(CrmActivityMapper.class);
        CrmActivityRelationMapper relationMapper = mock(CrmActivityRelationMapper.class);
        CrmDataScopeResolver dataScopeResolver = mock(CrmDataScopeResolver.class);
        when(dataScopeResolver.readableOwnerUserIds(88L, 20L, "member", 20L))
                .thenReturn(Collections.singletonList(20L));
        doAnswer(invocation -> {
            CrmActivity insertedActivity = invocation.getArgument(0);
            ReflectionTestUtils.setField(insertedActivity, "id", 901L);
            return 1;
        }).when(activityMapper).insert(any(CrmActivity.class));
        TenantActivityService service = service(activityMapper, relationMapper,
                dataScopeResolver, mock(CustomerMapper.class), mock(LeadMapper.class), mock(OpportunityMapper.class));

        Map<String, Object> result = service.createManualActivity(88L, 20L, "member", map(
                "tenantId", 999L,
                "ownerUserId", 999L,
                "title", "跟进客户预算",
                "content", "确认下季度预算",
                "dueAt", "2026-06-10T09:00:00"
        ));

        assertEquals(901L, result.get("id"));
        assertEquals(88L, result.get("tenantId"));
        assertEquals(20L, result.get("ownerUserId"));
        ArgumentCaptor<CrmActivity> activityCaptor = ArgumentCaptor.forClass(CrmActivity.class);
        verify(activityMapper).insert(activityCaptor.capture());
        assertEquals(88L, ReflectionTestUtils.getField(activityCaptor.getValue(), "tenantId"));
        assertEquals(20L, ReflectionTestUtils.getField(activityCaptor.getValue(), "ownerUserId"));
        assertEquals("manual_note", ReflectionTestUtils.getField(activityCaptor.getValue(), "activityType"));
        assertEquals("pending", ReflectionTestUtils.getField(activityCaptor.getValue(), "activityStatus"));
        verify(relationMapper, never()).insert(any(CrmActivityRelation.class));
    }

    /**
     * 验证对象活动查询必须先通过客户读取守卫，客户不可读时不能继续读取活动关联表。
     */
    @Test
    void shouldRejectObjectActivitiesWhenCustomerIsOutsideReadableScope() {
        CrmActivityMapper activityMapper = mock(CrmActivityMapper.class);
        CrmActivityRelationMapper relationMapper = mock(CrmActivityRelationMapper.class);
        CustomerMapper customerMapper = mock(CustomerMapper.class);
        CrmDataScopeResolver dataScopeResolver = mock(CrmDataScopeResolver.class);
        when(dataScopeResolver.readableOwnerUserIds(88L, 10L, "member", null))
                .thenReturn(Collections.singletonList(10L));
        when(customerMapper.selectOne(any(QueryWrapper.class))).thenReturn(null);
        TenantActivityService service = service(activityMapper, relationMapper,
                dataScopeResolver, customerMapper, mock(LeadMapper.class), mock(OpportunityMapper.class));

        assertThrows(IllegalArgumentException.class,
                () -> service.tenantObjectActivities(88L, 10L, "member", "customer", 501L));

        verify(relationMapper, never()).selectList(any(QueryWrapper.class));
        verify(activityMapper, never()).selectList(any(QueryWrapper.class));
    }

    /**
     * 验证普通成员可读取显式协作客户的对象活动时间线，但团队级活动列表仍不能因此扩大负责人范围。
     */
    @Test
    @SuppressWarnings("unchecked")
    void shouldReturnSharedCustomerObjectActivitiesForMemberWithoutExpandingTeamList() {
        CrmActivityMapper activityMapper = mock(CrmActivityMapper.class);
        CrmActivityRelationMapper relationMapper = mock(CrmActivityRelationMapper.class);
        CustomerMapper customerMapper = mock(CustomerMapper.class);
        CrmDataScopeResolver dataScopeResolver = mock(CrmDataScopeResolver.class);
        TenantDataScopeService dataScopeService = mock(TenantDataScopeService.class);
        when(dataScopeResolver.readableOwnerUserIds(88L, 10L, "member", null))
                .thenReturn(Collections.singletonList(10L));
        when(dataScopeService.canReadObject(88L, 10L, "member", "customer", 501L, 30L))
                .thenReturn(true);
        when(customerMapper.selectOne(any(QueryWrapper.class))).thenReturn(new Customer(501L, 88L,
                "协作客户", 30L, null, "陈总"));
        when(relationMapper.selectList(any(QueryWrapper.class))).thenReturn(Collections.singletonList(
                relation(1001L, 88L, 901L, "customer", 501L)
        ));
        when(activityMapper.selectList(any(QueryWrapper.class))).thenReturn(Collections.singletonList(
                activity(901L, 88L, 30L, "completed", null, LocalDateTime.now().minusHours(1))
        ));
        TenantActivityService service = service(activityMapper, relationMapper,
                dataScopeResolver, customerMapper, mock(LeadMapper.class), mock(OpportunityMapper.class));
        service.setTenantDataScopeServiceProvider(provider(dataScopeService));

        List<Map<String, Object>> rows = service.tenantObjectActivities(88L, 10L, "member",
                "customer", 501L);
        List<Map<String, Object>> teamRows = service.tenantActivities(88L, 10L, "member",
                map("scope", "completed"));

        assertEquals(1, rows.size());
        assertEquals(901L, rows.get(0).get("id"));
        assertEquals(0, teamRows.size());
        verify(dataScopeService).canReadObject(88L, 10L, "member", "customer", 501L, 30L);
    }

    /**
     * 验证客户可读后对象活动按活动关联表读取，异常返回仍会做租户和活动 ID 二次过滤。
     */
    @Test
    @SuppressWarnings("unchecked")
    void shouldReturnCustomerObjectActivitiesAfterReadGuard() {
        CrmActivityMapper activityMapper = mock(CrmActivityMapper.class);
        CrmActivityRelationMapper relationMapper = mock(CrmActivityRelationMapper.class);
        CustomerMapper customerMapper = mock(CustomerMapper.class);
        CrmDataScopeResolver dataScopeResolver = mock(CrmDataScopeResolver.class);
        when(dataScopeResolver.readableOwnerUserIds(88L, 10L, "tenant_admin", null)).thenReturn(null);
        when(customerMapper.selectOne(any(QueryWrapper.class))).thenReturn(new Customer(501L, 88L,
                "未来科技", 20L, null, "王经理"));
        when(relationMapper.selectList(any(QueryWrapper.class))).thenReturn(Arrays.asList(
                relation(1001L, 88L, 901L, "customer", 501L),
                relation(1002L, 99L, 902L, "customer", 501L)
        ));
        when(activityMapper.selectList(any(QueryWrapper.class))).thenReturn(Arrays.asList(
                activity(901L, 88L, 20L, "completed", null, LocalDateTime.now().minusHours(1)),
                activity(902L, 99L, 20L, "completed", null, LocalDateTime.now().minusHours(1))
        ));
        TenantActivityService service = service(activityMapper, relationMapper,
                dataScopeResolver, customerMapper, mock(LeadMapper.class), mock(OpportunityMapper.class));

        List<Map<String, Object>> rows = service.tenantObjectActivities(88L, 10L, "tenant_admin",
                "customer", 501L);

        assertEquals(1, rows.size());
        assertEquals(901L, rows.get(0).get("id"));
        ArgumentCaptor<QueryWrapper> customerQueryCaptor = ArgumentCaptor.forClass(QueryWrapper.class);
        verify(customerMapper).selectOne(customerQueryCaptor.capture());
        assertTrue(customerQueryCaptor.getValue().getSqlSegment().contains("tenant_id"));
        assertTrue(customerQueryCaptor.getValue().getParamNameValuePairs().containsValue(501L));
    }

    /**
     * 验证今日行动队列按逾期、今日和未来三段输出，并过滤其他负责人和其他租户活动。
     */
    @Test
    @SuppressWarnings("unchecked")
    void shouldBuildActionQueueFromPendingActivitiesWithinOwnerScope() {
        CrmActivityMapper activityMapper = mock(CrmActivityMapper.class);
        CrmDataScopeResolver dataScopeResolver = mock(CrmDataScopeResolver.class);
        when(dataScopeResolver.readableOwnerUserIds(88L, 10L, "member", null))
                .thenReturn(Collections.singletonList(10L));
        LocalDateTime now = LocalDateTime.of(2026, 6, 9, 10, 0);
        when(activityMapper.selectList(any(QueryWrapper.class))).thenReturn(Arrays.asList(
                activity(901L, 88L, 10L, "pending", now.minusDays(1), null),
                activity(902L, 88L, 10L, "pending", now.plusHours(3), null),
                activity(903L, 88L, 10L, "pending", now.plusDays(2), null),
                activity(904L, 88L, 20L, "pending", now.plusHours(1), null),
                activity(905L, 99L, 10L, "pending", now.plusHours(1), null),
                activity(906L, 88L, 10L, "completed", now.plusHours(1), null)
        ));
        TenantActivityService service = service(activityMapper, mock(CrmActivityRelationMapper.class),
                dataScopeResolver, mock(CustomerMapper.class), mock(LeadMapper.class), mock(OpportunityMapper.class));

        Map<String, Object> queue = service.tenantActionQueue(88L, 10L, "member", now);

        assertEquals(1, ((List<?>) queue.get("overdueActions")).size());
        assertEquals(1, ((List<?>) queue.get("todayActions")).size());
        assertEquals(1, ((List<?>) queue.get("futureActions")).size());
        assertEquals(901L, ((Map<?, ?>) ((List<?>) queue.get("overdueActions")).get(0)).get("id"));
        assertEquals(902L, ((Map<?, ?>) ((List<?>) queue.get("todayActions")).get(0)).get("id"));
        assertEquals(903L, ((Map<?, ?>) ((List<?>) queue.get("futureActions")).get(0)).get("id"));
        assertEquals(3, queue.get("totalPendingCount"));
        ArgumentCaptor<QueryWrapper> queryCaptor = ArgumentCaptor.forClass(QueryWrapper.class);
        verify(activityMapper).selectList(queryCaptor.capture());
        String sql = queryCaptor.getValue().getSqlSegment();
        assertTrue(sql.contains("tenant_id"));
        assertTrue(sql.contains("owner_user_id"));
        assertTrue(sql.contains("activity_status"));
    }

    /**
     * 验证部门主管行动队列只能汇总部门范围内成员活动，异常返回的部门外和跨租户活动会被二次过滤。
     */
    @Test
    @SuppressWarnings("unchecked")
    void shouldBuildDepartmentManagerActionQueueWithinDepartmentScope() {
        CrmActivityMapper activityMapper = mock(CrmActivityMapper.class);
        CrmDataScopeResolver dataScopeResolver = mock(CrmDataScopeResolver.class);
        when(dataScopeResolver.readableOwnerUserIds(88L, 10L, "department_manager", null))
                .thenReturn(Arrays.asList(10L, 20L));
        LocalDateTime now = LocalDateTime.of(2026, 6, 9, 10, 0);
        when(activityMapper.selectList(any(QueryWrapper.class))).thenReturn(Arrays.asList(
                activity(901L, 88L, 10L, "pending", now.plusHours(1), null),
                activity(902L, 88L, 20L, "pending", now.plusDays(1), null),
                activity(903L, 88L, 30L, "pending", now.plusHours(1), null),
                activity(904L, 99L, 20L, "pending", now.plusHours(1), null)
        ));
        TenantActivityService service = service(activityMapper, mock(CrmActivityRelationMapper.class),
                dataScopeResolver, mock(CustomerMapper.class), mock(LeadMapper.class), mock(OpportunityMapper.class));

        Map<String, Object> queue = service.tenantActionQueue(88L, 10L, "department_manager", now);

        assertEquals(1, ((List<?>) queue.get("todayActions")).size());
        assertEquals(1, ((List<?>) queue.get("futureActions")).size());
        assertEquals(2, queue.get("totalPendingCount"));
        ArgumentCaptor<QueryWrapper> queryCaptor = ArgumentCaptor.forClass(QueryWrapper.class);
        verify(activityMapper).selectList(queryCaptor.capture());
        assertTrue(queryCaptor.getValue().getSqlSegment().contains("owner_user_id"));
        assertTrue(queryCaptor.getValue().getParamNameValuePairs().containsValue(10L));
        assertTrue(queryCaptor.getValue().getParamNameValuePairs().containsValue(20L));
    }

    /**
     * 验证站内日历按服务端日期区间和负责人范围读取活动，并输出日历所需字段。
     */
    @Test
    @SuppressWarnings("unchecked")
    void shouldReturnCalendarEventsWithinDateWindowAndOwnerScope() {
        CrmActivityMapper activityMapper = mock(CrmActivityMapper.class);
        CrmDataScopeResolver dataScopeResolver = mock(CrmDataScopeResolver.class);
        when(dataScopeResolver.readableOwnerUserIds(88L, 10L, "member", null))
                .thenReturn(Collections.singletonList(10L));
        LocalDateTime start = LocalDateTime.of(2026, 6, 9, 0, 0);
        LocalDateTime end = LocalDateTime.of(2026, 6, 16, 0, 0);
        when(activityMapper.selectList(any(QueryWrapper.class))).thenReturn(Arrays.asList(
                activity(901L, 88L, 10L, "pending", LocalDateTime.of(2026, 6, 10, 9, 0), null),
                activity(902L, 88L, 10L, "completed", null, LocalDateTime.of(2026, 6, 11, 15, 0)),
                activity(903L, 88L, 10L, "pending", LocalDateTime.of(2026, 6, 20, 9, 0), null),
                activity(904L, 88L, 20L, "pending", LocalDateTime.of(2026, 6, 10, 9, 0), null)
        ));
        TenantActivityService service = service(activityMapper, mock(CrmActivityRelationMapper.class),
                dataScopeResolver, mock(CustomerMapper.class), mock(LeadMapper.class), mock(OpportunityMapper.class));

        List<Map<String, Object>> events = service.tenantActivityCalendar(88L, 10L, "member",
                map("startDate", "2026-06-09", "endDate", "2026-06-16"));

        assertEquals(2, events.size());
        assertEquals(901L, events.get(0).get("id"));
        assertEquals(LocalDateTime.of(2026, 6, 10, 9, 0), events.get(0).get("startAt"));
        assertEquals("customer", events.get(0).get("primaryObjectType"));
        assertEquals(902L, events.get(1).get("id"));
        ArgumentCaptor<QueryWrapper> queryCaptor = ArgumentCaptor.forClass(QueryWrapper.class);
        verify(activityMapper).selectList(queryCaptor.capture());
        String sql = queryCaptor.getValue().getSqlSegment();
        assertTrue(sql.contains("tenant_id"));
        assertTrue(sql.contains("owner_user_id"));
        assertTrue(sql.contains("due_at"));
        assertTrue(sql.contains("occurred_at"));
    }

    /**
     * 验证租户管理员日历可读取当前租户内全部负责人活动，但仍过滤异常返回的其他租户活动。
     */
    @Test
    @SuppressWarnings("unchecked")
    void shouldReturnTenantAdminCalendarAcrossOwnersAndFilterCrossTenantRows() {
        CrmActivityMapper activityMapper = mock(CrmActivityMapper.class);
        CrmDataScopeResolver dataScopeResolver = mock(CrmDataScopeResolver.class);
        when(dataScopeResolver.readableOwnerUserIds(88L, 10L, "tenant_admin", null)).thenReturn(null);
        when(activityMapper.selectList(any(QueryWrapper.class))).thenReturn(Arrays.asList(
                activity(901L, 88L, 10L, "pending", LocalDateTime.of(2026, 6, 10, 9, 0), null),
                activity(902L, 88L, 20L, "completed", null, LocalDateTime.of(2026, 6, 11, 15, 0)),
                activity(903L, 99L, 20L, "pending", LocalDateTime.of(2026, 6, 10, 9, 0), null)
        ));
        TenantActivityService service = service(activityMapper, mock(CrmActivityRelationMapper.class),
                dataScopeResolver, mock(CustomerMapper.class), mock(LeadMapper.class), mock(OpportunityMapper.class));

        List<Map<String, Object>> events = service.tenantActivityCalendar(88L, 10L, "tenant_admin",
                map("startDate", "2026-06-09", "endDate", "2026-06-16"));

        assertEquals(2, events.size());
        assertEquals(901L, events.get(0).get("id"));
        assertEquals(902L, events.get(1).get("id"));
        ArgumentCaptor<QueryWrapper> queryCaptor = ArgumentCaptor.forClass(QueryWrapper.class);
        verify(activityMapper).selectList(queryCaptor.capture());
        assertTrue(!queryCaptor.getValue().getSqlSegment().contains("owner_user_id"));
    }

    /**
     * 验证线索对象活动查询在负责人范围外时直接拒绝，不读取活动关联表。
     */
    @Test
    void shouldRejectLeadObjectActivitiesWhenLeadOwnerIsOutsideScope() {
        CrmActivityMapper activityMapper = mock(CrmActivityMapper.class);
        CrmActivityRelationMapper relationMapper = mock(CrmActivityRelationMapper.class);
        LeadMapper leadMapper = mock(LeadMapper.class);
        CrmDataScopeResolver dataScopeResolver = mock(CrmDataScopeResolver.class);
        when(dataScopeResolver.readableOwnerUserIds(88L, 10L, "member", null))
                .thenReturn(Collections.singletonList(10L));
        when(leadMapper.selectOne(any(QueryWrapper.class))).thenReturn(null);
        TenantActivityService service = service(activityMapper, relationMapper,
                dataScopeResolver, mock(CustomerMapper.class), leadMapper, mock(OpportunityMapper.class));

        assertThrows(IllegalArgumentException.class,
                () -> service.tenantObjectActivities(88L, 10L, "member", "lead", 301L));

        verify(relationMapper, never()).selectList(any(QueryWrapper.class));
        verify(activityMapper, never()).selectList(any(QueryWrapper.class));
    }

    /**
     * 验证商机对象活动查询在对象不可读时直接拒绝，避免通过活动关联表探测商机时间线。
     */
    @Test
    void shouldRejectOpportunityObjectActivitiesWhenOpportunityIsOutsideScope() {
        CrmActivityMapper activityMapper = mock(CrmActivityMapper.class);
        CrmActivityRelationMapper relationMapper = mock(CrmActivityRelationMapper.class);
        OpportunityMapper opportunityMapper = mock(OpportunityMapper.class);
        CrmDataScopeResolver dataScopeResolver = mock(CrmDataScopeResolver.class);
        when(dataScopeResolver.readableOwnerUserIds(88L, 10L, "member", null))
                .thenReturn(Collections.singletonList(10L));
        when(opportunityMapper.selectOne(any(QueryWrapper.class))).thenReturn(null);
        TenantActivityService service = service(activityMapper, relationMapper,
                dataScopeResolver, mock(CustomerMapper.class), mock(LeadMapper.class), opportunityMapper);

        assertThrows(IllegalArgumentException.class,
                () -> service.tenantObjectActivities(88L, 10L, "member", "opportunity", 901L));

        verify(relationMapper, never()).selectList(any(QueryWrapper.class));
        verify(activityMapper, never()).selectList(any(QueryWrapper.class));
    }

    /**
     * 构造活动服务测试实例。
     */
    private TenantActivityService service(CrmActivityMapper activityMapper,
                                          CrmActivityRelationMapper relationMapper,
                                          CrmDataScopeResolver dataScopeResolver,
                                          CustomerMapper customerMapper,
                                          LeadMapper leadMapper,
                                          OpportunityMapper opportunityMapper) {
        return new TenantActivityService(provider(activityMapper), provider(relationMapper), dataScopeResolver,
                provider(customerMapper), provider(leadMapper), provider(opportunityMapper));
    }

    /**
     * 构造测试活动实体，字段通过反射填充以避免单元测试依赖具体构造器。
     */
    private CrmActivity activity(Long id, Long tenantId, Long ownerUserId, String status,
                                 LocalDateTime dueAt, LocalDateTime occurredAt) {
        CrmActivity activity = new CrmActivity();
        ReflectionTestUtils.setField(activity, "id", id);
        ReflectionTestUtils.setField(activity, "tenantId", tenantId);
        ReflectionTestUtils.setField(activity, "activityType", "follow_task");
        ReflectionTestUtils.setField(activity, "title", "跟进客户");
        ReflectionTestUtils.setField(activity, "content", "确认需求");
        ReflectionTestUtils.setField(activity, "primaryObjectType", "customer");
        ReflectionTestUtils.setField(activity, "primaryObjectId", 501L);
        ReflectionTestUtils.setField(activity, "customerId", 501L);
        ReflectionTestUtils.setField(activity, "ownerUserId", ownerUserId);
        ReflectionTestUtils.setField(activity, "actorUserId", ownerUserId);
        ReflectionTestUtils.setField(activity, "dueAt", dueAt);
        ReflectionTestUtils.setField(activity, "occurredAt", occurredAt);
        ReflectionTestUtils.setField(activity, "activityStatus", status);
        ReflectionTestUtils.setField(activity, "priority", "normal");
        ReflectionTestUtils.setField(activity, "sourceObjectType", "follow_task");
        ReflectionTestUtils.setField(activity, "sourceObjectId", id);
        ReflectionTestUtils.setField(activity, "sourceEventKey", "follow_task:" + id);
        ReflectionTestUtils.setField(activity, "createdByUserId", ownerUserId);
        ReflectionTestUtils.setField(activity, "createdAt", LocalDateTime.now().minusDays(1));
        ReflectionTestUtils.setField(activity, "updatedAt", LocalDateTime.now().minusDays(1));
        return activity;
    }

    /**
     * 构造活动关联实体，用于对象时间线测试。
     */
    private CrmActivityRelation relation(Long id, Long tenantId, Long activityId,
                                         String objectType, Long objectId) {
        CrmActivityRelation relation = new CrmActivityRelation();
        ReflectionTestUtils.setField(relation, "id", id);
        ReflectionTestUtils.setField(relation, "tenantId", tenantId);
        ReflectionTestUtils.setField(relation, "activityId", activityId);
        ReflectionTestUtils.setField(relation, "objectType", objectType);
        ReflectionTestUtils.setField(relation, "objectId", objectId);
        ReflectionTestUtils.setField(relation, "relationRole", "customer");
        ReflectionTestUtils.setField(relation, "createdAt", LocalDateTime.now().minusDays(1));
        return relation;
    }

    /**
     * 构造返回固定依赖的 Provider。
     */
    @SuppressWarnings("unchecked")
    private <T> ObjectProvider<T> provider(T value) {
        ObjectProvider<T> provider = mock(ObjectProvider.class);
        when(provider.getIfAvailable()).thenReturn(value);
        return provider;
    }

    /**
     * 构造测试用 Map，保持请求体表达简洁。
     */
    private Map<String, Object> map(Object... values) {
        Map<String, Object> data = new java.util.LinkedHashMap<>();
        for (int i = 0; i < values.length; i += 2) {
            data.put(String.valueOf(values[i]), values[i + 1]);
        }
        return data;
    }
}
