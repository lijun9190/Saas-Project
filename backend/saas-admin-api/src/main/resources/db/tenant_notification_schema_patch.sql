CREATE TABLE IF NOT EXISTS tenant_notification (
  id BIGINT PRIMARY KEY AUTO_INCREMENT COMMENT '通知ID',
  tenant_id BIGINT NOT NULL COMMENT '租户ID',
  recipient_user_id BIGINT NOT NULL COMMENT '接收人用户ID',
  notification_type VARCHAR(64) NOT NULL COMMENT '通知类型',
  title VARCHAR(128) NOT NULL COMMENT '通知标题',
  content VARCHAR(1000) NULL COMMENT '通知内容',
  read_status VARCHAR(32) NOT NULL DEFAULT 'unread' COMMENT '已读状态：unread未读，read已读',
  source_type VARCHAR(32) NULL COMMENT '来源对象类型',
  source_id BIGINT NULL COMMENT '来源对象ID',
  read_at DATETIME NULL COMMENT '已读时间',
  created_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
  updated_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
  INDEX idx_tenant_recipient_status_created (tenant_id, recipient_user_id, read_status, created_at),
  INDEX idx_tenant_source (tenant_id, source_type, source_id)
) COMMENT='租户站内通知表';
