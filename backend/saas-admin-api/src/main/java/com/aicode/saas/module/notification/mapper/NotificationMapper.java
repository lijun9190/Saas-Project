package com.aicode.saas.module.notification.mapper;

import com.aicode.saas.module.notification.model.Notification;
import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import org.apache.ibatis.annotations.Mapper;

/**
 * 站内通知 Mapper，负责 tenant_notification 表的基础增删改查。
 */
@Mapper
public interface NotificationMapper extends BaseMapper<Notification> {
}
