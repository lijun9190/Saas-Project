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

CALL add_column_if_missing('crm_user_view_preference', 'sort_config', '`sort_config` TEXT NULL COMMENT ''排序配置JSON''');
CALL add_column_if_missing('crm_user_view_preference', 'column_width_config', '`column_width_config` TEXT NULL COMMENT ''列宽配置JSON''');
CALL add_column_if_missing('crm_user_view_preference', 'shared', '`shared` TINYINT(1) NOT NULL DEFAULT 0 COMMENT ''是否团队共享''');
CALL add_index_if_missing('crm_user_view_preference', 'idx_tenant_object_shared', 'INDEX `idx_tenant_object_shared` (`tenant_id`, `object_type`, `shared`)');

CREATE TABLE IF NOT EXISTS crm_industry_template (
  id BIGINT PRIMARY KEY AUTO_INCREMENT COMMENT '行业模板ID',
  template_code VARCHAR(64) NOT NULL COMMENT '模板编码',
  template_name VARCHAR(128) NOT NULL COMMENT '模板名称',
  template_category VARCHAR(64) NOT NULL COMMENT '模板分类',
  field_config TEXT NOT NULL COMMENT '字段配置JSON',
  layout_config TEXT NOT NULL COMMENT '布局配置JSON',
  sales_stage_config TEXT NOT NULL COMMENT '销售阶段配置JSON',
  automation_config TEXT NOT NULL COMMENT '自动化示例配置JSON',
  created_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
  updated_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
  UNIQUE KEY uk_industry_template_code (template_code)
) COMMENT='CRM行业模板表';

CREATE TABLE IF NOT EXISTS crm_report_view (
  id BIGINT PRIMARY KEY AUTO_INCREMENT COMMENT '报表视图ID',
  tenant_id BIGINT NOT NULL COMMENT '租户ID',
  user_id BIGINT NOT NULL COMMENT '用户ID',
  view_name VARCHAR(128) NOT NULL COMMENT '视图名称',
  report_type VARCHAR(64) NOT NULL COMMENT '报表类型',
  chart_type VARCHAR(32) NOT NULL COMMENT '图表类型',
  filter_config TEXT NULL COMMENT '筛选配置JSON',
  group_config TEXT NULL COMMENT '分组配置JSON',
  sort_config TEXT NULL COMMENT '排序配置JSON',
  field_config TEXT NULL COMMENT '字段偏好JSON',
  shared TINYINT(1) NOT NULL DEFAULT 0 COMMENT '是否团队共享',
  created_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
  updated_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
  INDEX idx_tenant_report_view (tenant_id, user_id, report_type),
  INDEX idx_tenant_report_shared (tenant_id, shared)
) COMMENT='CRM报表视图表';

CREATE TABLE IF NOT EXISTS crm_report_metric (
  id BIGINT PRIMARY KEY AUTO_INCREMENT COMMENT '报表指标ID',
  tenant_id BIGINT NOT NULL COMMENT '租户ID',
  metric_name VARCHAR(128) NOT NULL COMMENT '指标名称',
  object_type VARCHAR(32) NOT NULL COMMENT '指标对象类型',
  calc_type VARCHAR(32) NOT NULL COMMENT '计算类型',
  field_code VARCHAR(128) NOT NULL COMMENT '指标字段编码',
  filter_config TEXT NULL COMMENT '筛选配置JSON',
  created_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
  updated_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
  INDEX idx_tenant_metric_object (tenant_id, object_type, calc_type)
) COMMENT='CRM报表指标配置表';

DROP PROCEDURE IF EXISTS add_index_if_missing;
DROP PROCEDURE IF EXISTS add_column_if_missing;
