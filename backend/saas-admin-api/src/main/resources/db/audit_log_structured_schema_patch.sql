-- 补齐审计日志结构化对象和风险等级字段，供旧库升级到当前审计模型。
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

CALL add_column_if_missing('audit_log', 'object_type', '`object_type` VARCHAR(32) NULL COMMENT ''审计对象类型'' AFTER `action`');
CALL add_column_if_missing('audit_log', 'object_id', '`object_id` BIGINT NULL COMMENT ''审计对象ID'' AFTER `object_type`');
CALL add_column_if_missing('audit_log', 'risk_level', '`risk_level` VARCHAR(16) NOT NULL DEFAULT ''normal'' COMMENT ''风险等级：normal普通，high高风险'' AFTER `object_id`');
CALL add_index_if_missing('audit_log', 'idx_audit_object', 'INDEX `idx_audit_object` (`tenant_id`, `object_type`, `object_id`, `created_at`)');
CALL add_index_if_missing('audit_log', 'idx_audit_actor_time', 'INDEX `idx_audit_actor_time` (`tenant_id`, `actor_user_id`, `created_at`)');

DROP PROCEDURE IF EXISTS add_index_if_missing;
DROP PROCEDURE IF EXISTS add_column_if_missing;
