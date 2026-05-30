package com.aicode.saas;

import com.aicode.saas.module.notification.mapper.NotificationMapper;
import com.aicode.saas.module.notification.model.Notification;
import com.aicode.saas.module.crm.mapper.FollowTaskMapper;
import com.aicode.saas.module.crm.model.FollowTask;
import com.aicode.saas.service.TenantNotificationService;
import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.beans.factory.ObjectProvider;

import java.time.LocalDateTime;
import java.util.Arrays;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * 租户站内通知服务测试，验证通知创建、当前用户查询和标记已读都受租户与接收人边界约束。
 */
class TenantNotificationServiceTest {

    /**
     * 验证创建站内通知时只使用服务端租户和接收人，不信任前端传入的租户字段。
     */
    @Test
    void shouldCreateTenantNotificationWithServerTenantAndRecipient() {
        NotificationMapper notificationMapper = mock(NotificationMapper.class);
        TenantNotificationService service = new TenantNotificationService(provider(notificationMapper));

        Map<String, Object> result = service.createTenantNotification(88L, 20L, map(
                "tenantId", 999L,
                "notificationType", "task_due_soon",
                "title", "任务即将到期",
                "content", "请及时跟进客户",
                "sourceType", "follow_task",
                "sourceId", 801L
        ));

        assertEquals(88L, result.get("tenantId"));
        assertEquals(20L, result.get("recipientUserId"));
        assertEquals("task_due_soon", result.get("notificationType"));
        assertEquals("unread", result.get("readStatus"));
        ArgumentCaptor<Notification> notificationCaptor = ArgumentCaptor.forClass(Notification.class);
        verify(notificationMapper).insert(notificationCaptor.capture());
        Notification notification = notificationCaptor.getValue();
        assertEquals(88L, notification.getTenantId());
        assertEquals(20L, notification.getRecipientUserId());
        assertEquals("unread", notification.getReadStatus());
        assertEquals("follow_task", notification.getSourceType());
        assertEquals(801L, notification.getSourceId());
    }

    /**
     * 验证查询通知列表时强制限定当前租户和当前用户，并返回未读数量。
     */
    @Test
    @SuppressWarnings("unchecked")
    void shouldListCurrentUserNotificationsWithinTenantAndUnreadCount() {
        NotificationMapper notificationMapper = mock(NotificationMapper.class);
        Notification unread = new Notification(101L, 88L, 20L, "lead_assigned",
                "新线索分配", "你有新的线索", "lead", 301L);
        Notification read = new Notification(102L, 88L, 20L, "task_overdue",
                "任务逾期", "任务已逾期", "follow_task", 801L);
        read.markRead(LocalDateTime.parse("2026-06-01T10:00:00"));
        when(notificationMapper.selectList(any(QueryWrapper.class))).thenReturn(Arrays.asList(unread, read));
        when(notificationMapper.selectCount(any(QueryWrapper.class))).thenReturn(1L);
        TenantNotificationService service = new TenantNotificationService(provider(notificationMapper));

        Map<String, Object> result = service.currentUserNotifications(88L, 20L, "unread");

        assertEquals(1L, result.get("unreadCount"));
        List<Map<String, Object>> records = (List<Map<String, Object>>) result.get("records");
        assertEquals(2, records.size());
        assertEquals(101L, records.get(0).get("id"));
        assertEquals("unread", records.get(0).get("readStatus"));
        ArgumentCaptor<QueryWrapper> queryCaptor = ArgumentCaptor.forClass(QueryWrapper.class);
        verify(notificationMapper).selectList(queryCaptor.capture());
        assertTenantRecipientScoped(queryCaptor.getValue(), 88L, 20L);
        assertTrue(queryCaptor.getValue().getParamNameValuePairs().containsValue("unread"));
    }

    /**
     * 验证标记已读只会更新当前租户当前用户的通知，并记录已读时间。
     */
    @Test
    @SuppressWarnings("unchecked")
    void shouldMarkCurrentUserNotificationReadWithTenantRecipientCondition() {
        NotificationMapper notificationMapper = mock(NotificationMapper.class);
        Notification notification = new Notification(101L, 88L, 20L, "lead_assigned",
                "新线索分配", "你有新的线索", "lead", 301L);
        when(notificationMapper.selectOne(any(QueryWrapper.class))).thenReturn(notification);
        TenantNotificationService service = new TenantNotificationService(provider(notificationMapper));

        Map<String, Object> result = service.markCurrentUserNotificationRead(88L, 20L, 101L);

        assertEquals("read", result.get("readStatus"));
        assertNotNull(result.get("readAt"));
        ArgumentCaptor<QueryWrapper> readQueryCaptor = ArgumentCaptor.forClass(QueryWrapper.class);
        verify(notificationMapper).selectOne(readQueryCaptor.capture());
        assertTenantRecipientScoped(readQueryCaptor.getValue(), 88L, 20L);
        ArgumentCaptor<Notification> notificationCaptor = ArgumentCaptor.forClass(Notification.class);
        ArgumentCaptor<QueryWrapper> updateQueryCaptor = ArgumentCaptor.forClass(QueryWrapper.class);
        verify(notificationMapper).update(notificationCaptor.capture(), updateQueryCaptor.capture());
        assertEquals("read", notificationCaptor.getValue().getReadStatus());
        assertTenantRecipientScoped(updateQueryCaptor.getValue(), 88L, 20L);
        assertTrue(updateQueryCaptor.getValue().getParamNameValuePairs().containsValue(101L));
    }

    /**
     * 验证临近到期和逾期的待办任务会生成一次站内通知，已完成和已关闭任务不会生成。
     */
    @Test
    @SuppressWarnings("unchecked")
    void shouldGenerateDueSoonAndOverdueFollowTaskNotificationsOnce() {
        NotificationMapper notificationMapper = mock(NotificationMapper.class);
        FollowTaskMapper followTaskMapper = mock(FollowTaskMapper.class);
        FollowTask dueSoonTask = new FollowTask(801L, 88L, 20L, "customer", 501L,
                "联系重点客户", "确认续费", LocalDateTime.now().plusHours(2));
        FollowTask overdueTask = new FollowTask(802L, 88L, 21L, "lead", 301L,
                "跟进新线索", "电话沟通", LocalDateTime.now().minusDays(1));
        FollowTask completedTask = new FollowTask(803L, 88L, 22L, "manual", null,
                "已完成任务", "无需提醒", LocalDateTime.now().minusDays(1));
        completedTask.complete(LocalDateTime.now().minusHours(1));
        FollowTask closedTask = new FollowTask(804L, 88L, 23L, "manual", null,
                "已关闭任务", "无需提醒", LocalDateTime.now().minusDays(1));
        closedTask.close(LocalDateTime.now().minusHours(1));
        when(followTaskMapper.selectList(any(QueryWrapper.class))).thenReturn(Arrays.asList(
                dueSoonTask,
                overdueTask,
                completedTask,
                closedTask
        ));
        when(notificationMapper.selectCount(any(QueryWrapper.class))).thenReturn(0L);
        TenantNotificationService service = new TenantNotificationService(provider(notificationMapper));
        service.setFollowTaskMapper(followTaskMapper);

        Map<String, Object> result = service.generateFollowTaskDueNotifications(88L, 24);

        assertEquals(2, result.get("createdCount"));
        assertEquals(0, result.get("skippedCount"));
        ArgumentCaptor<Notification> notificationCaptor = ArgumentCaptor.forClass(Notification.class);
        verify(notificationMapper, org.mockito.Mockito.times(2)).insert(notificationCaptor.capture());
        List<Notification> notifications = notificationCaptor.getAllValues();
        assertEquals("task_due_soon", notifications.get(0).getNotificationType());
        assertEquals(20L, notifications.get(0).getRecipientUserId());
        assertEquals("follow_task", notifications.get(0).getSourceType());
        assertEquals(801L, notifications.get(0).getSourceId());
        assertEquals("task_overdue", notifications.get(1).getNotificationType());
        assertEquals(21L, notifications.get(1).getRecipientUserId());
        assertEquals(802L, notifications.get(1).getSourceId());
    }

    /**
     * 验证同一任务同一提醒类型已有通知时跳过创建，避免调度重复执行污染通知中心。
     */
    @Test
    void shouldSkipDuplicatedFollowTaskDueNotification() {
        NotificationMapper notificationMapper = mock(NotificationMapper.class);
        FollowTaskMapper followTaskMapper = mock(FollowTaskMapper.class);
        FollowTask dueSoonTask = new FollowTask(801L, 88L, 20L, "customer", 501L,
                "联系重点客户", "确认续费", LocalDateTime.now().plusHours(2));
        when(followTaskMapper.selectList(any(QueryWrapper.class))).thenReturn(Arrays.asList(dueSoonTask));
        when(notificationMapper.selectCount(any(QueryWrapper.class))).thenReturn(1L);
        TenantNotificationService service = new TenantNotificationService(provider(notificationMapper));
        service.setFollowTaskMapper(followTaskMapper);

        Map<String, Object> result = service.generateFollowTaskDueNotifications(88L, 24);

        assertEquals(0, result.get("createdCount"));
        assertEquals(1, result.get("skippedCount"));
        verify(notificationMapper, never()).insert(any(Notification.class));
    }

    /**
     * 断言查询或更新条件包含 tenant_id 和 recipient_user_id，确保通知不会跨租户或跨用户读取。
     */
    private void assertTenantRecipientScoped(QueryWrapper<?> wrapper, Long tenantId, Long recipientUserId) {
        assertTrue(wrapper.getSqlSegment().contains("tenant_id"));
        assertTrue(wrapper.getSqlSegment().contains("recipient_user_id"));
        assertTrue(wrapper.getParamNameValuePairs().containsValue(tenantId));
        assertTrue(wrapper.getParamNameValuePairs().containsValue(recipientUserId));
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
