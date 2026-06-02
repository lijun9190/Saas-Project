CREATE TABLE IF NOT EXISTS crm_renewal_risk_handle_record (
  id BIGINT PRIMARY KEY AUTO_INCREMENT COMMENT '处理记录ID',
  tenant_id BIGINT NOT NULL COMMENT '租户ID',
  customer_id BIGINT NOT NULL COMMENT '客户ID',
  risk_window_key VARCHAR(64) NOT NULL COMMENT '风险窗口标识',
  risk_level VARCHAR(32) NULL COMMENT '风险等级',
  status VARCHAR(32) NOT NULL COMMENT '处理状态：processing处理中，resolved已处理，ignored暂不处理',
  handled_by_user_id BIGINT NOT NULL COMMENT '处理人用户ID',
  handled_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '处理时间',
  remark VARCHAR(500) NULL COMMENT '处理备注',
  created_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
  updated_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
  UNIQUE KEY uk_tenant_customer_window (tenant_id, customer_id, risk_window_key),
  INDEX idx_tenant_status (tenant_id, status),
  INDEX idx_tenant_handled_at (tenant_id, handled_at)
) COMMENT='CRM续约风险处理记录表';
