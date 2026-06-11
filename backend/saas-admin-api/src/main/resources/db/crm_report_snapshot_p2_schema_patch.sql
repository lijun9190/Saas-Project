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

CALL add_column_if_missing('crm_report_snapshot', 'period_type', '`period_type` VARCHAR(16) NOT NULL DEFAULT ''month'' COMMENT ''快照周期类型：day日，week周，month月'' AFTER `metric_result_json`');
CALL add_column_if_missing('crm_report_snapshot', 'period_key', '`period_key` VARCHAR(16) NOT NULL DEFAULT '''' COMMENT ''快照周期键'' AFTER `period_type`');
CALL add_column_if_missing('crm_report_snapshot', 'metric_code', '`metric_code` VARCHAR(64) NOT NULL DEFAULT ''manual'' COMMENT ''指标编码'' AFTER `period_key`');
CALL add_column_if_missing('crm_report_snapshot', 'calc_version', '`calc_version` VARCHAR(32) NOT NULL DEFAULT ''p2-v1'' COMMENT ''计算口径版本'' AFTER `metric_code`');
CALL add_column_if_missing('crm_report_snapshot', 'snapshot_status', '`snapshot_status` VARCHAR(32) NOT NULL DEFAULT ''generated'' COMMENT ''快照状态：generated已生成，failed失败'' AFTER `calc_version`');
CALL add_column_if_missing('crm_report_snapshot', 'generation_type', '`generation_type` VARCHAR(32) NOT NULL DEFAULT ''manual'' COMMENT ''生成方式：manual站内手动，scheduled站内调度'' AFTER `snapshot_status`');
CALL add_column_if_missing('crm_report_snapshot', 'safe_summary', '`safe_summary` VARCHAR(500) NULL COMMENT ''安全摘要'' AFTER `generation_type`');

CALL add_index_if_missing('crm_report_snapshot', 'idx_report_snapshot_period', 'INDEX `idx_report_snapshot_period` (`tenant_id`, `period_type`, `period_key`, `metric_code`)');
CALL add_index_if_missing('crm_report_snapshot', 'idx_report_snapshot_status', 'INDEX `idx_report_snapshot_status` (`tenant_id`, `snapshot_status`, `generated_at`)');

DROP PROCEDURE IF EXISTS add_index_if_missing;
DROP PROCEDURE IF EXISTS add_column_if_missing;
