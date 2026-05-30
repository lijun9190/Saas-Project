-- CRM 销售流程配置结构补丁脚本
-- 使用范围：仅用于测试库、内测库或受控升级库，补齐销售管道、销售阶段、输单原因和商机管道字段。
-- 执行边界：本脚本只创建缺失表和缺失字段，不删除数据、不清空数据、不写入真实账号或连接信息。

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

CREATE TABLE IF NOT EXISTS crm_sales_pipeline (
  id BIGINT PRIMARY KEY AUTO_INCREMENT COMMENT '管道ID',
  tenant_id BIGINT NOT NULL COMMENT '租户ID',
  pipeline_code VARCHAR(64) NOT NULL COMMENT '管道编码',
  pipeline_name VARCHAR(128) NOT NULL COMMENT '管道名称',
  status VARCHAR(32) NOT NULL DEFAULT 'active' COMMENT '状态',
  created_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
  updated_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
  UNIQUE KEY uk_tenant_pipeline (tenant_id, pipeline_code),
  INDEX idx_tenant_pipeline_status (tenant_id, status)
) COMMENT='租户销售管道表';

CREATE TABLE IF NOT EXISTS crm_sales_stage (
  id BIGINT PRIMARY KEY AUTO_INCREMENT COMMENT '阶段ID',
  tenant_id BIGINT NOT NULL COMMENT '租户ID',
  pipeline_code VARCHAR(64) NOT NULL COMMENT '管道编码',
  stage_code VARCHAR(64) NOT NULL COMMENT '阶段编码',
  stage_name VARCHAR(64) NOT NULL COMMENT '阶段名称',
  stage_type VARCHAR(32) NOT NULL DEFAULT 'open' COMMENT '阶段类型：open推进中，won赢单，lost输单',
  win_probability INT NOT NULL DEFAULT 0 COMMENT '阶段赢率百分比',
  stay_limit_days INT NOT NULL DEFAULT 14 COMMENT '建议停留天数',
  required_fields VARCHAR(255) NOT NULL DEFAULT '' COMMENT '阶段推进必填字段',
  sort_order INT NOT NULL DEFAULT 0 COMMENT '阶段排序',
  status VARCHAR(32) NOT NULL DEFAULT 'active' COMMENT '状态',
  created_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
  updated_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
  UNIQUE KEY uk_tenant_pipeline_stage (tenant_id, pipeline_code, stage_code),
  INDEX idx_tenant_pipeline_sort (tenant_id, pipeline_code, sort_order)
) COMMENT='租户销售阶段表';

CREATE TABLE IF NOT EXISTS crm_loss_reason (
  id BIGINT PRIMARY KEY AUTO_INCREMENT COMMENT '原因ID',
  tenant_id BIGINT NOT NULL COMMENT '租户ID',
  reason_code VARCHAR(64) NOT NULL COMMENT '输单原因编码',
  reason_name VARCHAR(128) NOT NULL COMMENT '输单原因名称',
  sort_order INT NOT NULL DEFAULT 0 COMMENT '原因排序',
  status VARCHAR(32) NOT NULL DEFAULT 'active' COMMENT '状态',
  created_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
  updated_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
  UNIQUE KEY uk_tenant_loss_reason (tenant_id, reason_code),
  INDEX idx_tenant_loss_reason_sort (tenant_id, sort_order)
) COMMENT='租户输单原因表';

CALL add_column_if_missing(
  'crm_sales_stage',
  'stay_limit_days',
  '`stay_limit_days` INT NOT NULL DEFAULT 14 COMMENT ''建议停留天数'' AFTER `win_probability`'
);

CALL add_column_if_missing(
  'crm_sales_stage',
  'required_fields',
  '`required_fields` VARCHAR(255) NOT NULL DEFAULT '''' COMMENT ''阶段推进必填字段'' AFTER `stay_limit_days`'
);

CALL add_column_if_missing(
  'crm_opportunity',
  'pipeline_code',
  '`pipeline_code` VARCHAR(64) NOT NULL DEFAULT ''default'' COMMENT ''销售管道编码'' AFTER `amount_cent`'
);

DROP PROCEDURE IF EXISTS add_column_if_missing;
