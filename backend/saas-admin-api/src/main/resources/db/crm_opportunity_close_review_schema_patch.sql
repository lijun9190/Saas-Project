-- 补齐商机输赢单和无效关闭结构化复盘字段。
-- 执行边界：本脚本只新增缺失列，不删除、不清空、不覆盖已有业务数据。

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

-- 商机主表保存当前关闭复盘，支撑列表、看板、老板看板和预测分析读取。
CALL add_column_if_missing(
  'crm_opportunity',
  'close_type',
  '`close_type` VARCHAR(32) NULL COMMENT ''关闭类型：won赢单，lost输单，invalid无效关闭'' AFTER `lost_next_step`'
);
CALL add_column_if_missing(
  'crm_opportunity',
  'close_reason',
  '`close_reason` VARCHAR(255) NULL COMMENT ''关闭原因'' AFTER `close_type`'
);
CALL add_column_if_missing(
  'crm_opportunity',
  'close_competitor',
  '`close_competitor` VARCHAR(128) NULL COMMENT ''关闭相关竞品'' AFTER `close_reason`'
);
CALL add_column_if_missing(
  'crm_opportunity',
  'close_review',
  '`close_review` VARCHAR(500) NULL COMMENT ''关闭复盘说明'' AFTER `close_competitor`'
);
CALL add_column_if_missing(
  'crm_opportunity',
  'close_next_step',
  '`close_next_step` VARCHAR(500) NULL COMMENT ''关闭下一步动作'' AFTER `close_review`'
);

-- 阶段历史保存当次关闭快照，避免后续编辑商机覆盖历史复盘依据。
CALL add_column_if_missing(
  'crm_opportunity_stage_history',
  'close_type',
  '`close_type` VARCHAR(32) NULL COMMENT ''关闭类型：won赢单，lost输单，invalid无效关闭'' AFTER `actor_user_id`'
);
CALL add_column_if_missing(
  'crm_opportunity_stage_history',
  'close_reason',
  '`close_reason` VARCHAR(255) NULL COMMENT ''关闭原因'' AFTER `close_type`'
);
CALL add_column_if_missing(
  'crm_opportunity_stage_history',
  'close_competitor',
  '`close_competitor` VARCHAR(128) NULL COMMENT ''关闭相关竞品'' AFTER `close_reason`'
);
CALL add_column_if_missing(
  'crm_opportunity_stage_history',
  'close_review',
  '`close_review` VARCHAR(500) NULL COMMENT ''关闭复盘说明'' AFTER `close_competitor`'
);
CALL add_column_if_missing(
  'crm_opportunity_stage_history',
  'close_next_step',
  '`close_next_step` VARCHAR(500) NULL COMMENT ''关闭下一步动作'' AFTER `close_review`'
);

DROP PROCEDURE IF EXISTS add_column_if_missing;
