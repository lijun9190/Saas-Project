-- 为旧库支付回调增加数据库唯一约束；如存在历史重复数据，DDL 会安全失败并要求先人工核对，不自动删除记录。
DROP PROCEDURE IF EXISTS add_index_if_missing;

DELIMITER //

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

CALL add_index_if_missing(
  'billing_payment_callback',
  'uk_callback_key',
  'UNIQUE INDEX `uk_callback_key` (`callback_key`)'
);
CALL add_index_if_missing(
  'billing_payment_callback',
  'uk_payment_provider_trade',
  'UNIQUE INDEX `uk_payment_provider_trade` (`channel`, `provider_trade_no`)'
);

DROP PROCEDURE IF EXISTS add_index_if_missing;
