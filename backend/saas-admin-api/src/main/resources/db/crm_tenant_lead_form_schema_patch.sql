CREATE TABLE IF NOT EXISTS crm_tenant_lead_form (
  id BIGINT PRIMARY KEY AUTO_INCREMENT COMMENT '表单ID',
  tenant_id BIGINT NOT NULL COMMENT '租户ID',
  form_key VARCHAR(128) NOT NULL COMMENT '公开表单key',
  default_source VARCHAR(64) NOT NULL COMMENT '默认线索来源',
  owner_strategy VARCHAR(32) NOT NULL DEFAULT 'load' COMMENT '负责人策略：load按负载，pool线索池，specified指定成员',
  default_owner_user_id BIGINT NULL COMMENT '默认负责人用户ID',
  status VARCHAR(32) NOT NULL DEFAULT 'active' COMMENT '状态',
  created_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
  UNIQUE KEY uk_form_key (form_key),
  INDEX idx_tenant_status (tenant_id, status)
) COMMENT='租户公开线索表单表';
