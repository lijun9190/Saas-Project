CREATE TABLE IF NOT EXISTS crm_tenant_initialization_status (
  id BIGINT PRIMARY KEY AUTO_INCREMENT COMMENT '初始化状态ID',
  tenant_id BIGINT NOT NULL COMMENT '租户ID',
  template_version VARCHAR(32) NOT NULL COMMENT '模板版本',
  status VARCHAR(32) NOT NULL DEFAULT 'pending' COMMENT '状态：pending待初始化，success成功，failed失败',
  created_count INT NOT NULL DEFAULT 0 COMMENT '本次创建配置数量',
  skipped_count INT NOT NULL DEFAULT 0 COMMENT '本次跳过配置数量',
  last_error VARCHAR(500) NULL COMMENT '最近失败错误摘要',
  reason VARCHAR(255) NULL COMMENT '初始化原因',
  initialized_at DATETIME NULL COMMENT '初始化成功时间',
  created_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
  updated_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
  UNIQUE KEY uk_tenant_initialization_status (tenant_id),
  INDEX idx_initialization_status (status, updated_at)
) COMMENT='租户初始化状态表';

CREATE TABLE IF NOT EXISTS crm_tenant_config_history (
  id BIGINT PRIMARY KEY AUTO_INCREMENT COMMENT '配置历史ID',
  tenant_id BIGINT NOT NULL COMMENT '租户ID',
  config_category VARCHAR(64) NOT NULL COMMENT '配置分类',
  config_key VARCHAR(128) NOT NULL COMMENT '配置键',
  change_type VARCHAR(32) NOT NULL COMMENT '变更类型：created创建，updated更新，restored恢复默认',
  before_value TEXT NULL COMMENT '变更前值',
  after_value TEXT NULL COMMENT '变更后值',
  reason VARCHAR(255) NULL COMMENT '变更原因',
  impact_scope VARCHAR(500) NOT NULL COMMENT '影响范围',
  actor_user_id BIGINT NULL COMMENT '操作人用户ID',
  created_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
  INDEX idx_tenant_config_history (tenant_id, config_category, config_key, created_at),
  INDEX idx_tenant_config_actor (tenant_id, actor_user_id, created_at)
) COMMENT='租户配置历史表';
