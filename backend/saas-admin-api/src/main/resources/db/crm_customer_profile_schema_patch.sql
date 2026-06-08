DROP PROCEDURE IF EXISTS add_column_if_missing;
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

CALL add_column_if_missing('crm_customer', 'industry', '`industry` VARCHAR(64) NULL COMMENT ''客户行业'' AFTER `priority`');
CALL add_column_if_missing('crm_customer', 'region', '`region` VARCHAR(64) NULL COMMENT ''客户地区'' AFTER `industry`');
CALL add_column_if_missing('crm_customer', 'company_size', '`company_size` VARCHAR(64) NULL COMMENT ''客户规模'' AFTER `region`');
CALL add_column_if_missing('crm_customer', 'customer_type', '`customer_type` VARCHAR(32) NULL COMMENT ''客户类型'' AFTER `company_size`');
CALL add_column_if_missing('crm_customer', 'lifecycle_stage', '`lifecycle_stage` VARCHAR(32) NULL COMMENT ''生命周期阶段'' AFTER `customer_type`');
CALL add_column_if_missing('crm_customer', 'source', '`source` VARCHAR(64) NULL COMMENT ''客户来源'' AFTER `lifecycle_stage`');
CALL add_column_if_missing('crm_customer', 'last_deal_at', '`last_deal_at` DATETIME NULL COMMENT ''最近成交时间'' AFTER `source`');
CALL add_column_if_missing('crm_customer', 'health_status', '`health_status` VARCHAR(32) NULL COMMENT ''客户健康状态'' AFTER `last_deal_at`');
CALL add_index_if_missing('crm_customer', 'idx_tenant_lifecycle', 'INDEX `idx_tenant_lifecycle` (`tenant_id`, `lifecycle_stage`)');

DROP PROCEDURE IF EXISTS add_index_if_missing;
DROP PROCEDURE IF EXISTS add_column_if_missing;
