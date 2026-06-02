-- 使用范围：仅用于测试库、内测库或受控升级库，补齐客户交接批次确认、退回和备注字段。
-- 执行边界：本脚本只新增缺失字段，不删除数据、不清空数据、不写入真实账号或连接信息。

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

CALL add_column_if_missing(
  'crm_handover_batch',
  'status',
  '`status` VARCHAR(32) NOT NULL DEFAULT ''pending'' COMMENT ''交接状态：pending待确认，confirmed已确认，rejected已退回'' AFTER `task_count`'
);
CALL add_column_if_missing(
  'crm_handover_batch',
  'review_remark',
  '`review_remark` VARCHAR(500) NULL COMMENT ''确认或退回备注'' AFTER `status`'
);
CALL add_column_if_missing(
  'crm_handover_batch',
  'reviewed_by_user_id',
  '`reviewed_by_user_id` BIGINT NULL COMMENT ''复核人用户ID'' AFTER `review_remark`'
);
CALL add_column_if_missing(
  'crm_handover_batch',
  'reviewed_at',
  '`reviewed_at` DATETIME NULL COMMENT ''复核时间'' AFTER `reviewed_by_user_id`'
);

DROP PROCEDURE add_column_if_missing;
