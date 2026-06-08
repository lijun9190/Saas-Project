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

CALL add_column_if_missing('crm_automation_execution_log', 'action_type', '`action_type` VARCHAR(64) NULL COMMENT ''动作类型'' AFTER `trigger_type`');
CALL add_column_if_missing('crm_automation_execution_log', 'object_type', '`object_type` VARCHAR(32) NULL COMMENT ''对象类型'' AFTER `action_type`');
CALL add_column_if_missing('crm_automation_execution_log', 'object_id', '`object_id` BIGINT NULL COMMENT ''对象ID'' AFTER `object_type`');
CALL add_column_if_missing('crm_automation_execution_log', 'target_user_id', '`target_user_id` BIGINT NULL COMMENT ''动作目标用户ID'' AFTER `object_id`');
CALL add_index_if_missing('crm_automation_execution_log', 'idx_tenant_action_object', 'INDEX `idx_tenant_action_object` (`tenant_id`, `rule_code`, `action_type`, `object_type`, `object_id`, `target_user_id`, `executed_at`)');

DROP PROCEDURE IF EXISTS add_index_if_missing;
DROP PROCEDURE IF EXISTS add_column_if_missing;
