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

CALL add_column_if_missing('crm_contact', 'decision_role', '`decision_role` VARCHAR(32) NULL COMMENT ''决策角色'' AFTER `email`');
CALL add_column_if_missing('crm_contact', 'decision_relation', '`decision_relation` VARCHAR(64) NULL COMMENT ''决策关系'' AFTER `decision_role`');
CALL add_column_if_missing('crm_contact', 'influence_level', '`influence_level` VARCHAR(32) NULL COMMENT ''影响力等级'' AFTER `decision_relation`');
CALL add_column_if_missing('crm_contact', 'is_key_contact', '`is_key_contact` TINYINT(1) NOT NULL DEFAULT 0 COMMENT ''是否关键联系人'' AFTER `influence_level`');
CALL add_column_if_missing('crm_contact', 'department', '`department` VARCHAR(64) NULL COMMENT ''所属部门'' AFTER `is_key_contact`');
CALL add_column_if_missing('crm_contact', 'remark', '`remark` VARCHAR(255) NULL COMMENT ''联系人备注'' AFTER `department`');

DROP PROCEDURE IF EXISTS add_column_if_missing;
