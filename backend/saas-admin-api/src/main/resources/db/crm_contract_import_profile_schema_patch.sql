DROP PROCEDURE IF EXISTS add_column_if_missing;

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

DELIMITER ;

CALL add_column_if_missing('crm_contract', 'contract_type', '`contract_type` VARCHAR(32) NULL COMMENT ''合同类型编码'' AFTER `contract_name`');
CALL add_column_if_missing('crm_contract', 'owner_user_id', '`owner_user_id` BIGINT NOT NULL DEFAULT 0 COMMENT ''负责人用户ID'' AFTER `contract_status`');
CALL add_column_if_missing('crm_contract', 'remark', '`remark` VARCHAR(500) NULL COMMENT ''合同备注'' AFTER `owner_user_id`');

DROP PROCEDURE IF EXISTS add_column_if_missing;
