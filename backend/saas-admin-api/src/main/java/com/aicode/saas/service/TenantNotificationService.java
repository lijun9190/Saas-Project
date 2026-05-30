package com.aicode.saas.service;

import com.aicode.saas.module.notification.mapper.NotificationMapper;
import com.aicode.saas.module.notification.model.Notification;
import com.aicode.saas.module.crm.mapper.FollowTaskMapper;
import com.aicode.saas.module.crm.model.FollowTask;
import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.stereotype.Service;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * 租户站内通知服务，负责通知创建、当前用户通知查询和已读状态流转。
 */
@Service
public class TenantNotificationService {
    private final ObjectProvider<NotificationMapper> notificationMapperProvider;
    private FollowTaskMapper followTaskMapper;

    /**
     * 注入通知 Mapper，通知读写必须通过服务端租户和接收人上下文限定范围。
     */
    public TenantNotificationService(ObjectProvider<NotificationMapper> notificationMapperProvider) {
        this.notificationMapperProvider = notificationMapperProvider;
    }

    /**
     * 注入跟进任务 Mapper，用于从待办任务中生成临近到期和逾期通知。
     */
    @Autowired(required = false)
    public void setFollowTaskMapper(FollowTaskMapper followTaskMapper) {
        this.followTaskMapper = followTaskMapper;
    }

    /**
     * 创建租户站内通知，租户和接收人只接受服务端调用方传入的可信上下文。
     */
    public Map<String, Object> createTenantNotification(Long tenantId, Long recipientUserId,
                                                        Map<String, Object> body) {
        if (body == null) {
            throw new IllegalArgumentException("通知内容不能为空");
        }
        String notificationType = stringValue(body.get("notificationType"), "通知类型不能为空");
        String title = stringValue(body.get("title"), "通知标题不能为空");
        String content = optionalString(body.get("content"));
        String sourceType = optionalString(body.get("sourceType"));
        Long sourceId = optionalLongValue(body.get("sourceId"));
        Notification notification = new Notification(null, tenantId, recipientUserId, notificationType,
                title, content, sourceType, sourceId);
        requireNotificationMapper().insert(notification);
        return notificationRow(notification);
    }

    /**
     * 查询当前用户通知列表，读取条件强制包含当前租户和当前接收人。
     */
    public Map<String, Object> currentUserNotifications(Long tenantId, Long currentUserId, String readStatus) {
        NotificationMapper mapper = requireNotificationMapper();
        String normalizedStatus = normalizeReadStatus(readStatus);
        QueryWrapper<Notification> query = currentUserNotificationQuery(tenantId, currentUserId);
        if (normalizedStatus != null) {
            query.eq("read_status", normalizedStatus);
        }
        query.orderByDesc("created_at");
        List<Notification> notifications = mapper.selectList(query);
        List<Map<String, Object>> rows = new ArrayList<>();
        if (notifications != null) {
            for (Notification notification : notifications) {
                rows.add(notificationRow(notification));
            }
        }
        Long unreadCount = mapper.selectCount(currentUserNotificationQuery(tenantId, currentUserId)
                .eq("read_status", "unread"));
        return row(
                "records", rows,
                "unreadCount", unreadCount == null ? 0L : unreadCount
        );
    }

    /**
     * 标记当前用户通知为已读，更新条件同时绑定租户、接收人和通知编号。
     */
    public Map<String, Object> markCurrentUserNotificationRead(Long tenantId, Long currentUserId,
                                                               Long notificationId) {
        NotificationMapper mapper = requireNotificationMapper();
        Notification notification = mapper.selectOne(currentUserNotificationQuery(tenantId, currentUserId)
                .eq("id", notificationId));
        if (notification == null) {
            throw new IllegalArgumentException("通知不存在或不属于当前用户");
        }
        if (!"read".equals(notification.getReadStatus())) {
            notification.markRead(LocalDateTime.now());
            mapper.update(notification, currentUserNotificationQuery(tenantId, currentUserId)
                    .eq("id", notificationId));
        }
        return notificationRow(notification);
    }

    /**
     * 为当前租户待办任务生成临近到期和逾期通知，同一任务同一类型只创建一次。
     */
    public Map<String, Object> generateFollowTaskDueNotifications(Long tenantId, int dueSoonHours) {
        List<FollowTask> tasks = requireFollowTaskMapper().selectList(new QueryWrapper<FollowTask>()
                .eq("tenant_id", tenantId)
                .eq("status", "pending")
                .le("due_at", LocalDateTime.now().plusHours(Math.max(dueSoonHours, 1)))
                .orderByAsc("due_at"));
        int createdCount = 0;
        int skippedCount = 0;
        if (tasks != null) {
            for (FollowTask task : tasks) {
                String notificationType = followTaskDueNotificationType(task);
                if (notificationType == null) {
                    continue;
                }
                if (hasExistingSourceNotification(tenantId, task.getOwnerUserId(), notificationType,
                        "follow_task", task.getId())) {
                    skippedCount++;
                    continue;
                }
                requireNotificationMapper().insert(new Notification(null, tenantId, task.getOwnerUserId(),
                        notificationType, followTaskDueNotificationTitle(notificationType),
                        followTaskDueNotificationContent(task, notificationType), "follow_task", task.getId()));
                createdCount++;
            }
        }
        return row(
                "createdCount", createdCount,
                "skippedCount", skippedCount
        );
    }

    /**
     * 根据任务截止时间判定提醒类型，已由查询限定为 pending，这里只区分逾期和临近到期。
     */
    private String followTaskDueNotificationType(FollowTask task) {
        if (task.getDueAt() == null || !"pending".equals(task.getStatus())) {
            return null;
        }
        return task.getDueAt().isBefore(LocalDateTime.now()) ? "task_overdue" : "task_due_soon";
    }

    /**
     * 生成任务提醒标题，保持通知中心可快速区分逾期和临近到期。
     */
    private String followTaskDueNotificationTitle(String notificationType) {
        return "task_overdue".equals(notificationType) ? "跟进任务已逾期" : "跟进任务即将到期";
    }

    /**
     * 生成任务提醒内容，包含任务标题但不拼接敏感客户信息以外的额外数据。
     */
    private String followTaskDueNotificationContent(FollowTask task, String notificationType) {
        String prefix = "task_overdue".equals(notificationType) ? "逾期任务：" : "即将到期任务：";
        return prefix + task.getTitle();
    }

    /**
     * 判断同一来源对象是否已有同类型通知，避免调度重复执行产生重复提醒。
     */
    private boolean hasExistingSourceNotification(Long tenantId, Long recipientUserId, String notificationType,
                                                  String sourceType, Long sourceId) {
        Long count = requireNotificationMapper().selectCount(currentUserNotificationQuery(tenantId, recipientUserId)
                .eq("notification_type", notificationType)
                .eq("source_type", sourceType)
                .eq("source_id", sourceId));
        return count != null && count > 0;
    }

    /**
     * 构造当前用户通知查询条件，所有通知读写都必须叠加租户和接收人边界。
     */
    private QueryWrapper<Notification> currentUserNotificationQuery(Long tenantId, Long currentUserId) {
        return new QueryWrapper<Notification>()
                .eq("tenant_id", tenantId)
                .eq("recipient_user_id", currentUserId);
    }

    /**
     * 将通知实体转换为接口返回字段，保留来源对象用于通知中心后续跳转。
     */
    private Map<String, Object> notificationRow(Notification notification) {
        return row(
                "id", notification.getId(),
                "tenantId", notification.getTenantId(),
                "recipientUserId", notification.getRecipientUserId(),
                "notificationType", notification.getNotificationType(),
                "title", notification.getTitle(),
                "content", notification.getContent(),
                "readStatus", notification.getReadStatus(),
                "sourceType", notification.getSourceType(),
                "sourceId", notification.getSourceId(),
                "readAt", notification.getReadAt(),
                "createdAt", notification.getCreatedAt()
        );
    }

    /**
     * 获取通知 Mapper，通知能力必须真实落库，缺失时提前暴露配置问题。
     */
    private NotificationMapper requireNotificationMapper() {
        NotificationMapper mapper = notificationMapperProvider == null ? null : notificationMapperProvider.getIfAvailable();
        if (mapper == null) {
            throw new IllegalStateException("通知组件不可用");
        }
        return mapper;
    }

    /**
     * 获取跟进任务 Mapper，任务提醒生成必须真实读取当前租户任务表。
     */
    private FollowTaskMapper requireFollowTaskMapper() {
        if (followTaskMapper == null) {
            throw new IllegalStateException("跟进任务组件不可用");
        }
        return followTaskMapper;
    }

    /**
     * 规范化通知已读状态筛选，空值表示查询全部通知。
     */
    private String normalizeReadStatus(Object value) {
        String status = optionalString(value);
        if (status == null) {
            return null;
        }
        if ("unread".equals(status) || "read".equals(status)) {
            return status;
        }
        throw new IllegalArgumentException("通知状态只能是 unread 或 read");
    }

    /**
     * 读取必填文本参数并清理空白，避免无效通知污染通知中心。
     */
    private String stringValue(Object value, String message) {
        String text = optionalString(value);
        if (text == null) {
            throw new IllegalArgumentException(message);
        }
        return text;
    }

    /**
     * 读取可选文本参数，空白值统一转换为 null。
     */
    private String optionalString(Object value) {
        if (value == null || String.valueOf(value).trim().isEmpty()) {
            return null;
        }
        return String.valueOf(value).trim();
    }

    /**
     * 读取可选数字参数，来源对象不存在时允许为空。
     */
    private Long optionalLongValue(Object value) {
        if (value == null || String.valueOf(value).trim().isEmpty()) {
            return null;
        }
        try {
            return Long.valueOf(String.valueOf(value).trim());
        } catch (NumberFormatException ex) {
            throw new IllegalArgumentException("来源对象编号格式无效");
        }
    }

    /**
     * 按顺序构造接口返回行，保持通知接口字段顺序稳定。
     */
    private Map<String, Object> row(Object... values) {
        Map<String, Object> data = new LinkedHashMap<>();
        for (int i = 0; i < values.length; i += 2) {
            data.put(String.valueOf(values[i]), values[i + 1]);
        }
        return data;
    }
}
