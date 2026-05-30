CREATE TABLE IF NOT EXISTS crm_handover_batch (
  id BIGINT PRIMARY KEY AUTO_INCREMENT COMMENT '交接批次ID',
  tenant_id BIGINT NOT NULL COMMENT '租户ID',
  from_owner_user_id BIGINT NOT NULL COMMENT '原负责人用户ID',
  to_owner_user_id BIGINT NOT NULL COMMENT '新负责人用户ID',
  actor_user_id BIGINT NOT NULL COMMENT '操作人用户ID',
  reason VARCHAR(255) NOT NULL COMMENT '交接原因',
  lead_count INT NOT NULL DEFAULT 0 COMMENT '交接线索数',
  customer_count INT NOT NULL DEFAULT 0 COMMENT '交接客户数',
  opportunity_count INT NOT NULL DEFAULT 0 COMMENT '交接商机数',
  task_count INT NOT NULL DEFAULT 0 COMMENT '交接任务数',
  created_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
  INDEX idx_tenant_handover_created (tenant_id, created_at),
  INDEX idx_tenant_from_owner (tenant_id, from_owner_user_id)
) COMMENT='CRM批量交接批次表';
