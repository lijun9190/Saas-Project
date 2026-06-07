CREATE TABLE IF NOT EXISTS crm_tenant_numbering_rule (
  id BIGINT PRIMARY KEY AUTO_INCREMENT COMMENT '编号规则ID',
  tenant_id BIGINT NOT NULL COMMENT '租户ID',
  object_type VARCHAR(32) NOT NULL COMMENT '编号对象类型',
  prefix VARCHAR(32) NOT NULL COMMENT '编号前缀',
  date_pattern VARCHAR(16) NOT NULL COMMENT '日期片段格式',
  sequence_value INT NOT NULL DEFAULT 0 COMMENT '当前序列值',
  min_width INT NOT NULL DEFAULT 4 COMMENT '序列最小位数',
  enabled TINYINT NOT NULL DEFAULT 1 COMMENT '是否启用',
  created_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
  updated_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
  UNIQUE KEY uk_tenant_numbering_object (tenant_id, object_type),
  INDEX idx_tenant_numbering_enabled (tenant_id, enabled)
) COMMENT='租户自动编号规则表';

ALTER TABLE crm_customer
  ADD COLUMN customer_no VARCHAR(64) NULL COMMENT '客户编号' AFTER tenant_id;

UPDATE crm_customer
SET customer_no = CONCAT('CUSTHIS', id)
WHERE customer_no IS NULL OR customer_no = '';

ALTER TABLE crm_customer
  MODIFY COLUMN customer_no VARCHAR(64) NOT NULL COMMENT '客户编号',
  ADD UNIQUE KEY uk_tenant_customer_no (tenant_id, customer_no);

ALTER TABLE crm_ticket
  ADD COLUMN ticket_no VARCHAR(64) NULL COMMENT '工单编号' AFTER tenant_id;

UPDATE crm_ticket
SET ticket_no = CONCAT('TICKETHIS', id)
WHERE ticket_no IS NULL OR ticket_no = '';

ALTER TABLE crm_ticket
  MODIFY COLUMN ticket_no VARCHAR(64) NOT NULL COMMENT '工单编号',
  ADD UNIQUE KEY uk_tenant_ticket_no (tenant_id, ticket_no);

ALTER TABLE crm_visit_plan
  ADD COLUMN visit_no VARCHAR(64) NULL COMMENT '拜访计划编号' AFTER tenant_id;

UPDATE crm_visit_plan
SET visit_no = CONCAT('VISITHIS', id)
WHERE visit_no IS NULL OR visit_no = '';

ALTER TABLE crm_visit_plan
  MODIFY COLUMN visit_no VARCHAR(64) NOT NULL COMMENT '拜访计划编号',
  ADD UNIQUE KEY uk_tenant_visit_no (tenant_id, visit_no);
