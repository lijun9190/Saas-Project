CREATE TABLE IF NOT EXISTS crm_customer_lifecycle_history (
  id BIGINT PRIMARY KEY AUTO_INCREMENT COMMENT '生命周期历史ID',
  tenant_id BIGINT NOT NULL COMMENT '租户ID',
  customer_id BIGINT NOT NULL COMMENT '客户ID',
  from_stage VARCHAR(32) NULL COMMENT '原生命周期阶段',
  to_stage VARCHAR(32) NOT NULL COMMENT '新生命周期阶段',
  actor_user_id BIGINT NOT NULL COMMENT '操作人用户ID',
  change_reason VARCHAR(255) NULL COMMENT '变更原因',
  changed_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '变更时间',
  INDEX idx_tenant_customer_changed (tenant_id, customer_id, changed_at)
) COMMENT='客户生命周期变更历史表';
