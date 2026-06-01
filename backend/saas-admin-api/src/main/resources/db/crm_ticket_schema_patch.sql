CREATE TABLE IF NOT EXISTS crm_ticket (
  id BIGINT PRIMARY KEY AUTO_INCREMENT COMMENT '工单ID',
  tenant_id BIGINT NOT NULL COMMENT '租户ID',
  customer_id BIGINT NOT NULL COMMENT '客户ID',
  contact_id BIGINT NULL COMMENT '联系人ID',
  title VARCHAR(128) NOT NULL COMMENT '工单标题',
  issue_type VARCHAR(64) NOT NULL COMMENT '问题类型',
  priority VARCHAR(32) NOT NULL COMMENT '工单优先级',
  ticket_status VARCHAR(32) NOT NULL COMMENT '工单状态',
  owner_user_id BIGINT NOT NULL COMMENT '负责人用户ID',
  resolve_due_at DATETIME NULL COMMENT '解决截止时间',
  source VARCHAR(32) NOT NULL DEFAULT 'manual' COMMENT '工单来源',
  created_by_user_id BIGINT NOT NULL COMMENT '创建人用户ID',
  created_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
  updated_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
  INDEX idx_tenant_customer_ticket (tenant_id, customer_id, created_at),
  INDEX idx_tenant_owner_status_due (tenant_id, owner_user_id, ticket_status, resolve_due_at)
) COMMENT='CRM客户工单表';

CREATE TABLE IF NOT EXISTS crm_ticket_record (
  id BIGINT PRIMARY KEY AUTO_INCREMENT COMMENT '工单处理记录ID',
  tenant_id BIGINT NOT NULL COMMENT '租户ID',
  ticket_id BIGINT NOT NULL COMMENT '工单ID',
  actor_user_id BIGINT NOT NULL COMMENT '操作人用户ID',
  action_type VARCHAR(32) NOT NULL COMMENT '处理动作',
  from_status VARCHAR(32) NULL COMMENT '变更前状态',
  to_status VARCHAR(32) NOT NULL COMMENT '变更后状态',
  content VARCHAR(1000) NULL COMMENT '处理内容',
  created_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
  INDEX idx_tenant_ticket_record (tenant_id, ticket_id, created_at)
) COMMENT='CRM工单处理记录表';

CREATE TABLE IF NOT EXISTS crm_ticket_sla_rule (
  id BIGINT PRIMARY KEY AUTO_INCREMENT COMMENT 'SLA规则ID',
  tenant_id BIGINT NOT NULL COMMENT '租户ID',
  priority VARCHAR(32) NOT NULL COMMENT '工单优先级',
  first_response_hours INT NOT NULL DEFAULT 4 COMMENT '首次响应时限小时',
  resolve_hours INT NOT NULL DEFAULT 48 COMMENT '解决时限小时',
  updated_by BIGINT NULL COMMENT '最后更新人用户ID',
  updated_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
  UNIQUE KEY uk_tenant_ticket_priority (tenant_id, priority)
) COMMENT='CRM工单SLA规则表';
