CREATE TABLE IF NOT EXISTS platform_tenant_delivery_status (
  id BIGINT PRIMARY KEY AUTO_INCREMENT COMMENT '交付状态ID',
  tenant_id BIGINT NOT NULL COMMENT '租户ID',
  delivery_status VARCHAR(32) NOT NULL DEFAULT 'pending_initialization' COMMENT '交付状态：pending_initialization待初始化，initialized已初始化，pending_training待培训，trial试用中，production正式使用，suspended暂停，archived归档',
  previous_status VARCHAR(32) NULL COMMENT '上一交付状态',
  reason VARCHAR(500) NOT NULL COMMENT '状态变更原因',
  changed_by_user_id BIGINT NOT NULL COMMENT '状态变更人用户ID',
  changed_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '状态变更时间',
  created_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
  updated_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
  UNIQUE KEY uk_platform_tenant_delivery_status (tenant_id),
  INDEX idx_platform_tenant_delivery_status (delivery_status, changed_at)
) COMMENT='平台租户交付状态表';

CREATE TABLE IF NOT EXISTS platform_tenant_delivery_status_history (
  id BIGINT PRIMARY KEY AUTO_INCREMENT COMMENT '交付状态历史ID',
  tenant_id BIGINT NOT NULL COMMENT '租户ID',
  from_status VARCHAR(32) NULL COMMENT '原交付状态',
  to_status VARCHAR(32) NOT NULL COMMENT '目标交付状态',
  reason VARCHAR(500) NOT NULL COMMENT '状态变更原因',
  changed_by_user_id BIGINT NOT NULL COMMENT '状态变更人用户ID',
  changed_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '状态变更时间',
  INDEX idx_platform_tenant_delivery_history (tenant_id, changed_at),
  INDEX idx_platform_tenant_delivery_operator (changed_by_user_id, changed_at)
) COMMENT='平台租户交付状态历史表';
