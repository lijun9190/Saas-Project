CREATE TABLE IF NOT EXISTS crm_customer_success_visit (
  id BIGINT PRIMARY KEY AUTO_INCREMENT COMMENT '客户成功回访ID',
  tenant_id BIGINT NOT NULL COMMENT '租户ID',
  customer_id BIGINT NOT NULL COMMENT '客户ID',
  target_type VARCHAR(32) NOT NULL COMMENT '回访目标类型',
  target_id BIGINT NOT NULL COMMENT '回访目标ID',
  satisfaction_score INT NOT NULL COMMENT '满意度评分1到5',
  issue_summary VARCHAR(1000) NOT NULL COMMENT '问题摘要',
  next_action VARCHAR(1000) NOT NULL COMMENT '下一步动作',
  visitor_user_id BIGINT NOT NULL COMMENT '回访人用户ID',
  visited_at DATETIME NOT NULL COMMENT '回访时间',
  created_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
  updated_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
  INDEX idx_tenant_customer_visit (tenant_id, customer_id, visited_at),
  INDEX idx_tenant_target_visit (tenant_id, target_type, target_id)
) COMMENT='CRM客户成功回访记录表';

CREATE TABLE IF NOT EXISTS crm_object_layout (
  id BIGINT PRIMARY KEY AUTO_INCREMENT COMMENT '对象布局ID',
  tenant_id BIGINT NOT NULL COMMENT '租户ID',
  object_type VARCHAR(32) NOT NULL COMMENT 'CRM对象类型',
  layout_name VARCHAR(128) NOT NULL COMMENT '布局名称',
  field_groups TEXT NOT NULL COMMENT '字段分组配置JSON',
  status VARCHAR(32) NOT NULL DEFAULT 'active' COMMENT '状态',
  created_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
  updated_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
  INDEX idx_tenant_object_layout (tenant_id, object_type, status)
) COMMENT='CRM对象布局配置表';

CREATE TABLE IF NOT EXISTS crm_field_rule (
  id BIGINT PRIMARY KEY AUTO_INCREMENT COMMENT '字段规则ID',
  tenant_id BIGINT NOT NULL COMMENT '租户ID',
  object_type VARCHAR(32) NOT NULL COMMENT 'CRM对象类型',
  rule_type VARCHAR(32) NOT NULL COMMENT '规则类型',
  field_code VARCHAR(128) NOT NULL COMMENT '字段编码',
  condition_status VARCHAR(64) NULL COMMENT '生效状态条件',
  condition_stage VARCHAR(64) NULL COMMENT '生效阶段条件',
  condition_role VARCHAR(64) NULL COMMENT '生效角色条件',
  rule_config TEXT NULL COMMENT '规则配置JSON',
  status VARCHAR(32) NOT NULL DEFAULT 'active' COMMENT '状态',
  created_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
  updated_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
  INDEX idx_tenant_object_rule (tenant_id, object_type, rule_type, status)
) COMMENT='CRM字段规则配置表';
