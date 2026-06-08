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

CALL add_column_if_missing('crm_lead', 'channel', '`channel` VARCHAR(64) NULL COMMENT ''获客渠道'' AFTER `email`');
CALL add_column_if_missing('crm_lead', 'campaign', '`campaign` VARCHAR(128) NULL COMMENT ''营销活动'' AFTER `channel`');
CALL add_column_if_missing('crm_lead', 'utm_source', '`utm_source` VARCHAR(128) NULL COMMENT ''UTM来源'' AFTER `campaign`');
CALL add_column_if_missing('crm_lead', 'utm_medium', '`utm_medium` VARCHAR(128) NULL COMMENT ''UTM媒介'' AFTER `utm_source`');
CALL add_column_if_missing('crm_lead', 'utm_campaign', '`utm_campaign` VARCHAR(128) NULL COMMENT ''UTM活动'' AFTER `utm_medium`');
CALL add_column_if_missing('crm_lead', 'utm_content', '`utm_content` VARCHAR(128) NULL COMMENT ''UTM内容'' AFTER `utm_campaign`');
CALL add_column_if_missing('crm_lead', 'utm_term', '`utm_term` VARCHAR(128) NULL COMMENT ''UTM关键词'' AFTER `utm_content`');
CALL add_index_if_missing('crm_lead', 'idx_tenant_channel', 'INDEX `idx_tenant_channel` (`tenant_id`, `channel`)');

DROP PROCEDURE IF EXISTS add_index_if_missing;
DROP PROCEDURE IF EXISTS add_column_if_missing;
