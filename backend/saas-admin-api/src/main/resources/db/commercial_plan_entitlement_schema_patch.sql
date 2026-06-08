-- 正式商用套餐与权益模型补丁，只补齐套餐基线字段和套餐权益定义表。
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

CALL add_column_if_missing('billing_plan', 'description', '`description` VARCHAR(500) NULL COMMENT ''套餐说明''');
CALL add_column_if_missing('billing_plan', 'status', '`status` VARCHAR(32) NOT NULL DEFAULT ''active'' COMMENT ''套餐状态：active启用，inactive停用，archived归档''');
CALL add_column_if_missing('billing_plan', 'billing_cycle', '`billing_cycle` VARCHAR(32) NOT NULL DEFAULT ''monthly'' COMMENT ''适用周期：monthly月付，yearly年付，trial试用''');
CALL add_column_if_missing('billing_plan', 'price_mode', '`price_mode` VARCHAR(32) NOT NULL DEFAULT ''fixed'' COMMENT ''价格口径：fixed固定价，negotiated商务议价，free免费''');
CALL add_column_if_missing('billing_plan', 'sort_order', '`sort_order` INT NOT NULL DEFAULT 0 COMMENT ''展示排序''');
CALL add_index_if_missing('billing_plan', 'idx_billing_plan_status_sort', 'INDEX `idx_billing_plan_status_sort` (`status`, `sort_order`)');

CREATE TABLE IF NOT EXISTS billing_plan_entitlement (
  id BIGINT PRIMARY KEY AUTO_INCREMENT COMMENT '权益定义ID',
  plan_code VARCHAR(32) NOT NULL COMMENT '套餐编码',
  entitlement_code VARCHAR(64) NOT NULL COMMENT '权益编码',
  entitlement_name VARCHAR(128) NOT NULL COMMENT '权益名称',
  entitlement_type VARCHAR(32) NOT NULL COMMENT '权益类型：feature功能，quantity数量，usage用量',
  enabled TINYINT(1) NOT NULL DEFAULT 1 COMMENT '是否启用',
  limit_value INT NULL COMMENT '权益限制值，功能权益可为空',
  unit VARCHAR(32) NULL COMMENT '权益单位',
  allow_overage TINYINT(1) NOT NULL DEFAULT 0 COMMENT '是否允许超限',
  display_order INT NOT NULL DEFAULT 0 COMMENT '展示排序',
  created_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
  updated_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
  UNIQUE KEY uk_plan_entitlement (plan_code, entitlement_code),
  INDEX idx_plan_entitlement_type (plan_code, entitlement_type, display_order)
) COMMENT='套餐权益定义表';

DROP PROCEDURE IF EXISTS add_index_if_missing;
DROP PROCEDURE IF EXISTS add_column_if_missing;
