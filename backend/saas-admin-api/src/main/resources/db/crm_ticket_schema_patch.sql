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
  queue_code VARCHAR(64) NOT NULL DEFAULT 'default' COMMENT '工单队列编码',
  first_response_due_at DATETIME NULL COMMENT '首次响应截止时间',
  resolve_due_at DATETIME NULL COMMENT '解决截止时间',
  sla_paused TINYINT(1) NOT NULL DEFAULT 0 COMMENT 'SLA是否暂停',
  sla_pause_reason VARCHAR(128) NULL COMMENT 'SLA暂停原因',
  sla_breached TINYINT(1) NOT NULL DEFAULT 0 COMMENT 'SLA是否超时',
  escalation_level INT NOT NULL DEFAULT 0 COMMENT '升级级别',
  escalation_reason VARCHAR(128) NULL COMMENT '升级原因',
  handling_template_code VARCHAR(64) NULL COMMENT '处理模板编码',
  close_reason VARCHAR(128) NULL COMMENT '关闭原因',
  reopen_reason VARCHAR(128) NULL COMMENT '最近复开原因',
  reopen_count INT NOT NULL DEFAULT 0 COMMENT '复开次数',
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
  business_calendar_code VARCHAR(64) NOT NULL DEFAULT 'natural_hours' COMMENT '业务时间日历编码',
  business_start_hour INT NOT NULL DEFAULT 9 COMMENT '业务开始小时',
  business_end_hour INT NOT NULL DEFAULT 18 COMMENT '业务结束小时',
  include_weekend TINYINT(1) NOT NULL DEFAULT 1 COMMENT '是否包含周末',
  updated_by BIGINT NULL COMMENT '最后更新人用户ID',
  updated_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
  UNIQUE KEY uk_tenant_ticket_priority (tenant_id, priority)
) COMMENT='CRM工单SLA规则表';

ALTER TABLE crm_ticket ADD COLUMN IF NOT EXISTS ticket_no VARCHAR(64) NULL COMMENT '工单编号' AFTER tenant_id;
ALTER TABLE crm_ticket ADD COLUMN IF NOT EXISTS queue_code VARCHAR(64) NOT NULL DEFAULT 'default' COMMENT '工单队列编码' AFTER owner_user_id;
ALTER TABLE crm_ticket ADD COLUMN IF NOT EXISTS first_response_due_at DATETIME NULL COMMENT '首次响应截止时间' AFTER queue_code;
ALTER TABLE crm_ticket ADD COLUMN IF NOT EXISTS sla_paused TINYINT(1) NOT NULL DEFAULT 0 COMMENT 'SLA是否暂停' AFTER resolve_due_at;
ALTER TABLE crm_ticket ADD COLUMN IF NOT EXISTS sla_pause_reason VARCHAR(128) NULL COMMENT 'SLA暂停原因' AFTER sla_paused;
ALTER TABLE crm_ticket ADD COLUMN IF NOT EXISTS sla_breached TINYINT(1) NOT NULL DEFAULT 0 COMMENT 'SLA是否超时' AFTER sla_pause_reason;
ALTER TABLE crm_ticket ADD COLUMN IF NOT EXISTS escalation_level INT NOT NULL DEFAULT 0 COMMENT '升级级别' AFTER sla_breached;
ALTER TABLE crm_ticket ADD COLUMN IF NOT EXISTS escalation_reason VARCHAR(128) NULL COMMENT '升级原因' AFTER escalation_level;
ALTER TABLE crm_ticket ADD COLUMN IF NOT EXISTS handling_template_code VARCHAR(64) NULL COMMENT '处理模板编码' AFTER escalation_reason;
ALTER TABLE crm_ticket ADD COLUMN IF NOT EXISTS close_reason VARCHAR(128) NULL COMMENT '关闭原因' AFTER handling_template_code;
ALTER TABLE crm_ticket ADD COLUMN IF NOT EXISTS reopen_reason VARCHAR(128) NULL COMMENT '最近复开原因' AFTER close_reason;
ALTER TABLE crm_ticket ADD COLUMN IF NOT EXISTS reopen_count INT NOT NULL DEFAULT 0 COMMENT '复开次数' AFTER reopen_reason;
ALTER TABLE crm_ticket_sla_rule ADD COLUMN IF NOT EXISTS business_calendar_code VARCHAR(64) NOT NULL DEFAULT 'natural_hours' COMMENT '业务时间日历编码' AFTER resolve_hours;
ALTER TABLE crm_ticket_sla_rule ADD COLUMN IF NOT EXISTS business_start_hour INT NOT NULL DEFAULT 9 COMMENT '业务开始小时' AFTER business_calendar_code;
ALTER TABLE crm_ticket_sla_rule ADD COLUMN IF NOT EXISTS business_end_hour INT NOT NULL DEFAULT 18 COMMENT '业务结束小时' AFTER business_start_hour;
ALTER TABLE crm_ticket_sla_rule ADD COLUMN IF NOT EXISTS include_weekend TINYINT(1) NOT NULL DEFAULT 1 COMMENT '是否包含周末' AFTER business_end_hour;
