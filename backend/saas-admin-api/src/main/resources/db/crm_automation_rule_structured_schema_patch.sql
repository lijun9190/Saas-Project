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

CALL add_column_if_missing('crm_automation_rule', 'trigger_config', '`trigger_config` TEXT NULL COMMENT ''触发器配置JSON'' AFTER `trigger_type`');
CALL add_column_if_missing('crm_automation_rule', 'condition_config', '`condition_config` TEXT NULL COMMENT ''条件配置JSON'' AFTER `trigger_config`');
CALL add_column_if_missing('crm_automation_rule', 'action_config', '`action_config` TEXT NULL COMMENT ''动作配置JSON'' AFTER `action_type`');
CALL add_column_if_missing('crm_automation_rule', 'enabled', '`enabled` TINYINT(1) NOT NULL DEFAULT 1 COMMENT ''是否启用'' AFTER `action_config`');
CALL add_column_if_missing('crm_automation_rule', 'priority', '`priority` INT NOT NULL DEFAULT 100 COMMENT ''执行优先级'' AFTER `enabled`');
CALL add_column_if_missing('crm_automation_rule', 'repeat_protect_key', '`repeat_protect_key` VARCHAR(128) NULL COMMENT ''重复保护键'' AFTER `priority`');
CALL add_index_if_missing('crm_automation_rule', 'idx_tenant_enabled_priority', 'INDEX `idx_tenant_enabled_priority` (`tenant_id`, `enabled`, `priority`)');

DROP PROCEDURE IF EXISTS add_index_if_missing;
DROP PROCEDURE IF EXISTS add_column_if_missing;
