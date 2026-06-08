-- 正式商用订阅模型补丁，只补齐订阅字段和状态历史表，不接外部收费或通知系统。
ALTER TABLE billing_subscription
  ADD COLUMN ended_at DATETIME NULL COMMENT '订阅结束时间',
  ADD COLUMN trial TINYINT(1) NOT NULL DEFAULT 0 COMMENT '是否试用订阅',
  ADD COLUMN renewal_reminder_at DATETIME NULL COMMENT '续费提醒时间',
  ADD COLUMN remark VARCHAR(500) NULL COMMENT '平台订阅备注';

CREATE TABLE IF NOT EXISTS billing_subscription_status_history (
  id BIGINT PRIMARY KEY AUTO_INCREMENT COMMENT '订阅状态历史ID',
  subscription_id BIGINT NULL COMMENT '订阅ID',
  tenant_id BIGINT NOT NULL COMMENT '租户ID',
  from_status VARCHAR(32) NULL COMMENT '变更前状态',
  to_status VARCHAR(32) NOT NULL COMMENT '变更后状态',
  actor_user_id BIGINT NULL COMMENT '操作人用户ID',
  reason VARCHAR(500) NOT NULL COMMENT '变更原因',
  changed_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '变更时间',
  INDEX idx_subscription_history_tenant (tenant_id, changed_at),
  INDEX idx_subscription_history_subscription (subscription_id, changed_at)
) COMMENT='订阅状态历史表';
