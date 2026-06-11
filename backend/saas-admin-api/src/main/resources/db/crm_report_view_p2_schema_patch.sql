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

CALL add_column_if_missing('crm_report_view', 'dimension_config', '`dimension_config` TEXT NULL COMMENT ''维度配置JSON'' AFTER `field_config`');
CALL add_column_if_missing('crm_report_view', 'metric_config', '`metric_config` TEXT NULL COMMENT ''指标配置JSON'' AFTER `dimension_config`');
CALL add_column_if_missing('crm_report_view', 'column_config', '`column_config` TEXT NULL COMMENT ''列配置JSON'' AFTER `metric_config`');
CALL add_column_if_missing('crm_report_view', 'share_scope', '`share_scope` VARCHAR(32) NOT NULL DEFAULT ''private'' COMMENT ''共享范围：private个人，team团队，tenant全租户'' AFTER `column_config`');
CALL add_column_if_missing('crm_report_view', 'default_view', '`default_view` TINYINT(1) NOT NULL DEFAULT 0 COMMENT ''是否默认视图'' AFTER `share_scope`');
CALL add_column_if_missing('crm_report_view', 'copied_from_view_id', '`copied_from_view_id` BIGINT NULL COMMENT ''复制来源视图ID'' AFTER `default_view`');

CALL add_index_if_missing('crm_report_view', 'idx_report_view_tenant_user_type', 'INDEX `idx_report_view_tenant_user_type` (`tenant_id`, `user_id`, `report_type`, `default_view`)');
CALL add_index_if_missing('crm_report_view', 'idx_report_view_scope', 'INDEX `idx_report_view_scope` (`tenant_id`, `report_type`, `share_scope`, `updated_at`)');
CALL add_index_if_missing('crm_report_view', 'idx_report_view_copy_source', 'INDEX `idx_report_view_copy_source` (`tenant_id`, `copied_from_view_id`)');

DROP PROCEDURE IF EXISTS add_index_if_missing;
DROP PROCEDURE IF EXISTS add_column_if_missing;
