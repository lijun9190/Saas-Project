DROP PROCEDURE IF EXISTS add_column_if_missing;
DROP PROCEDURE IF EXISTS modify_column_if_exists;
DROP PROCEDURE IF EXISTS add_index_if_missing;

DELIMITER //

CREATE PROCEDURE add_column_if_missing(
  IN target_table VARCHAR(64),
  IN target_column VARCHAR(64),
  IN column_definition TEXT
)
BEGIN
  IF EXISTS (
    SELECT 1
    FROM information_schema.tables
    WHERE table_schema = DATABASE()
      AND table_name = target_table
  ) AND NOT EXISTS (
    SELECT 1
    FROM information_schema.columns
    WHERE table_schema = DATABASE()
      AND table_name = target_table
      AND column_name = target_column
  ) THEN
    SET @ddl = CONCAT('ALTER TABLE `', target_table, '` ADD COLUMN ', column_definition);
    PREPARE stmt FROM @ddl;
    EXECUTE stmt;
    DEALLOCATE PREPARE stmt;
  END IF;
END//

CREATE PROCEDURE modify_column_if_exists(
  IN target_table VARCHAR(64),
  IN target_column VARCHAR(64),
  IN column_definition TEXT
)
BEGIN
  IF EXISTS (
    SELECT 1
    FROM information_schema.columns
    WHERE table_schema = DATABASE()
      AND table_name = target_table
      AND column_name = target_column
  ) THEN
    SET @ddl = CONCAT('ALTER TABLE `', target_table, '` MODIFY COLUMN ', column_definition);
    PREPARE stmt FROM @ddl;
    EXECUTE stmt;
    DEALLOCATE PREPARE stmt;
  END IF;
END//

CREATE PROCEDURE add_index_if_missing(
  IN target_table VARCHAR(64),
  IN target_index VARCHAR(64),
  IN index_definition TEXT
)
BEGIN
  IF EXISTS (
    SELECT 1
    FROM information_schema.tables
    WHERE table_schema = DATABASE()
      AND table_name = target_table
  ) AND NOT EXISTS (
    SELECT 1
    FROM information_schema.statistics
    WHERE table_schema = DATABASE()
      AND table_name = target_table
      AND index_name = target_index
  ) THEN
    SET @ddl = CONCAT('ALTER TABLE `', target_table, '` ADD ', index_definition);
    PREPARE stmt FROM @ddl;
    EXECUTE stmt;
    DEALLOCATE PREPARE stmt;
  END IF;
END//

DELIMITER ;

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

CALL add_column_if_missing('crm_customer', 'customer_no', '`customer_no` VARCHAR(64) NULL COMMENT ''客户编号'' AFTER `tenant_id`');

UPDATE crm_customer
SET customer_no = CONCAT('CUSTHIS', id)
WHERE customer_no IS NULL OR customer_no = '';

CALL modify_column_if_exists('crm_customer', 'customer_no', '`customer_no` VARCHAR(64) NOT NULL COMMENT ''客户编号''');
CALL add_index_if_missing('crm_customer', 'uk_tenant_customer_no', 'UNIQUE KEY `uk_tenant_customer_no` (`tenant_id`, `customer_no`)');

CALL add_column_if_missing('crm_ticket', 'ticket_no', '`ticket_no` VARCHAR(64) NULL COMMENT ''工单编号'' AFTER `tenant_id`');

UPDATE crm_ticket
SET ticket_no = CONCAT('TICKETHIS', id)
WHERE ticket_no IS NULL OR ticket_no = '';

CALL modify_column_if_exists('crm_ticket', 'ticket_no', '`ticket_no` VARCHAR(64) NOT NULL COMMENT ''工单编号''');
CALL add_index_if_missing('crm_ticket', 'uk_tenant_ticket_no', 'UNIQUE KEY `uk_tenant_ticket_no` (`tenant_id`, `ticket_no`)');

CALL add_column_if_missing('crm_visit_plan', 'visit_no', '`visit_no` VARCHAR(64) NULL COMMENT ''拜访计划编号'' AFTER `tenant_id`');

UPDATE crm_visit_plan
SET visit_no = CONCAT('VISITHIS', id)
WHERE visit_no IS NULL OR visit_no = '';

CALL modify_column_if_exists('crm_visit_plan', 'visit_no', '`visit_no` VARCHAR(64) NOT NULL COMMENT ''拜访计划编号''');
CALL add_index_if_missing('crm_visit_plan', 'uk_tenant_visit_no', 'UNIQUE KEY `uk_tenant_visit_no` (`tenant_id`, `visit_no`)');

DROP PROCEDURE IF EXISTS add_index_if_missing;
DROP PROCEDURE IF EXISTS modify_column_if_exists;
DROP PROCEDURE IF EXISTS add_column_if_missing;
