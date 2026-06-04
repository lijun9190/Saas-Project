CREATE TABLE IF NOT EXISTS crm_business_goal (
  id BIGINT PRIMARY KEY AUTO_INCREMENT COMMENT '经营目标ID',
  tenant_id BIGINT NOT NULL COMMENT '租户ID',
  metric_code VARCHAR(64) NOT NULL COMMENT '目标指标编码',
  period_type VARCHAR(16) NOT NULL COMMENT '周期类型：month月度，quarter季度',
  period_key VARCHAR(16) NOT NULL COMMENT '周期键，如2026-06或2026-Q2',
  dimension_type VARCHAR(16) NOT NULL COMMENT '目标维度：tenant租户，department部门，owner负责人',
  department_id BIGINT NULL COMMENT '部门ID',
  owner_user_id BIGINT NULL COMMENT '负责人用户ID',
  target_value BIGINT NOT NULL DEFAULT 0 COMMENT '目标值，金额用分，数量用个，比例用百分比整数',
  status VARCHAR(16) NOT NULL DEFAULT 'active' COMMENT '状态：active有效，disabled停用',
  created_by BIGINT NOT NULL COMMENT '创建人用户ID',
  created_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
  updated_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
  UNIQUE KEY uk_business_goal_active (tenant_id, metric_code, period_type, period_key, dimension_type, department_id, owner_user_id, status),
  INDEX idx_business_goal_period (tenant_id, period_type, period_key, metric_code),
  INDEX idx_business_goal_dimension (tenant_id, dimension_type, department_id, owner_user_id)
) COMMENT='CRM经营目标表';
