CREATE TABLE IF NOT EXISTS security_rate_limit_counter (
  counter_key VARCHAR(64) PRIMARY KEY COMMENT '限流维度SHA-256摘要',
  counter_value INT NOT NULL DEFAULT 0 COMMENT '当前窗口计数',
  window_started_at DATETIME NOT NULL COMMENT '窗口开始时间',
  expires_at DATETIME NOT NULL COMMENT '窗口过期时间',
  updated_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
  INDEX idx_rate_limit_expires (expires_at)
) COMMENT='多副本集中限流计数表';
