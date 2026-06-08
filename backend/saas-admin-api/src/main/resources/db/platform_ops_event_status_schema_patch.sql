-- 平台异常事件处理状态字段补丁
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

CALL add_column_if_missing('platform_ops_event', 'handled_by_user_id', '`handled_by_user_id` BIGINT NULL COMMENT ''处理人用户ID''');
CALL add_column_if_missing('platform_ops_event', 'handled_at', '`handled_at` DATETIME NULL COMMENT ''处理时间''');
CALL add_column_if_missing('platform_ops_event', 'handling_remark', '`handling_remark` VARCHAR(500) NULL COMMENT ''脱敏处理备注''');

DROP PROCEDURE IF EXISTS add_column_if_missing;
