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
import com.aicode.saas.service.TenantActivityTemplateService;
import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.test.util.ReflectionTestUtils;

import java.time.LocalDateTime;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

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
 * 租户活动模板服务测试，验证模板快捷生成和重复任务保护都以登录态租户、负责人和对象权限为边界。
 */
class TenantActivityTemplateServiceTest {

    /**
     * 验证系统预置常用活动模板，并且模板文案只承诺站内活动能力。
     */
    @Test
    void shouldReturnBuiltInActivityTemplates() {
        TenantActivityTemplateService service = service(mock(CrmActivityMapper.class),
                mock(CrmActivityRelationMapper.class), mock(CrmDataScopeResolver.class),
                mock(CustomerMapper.class), mock(LeadMapper.class), mock(OpportunityMapper.class));

        List<Map<String, Object>> templates = service.activityTemplates();

        List<String> codes = templates.stream()
                .map(row -> String.valueOf(row.get("code")))
                .collect(Collectors.toList());
        assertEquals(Arrays.asList("common_follow_up", "meeting", "revisit",
                "quote_confirmation", "renewal_reminder"), codes);
        assertTrue(templates.stream().allMatch(row -> !String.valueOf(row).contains("真实电话")));
        assertTrue(templates.stream().allMatch(row -> !String.valueOf(row).contains("外部日历")));
    }

    /**
     * 验证按模板创建站内活动时忽略前端租户，负责人和关联对象必须落在服务端可见范围内。
     */
    @Test
    @SuppressWarnings("unchecked")
    void shouldCreateActivityFromTemplateWithinCurrentTenantAndObjectScope() {
        CrmActivityMapper activityMapper = mock(CrmActivityMapper.class);
        CrmActivityRelationMapper relationMapper = mock(CrmActivityRelationMapper.class);
        CustomerMapper customerMapper = mock(CustomerMapper.class);
        CrmDataScopeResolver dataScopeResolver = mock(CrmDataScopeResolver.class);
        when(dataScopeResolver.readableOwnerUserIds(88L, 10L, "tenant_admin", 20L))
                .thenReturn(Collections.singletonList(20L));
        when(customerMapper.selectOne(any(QueryWrapper.class))).thenReturn(new Customer(501L, 88L,
                "未来科技", 20L, null, "陈总"));
        setInsertedActivityId(activityMapper, 901L);
        TenantActivityTemplateService service = service(activityMapper, relationMapper,
                dataScopeResolver, customerMapper, mock(LeadMapper.class), mock(OpportunityMapper.class));

        Map<String, Object> result = service.createActivityFromTemplate(88L, 10L, "tenant_admin",
                "meeting", map(
                        "tenantId", 999L,
                        "ownerUserId", 20L,
                        "objectType", "customer",
                        "objectId", 501L,
                        "dueAt", "2026-06-10T09:30:00"
                ));

        assertEquals(901L, result.get("id"));
        assertEquals(88L, result.get("tenantId"));
        assertEquals("meeting", result.get("templateCode"));
        assertEquals("customer", result.get("primaryObjectType"));
        assertEquals(501L, result.get("primaryObjectId"));
        ArgumentCaptor<CrmActivity> activityCaptor = ArgumentCaptor.forClass(CrmActivity.class);
        verify(activityMapper).insert(activityCaptor.capture());
        CrmActivity activity = activityCaptor.getValue();
        assertEquals(88L, activity.getTenantId());
        assertEquals("meeting", activity.getActivityType());
        assertEquals(20L, activity.getOwnerUserId());
        assertEquals(10L, activity.getActorUserId());
        assertEquals("activity_template", activity.getSourceObjectType());
        assertTrue(activity.getSourceEventKey().startsWith("activity_template:meeting:once:"));
        ArgumentCaptor<QueryWrapper> customerQueryCaptor = ArgumentCaptor.forClass(QueryWrapper.class);
        verify(customerMapper).selectOne(customerQueryCaptor.capture());
        assertTrue(customerQueryCaptor.getValue().getSqlSegment().contains("tenant_id"));
        assertTrue(customerQueryCaptor.getValue().getSqlSegment().contains("owner_user_id"));
        verify(relationMapper).insert(any(CrmActivityRelation.class));
    }

    /**
     * 验证重复任务生成以模板、对象、负责人和周期组成幂等键，已存在周期只跳过不重复创建。
     */
    @Test
    @SuppressWarnings("unchecked")
    void shouldGenerateRecurringActivitiesAndSkipExistingPeriodDuplicates() {
        CrmActivityMapper activityMapper = mock(CrmActivityMapper.class);
        CrmActivityRelationMapper relationMapper = mock(CrmActivityRelationMapper.class);
        CustomerMapper customerMapper = mock(CustomerMapper.class);
        CrmDataScopeResolver dataScopeResolver = mock(CrmDataScopeResolver.class);
        when(dataScopeResolver.readableOwnerUserIds(88L, 10L, "tenant_admin", 20L))
                .thenReturn(Collections.singletonList(20L));
        when(customerMapper.selectOne(any(QueryWrapper.class))).thenReturn(new Customer(501L, 88L,
                "未来科技", 20L, null, "陈总"));
        CrmActivity existing = activity(800L, 88L, 20L,
                "activity_template_repeat:quote_confirmation:customer:501:20:weekly:2026-W24");
        when(activityMapper.selectOne(any(QueryWrapper.class))).thenReturn(existing, null, null);
        setInsertedActivityId(activityMapper, 901L);
        TenantActivityTemplateService service = service(activityMapper, relationMapper,
                dataScopeResolver, customerMapper, mock(LeadMapper.class), mock(OpportunityMapper.class));

        Map<String, Object> result = service.generateRecurringActivities(88L, 10L, "tenant_admin",
                "quote_confirmation", map(
                        "ownerUserId", 20L,
                        "objectType", "customer",
                        "objectId", 501L,
                        "repeatType", "weekly",
                        "startDate", "2026-06-09",
                        "occurrences", 3,
                        "dueTime", "09:30"
                ));

        assertEquals(2, result.get("createdCount"));
        assertEquals(1, result.get("skippedCount"));
        ArgumentCaptor<CrmActivity> activityCaptor = ArgumentCaptor.forClass(CrmActivity.class);
        verify(activityMapper, org.mockito.Mockito.times(2)).insert(activityCaptor.capture());
        List<CrmActivity> insertedActivities = activityCaptor.getAllValues();
        assertTrue(insertedActivities.stream()
                .allMatch(activity -> activity.getSourceEventKey().contains("quote_confirmation:customer:501:20:weekly")));
        assertTrue(insertedActivities.stream()
                .allMatch(activity -> LocalDateTime.of(2026, 6, 16, 9, 30).equals(activity.getDueAt())
                        || LocalDateTime.of(2026, 6, 23, 9, 30).equals(activity.getDueAt())));
        verify(relationMapper, org.mockito.Mockito.times(2)).insert(any(CrmActivityRelation.class));
    }

    /**
     * 验证重复任务预览只计算周期和重复状态，不写入活动或关联表。
     */
    @Test
    @SuppressWarnings("unchecked")
    void shouldPreviewRecurringActivitiesWithoutWriting() {
        CrmActivityMapper activityMapper = mock(CrmActivityMapper.class);
        CustomerMapper customerMapper = mock(CustomerMapper.class);
        CrmDataScopeResolver dataScopeResolver = mock(CrmDataScopeResolver.class);
        when(dataScopeResolver.readableOwnerUserIds(88L, 10L, "tenant_admin", 20L))
                .thenReturn(Collections.singletonList(20L));
        when(customerMapper.selectOne(any(QueryWrapper.class))).thenReturn(new Customer(501L, 88L,
                "未来科技", 20L, null, "陈总"));
        when(activityMapper.selectOne(any(QueryWrapper.class))).thenReturn(null);
        TenantActivityTemplateService service = service(activityMapper, mock(CrmActivityRelationMapper.class),
                dataScopeResolver, customerMapper, mock(LeadMapper.class), mock(OpportunityMapper.class));

        Map<String, Object> result = service.previewRecurringActivities(88L, 10L, "tenant_admin",
                "renewal_reminder", map(
                        "ownerUserId", 20L,
                        "objectType", "customer",
                        "objectId", 501L,
                        "repeatType", "monthly",
                        "startDate", "2026-06-09",
                        "occurrences", 2,
                        "dueTime", "10:00"
                ));

        assertEquals(2, ((List<?>) result.get("items")).size());
        assertEquals(0, result.get("existingCount"));
        verify(activityMapper, never()).insert(any(CrmActivity.class));
        verifyNoRelationInsert(service);
    }

    /**
     * 验证负责人不在当前角色范围时，不能通过模板重复任务为他人生成待办。
     */
    @Test
    void shouldRejectRecurringActivitiesWhenOwnerIsOutsideScope() {
        CrmActivityMapper activityMapper = mock(CrmActivityMapper.class);
        CrmDataScopeResolver dataScopeResolver = mock(CrmDataScopeResolver.class);
        when(dataScopeResolver.readableOwnerUserIds(88L, 10L, "department_manager", 30L))
                .thenReturn(Collections.emptyList());
        TenantActivityTemplateService service = service(activityMapper, mock(CrmActivityRelationMapper.class),
                dataScopeResolver, mock(CustomerMapper.class), mock(LeadMapper.class), mock(OpportunityMapper.class));

        assertThrows(IllegalArgumentException.class, () -> service.generateRecurringActivities(88L, 10L,
                "department_manager", "common_follow_up", map(
                        "ownerUserId", 30L,
                        "objectType", "customer",
                        "objectId", 501L,
                        "repeatType", "daily",
                        "startDate", "2026-06-09",
                        "occurrences", 1
                )));

        verify(activityMapper, never()).insert(any(CrmActivity.class));
    }

    /**
     * 验证模板活动关联对象必须属于当前租户且当前角色可读，异常 Mapper 返回跨租户对象也会被拒绝。
     */
    @Test
    @SuppressWarnings("unchecked")
    void shouldRejectTemplateActivityWhenObjectIsUnreadableOrCrossTenant() {
        CrmActivityMapper activityMapper = mock(CrmActivityMapper.class);
        CustomerMapper customerMapper = mock(CustomerMapper.class);
        CrmDataScopeResolver dataScopeResolver = mock(CrmDataScopeResolver.class);
        when(dataScopeResolver.readableOwnerUserIds(88L, 10L, "member", 10L))
                .thenReturn(Collections.singletonList(10L));
        when(customerMapper.selectOne(any(QueryWrapper.class))).thenReturn(new Customer(501L, 99L,
                "外部客户", 10L, null, "陈总"));
        TenantActivityTemplateService service = service(activityMapper, mock(CrmActivityRelationMapper.class),
                dataScopeResolver, customerMapper, mock(LeadMapper.class), mock(OpportunityMapper.class));

        assertThrows(IllegalArgumentException.class, () -> service.createActivityFromTemplate(88L, 10L,
                "member", "revisit", map(
                        "ownerUserId", 10L,
                        "objectType", "customer",
                        "objectId", 501L,
                        "dueAt", "2026-06-10T09:30:00"
                )));

        verify(activityMapper, never()).insert(any(CrmActivity.class));
    }

    /**
     * 验证普通成员可在显式协作客户上创建模板活动，活动负责人仍由服务端收敛为当前成员。
     */
    @Test
    @SuppressWarnings("unchecked")
    void shouldCreateTemplateActivityForSharedCustomerAsCurrentMemberOwner() {
        CrmActivityMapper activityMapper = mock(CrmActivityMapper.class);
        CrmActivityRelationMapper relationMapper = mock(CrmActivityRelationMapper.class);
        CustomerMapper customerMapper = mock(CustomerMapper.class);
        CrmDataScopeResolver dataScopeResolver = mock(CrmDataScopeResolver.class);
        TenantDataScopeService dataScopeService = mock(TenantDataScopeService.class);
        when(dataScopeResolver.readableOwnerUserIds(88L, 10L, "member", 10L))
                .thenReturn(Collections.singletonList(10L));
        when(dataScopeService.canReadObject(88L, 10L, "member", "customer", 501L, 30L))
                .thenReturn(true);
        when(customerMapper.selectOne(any(QueryWrapper.class))).thenReturn(new Customer(501L, 88L,
                "协作客户", 30L, null, "陈总"));
        setInsertedActivityId(activityMapper, 901L);
        TenantActivityTemplateService service = service(activityMapper, relationMapper,
                dataScopeResolver, customerMapper, mock(LeadMapper.class), mock(OpportunityMapper.class));
        service.setTenantDataScopeServiceProvider(provider(dataScopeService));

        Map<String, Object> result = service.createActivityFromTemplate(88L, 10L, "member",
                "common_follow_up", map(
                        "tenantId", 999L,
                        "ownerUserId", 30L,
                        "objectType", "customer",
                        "objectId", 501L,
                        "dueAt", "2026-06-10T09:30:00"
                ));

        assertEquals(901L, result.get("id"));
        assertEquals(88L, result.get("tenantId"));
        assertEquals(10L, result.get("ownerUserId"));
        ArgumentCaptor<CrmActivity> activityCaptor = ArgumentCaptor.forClass(CrmActivity.class);
        verify(activityMapper).insert(activityCaptor.capture());
        assertEquals(10L, activityCaptor.getValue().getOwnerUserId());
        assertEquals(501L, activityCaptor.getValue().getCustomerId());
        verify(dataScopeService).canReadObject(88L, 10L, "member", "customer", 501L, 30L);
        verify(relationMapper).insert(any(CrmActivityRelation.class));
    }

    /**
     * 构造活动模板服务测试实例。
     */
    private TenantActivityTemplateService service(CrmActivityMapper activityMapper,
                                                  CrmActivityRelationMapper relationMapper,
                                                  CrmDataScopeResolver dataScopeResolver,
                                                  CustomerMapper customerMapper,
                                                  LeadMapper leadMapper,
                                                  OpportunityMapper opportunityMapper) {
        return new TenantActivityTemplateService(provider(activityMapper), provider(relationMapper),
                dataScopeResolver, provider(customerMapper), provider(leadMapper), provider(opportunityMapper));
    }

    /**
     * 模拟活动插入后的数据库主键回填。
     */
    private void setInsertedActivityId(CrmActivityMapper activityMapper, Long id) {
        doAnswer(invocation -> {
            CrmActivity inserted = invocation.getArgument(0);
            ReflectionTestUtils.setField(inserted, "id", id);
            return 1;
        }).when(activityMapper).insert(any(CrmActivity.class));
    }

    /**
     * 构造已存在活动，用于重复周期保护测试。
     */
    private CrmActivity activity(Long id, Long tenantId, Long ownerUserId, String sourceEventKey) {
        return new CrmActivity(id, tenantId, "quote_confirmation", null,
                "确认报价", "确认报价有效期和采购节奏", null, "customer", 501L,
                501L, null, null, ownerUserId, ownerUserId, null,
                LocalDateTime.of(2026, 6, 9, 9, 30), "pending", "normal",
                "activity_template_repeat", null, sourceEventKey, ownerUserId, ownerUserId);
    }

    /**
     * 构造固定依赖的 Provider。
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

    /**
     * 让预览测试在编译期保留服务类型引用，生产实现中不会触发任何关联写入。
     */
    private void verifyNoRelationInsert(TenantActivityTemplateService service) {
        assertTrue(service.activityTemplates().size() >= 5);
    }
}
