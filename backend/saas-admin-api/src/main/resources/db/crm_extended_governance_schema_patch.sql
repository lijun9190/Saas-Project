-- 补齐 CRM 扩展治理结构，供旧测试库升级到当前销售后台模型。
-- 执行边界：本脚本只新增缺失表和缺失字段，不清空、不删除业务数据。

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

-- 成员销售目标周期字段用于月、季、年目标统一筛选，缺失时销售工作台目标接口会查询失败。
CALL add_column_if_missing(
  'crm_member_sales_target',
  'target_period_type',
  '`target_period_type` VARCHAR(16) NOT NULL DEFAULT ''month'' COMMENT ''目标周期类型：month月，quarter季，year年'' AFTER `target_month`'
);
CALL add_column_if_missing(
  'crm_member_sales_target',
  'target_period_key',
  '`target_period_key` VARCHAR(16) NOT NULL DEFAULT '''' COMMENT ''目标周期键'' AFTER `target_period_type`'
);

-- 输单复盘字段支撑商机详情、销售流程和重点客户侧边信息统一读取。
CALL add_column_if_missing(
  'crm_opportunity',
  'lost_competitor',
  '`lost_competitor` VARCHAR(128) NULL COMMENT ''输单竞争对手'' AFTER `loss_reason`'
);
CALL add_column_if_missing(
  'crm_opportunity',
  'lost_review',
  '`lost_review` VARCHAR(500) NULL COMMENT ''输单复盘说明'' AFTER `lost_competitor`'
);
CALL add_column_if_missing(
  'crm_opportunity',
  'lost_next_step',
  '`lost_next_step` VARCHAR(500) NULL COMMENT ''输单下一步建议'' AFTER `lost_review`'
);

CREATE TABLE IF NOT EXISTS crm_customer_collaborator (
  id BIGINT PRIMARY KEY AUTO_INCREMENT COMMENT '协作人ID',
  tenant_id BIGINT NOT NULL COMMENT '租户ID',
  customer_id BIGINT NOT NULL COMMENT '客户ID',
  user_id BIGINT NOT NULL COMMENT '协作成员用户ID',
  permission VARCHAR(32) NOT NULL DEFAULT 'read' COMMENT '协作权限：read查看，follow跟进',
  status VARCHAR(32) NOT NULL DEFAULT 'active' COMMENT '状态：active有效，inactive停用',
  created_by BIGINT NOT NULL COMMENT '创建人用户ID',
  created_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
  UNIQUE KEY uk_customer_collaborator (tenant_id, customer_id, user_id),
  INDEX idx_tenant_customer_collaborator (tenant_id, customer_id, status),
  INDEX idx_tenant_collaborator_user (tenant_id, user_id, status)
) COMMENT='客户协作人表';

CALL add_column_if_missing('tenant_department', 'manager_user_id', '`manager_user_id` BIGINT NULL COMMENT ''部门负责人用户ID''');
CALL add_column_if_missing('tenant_department', 'sort_order', '`sort_order` INT NOT NULL DEFAULT 0 COMMENT ''排序号''');
CALL add_column_if_missing('tenant_department', 'updated_at', '`updated_at` DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT ''更新时间''');
CALL add_index_if_missing('tenant_department', 'idx_tenant_manager', 'INDEX `idx_tenant_manager` (`tenant_id`, `manager_user_id`)');
CALL add_index_if_missing('tenant_department', 'idx_tenant_sort', 'INDEX `idx_tenant_sort` (`tenant_id`, `sort_order`)');

CREATE TABLE IF NOT EXISTS crm_object_sharing (
  id BIGINT PRIMARY KEY AUTO_INCREMENT COMMENT '协作关系ID',
  tenant_id BIGINT NOT NULL COMMENT '租户ID',
  object_type VARCHAR(32) NOT NULL COMMENT '对象类型：customer客户，opportunity商机，contract合同，ticket工单',
  object_id BIGINT NOT NULL COMMENT '对象ID',
  shared_user_id BIGINT NOT NULL COMMENT '协作成员用户ID',
  permission VARCHAR(32) NOT NULL DEFAULT 'read' COMMENT '协作权限：read查看，follow跟进，edit编辑',
  status VARCHAR(32) NOT NULL DEFAULT 'active' COMMENT '状态：active有效，inactive停用',
  created_by BIGINT NOT NULL COMMENT '创建人用户ID',
  created_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
  updated_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
  UNIQUE KEY uk_tenant_object_shared_user (tenant_id, object_type, object_id, shared_user_id),
  INDEX idx_tenant_shared_user (tenant_id, shared_user_id, object_type, status),
  INDEX idx_tenant_object_sharing (tenant_id, object_type, object_id, status)
) COMMENT='CRM对象协作人表';

CREATE TABLE IF NOT EXISTS crm_custom_field_definition (
  id BIGINT PRIMARY KEY AUTO_INCREMENT COMMENT '字段定义ID',
  tenant_id BIGINT NOT NULL COMMENT '租户ID',
  object_type VARCHAR(32) NOT NULL COMMENT '对象类型：customer客户，lead线索，opportunity商机',
  field_code VARCHAR(64) NOT NULL COMMENT '字段编码',
  field_name VARCHAR(128) NOT NULL COMMENT '字段名称',
  field_type VARCHAR(32) NOT NULL COMMENT '字段类型：text文本，number数字，date日期，select单选',
  option_config VARCHAR(1000) NULL COMMENT '选项配置',
  status VARCHAR(32) NOT NULL DEFAULT 'active' COMMENT '状态',
  created_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
  updated_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
  UNIQUE KEY uk_tenant_object_field (tenant_id, object_type, field_code),
  INDEX idx_tenant_object_status (tenant_id, object_type, status)
) COMMENT='CRM自定义字段定义表';

CREATE TABLE IF NOT EXISTS crm_custom_field_value (
  id BIGINT PRIMARY KEY AUTO_INCREMENT COMMENT '字段值ID',
  tenant_id BIGINT NOT NULL COMMENT '租户ID',
  object_type VARCHAR(32) NOT NULL COMMENT '对象类型',
  object_id BIGINT NOT NULL COMMENT '对象ID',
  field_definition_id BIGINT NOT NULL COMMENT '字段定义ID',
  field_code VARCHAR(64) NOT NULL COMMENT '字段编码',
  field_value VARCHAR(2000) NULL COMMENT '字段值',
  created_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
  updated_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
  UNIQUE KEY uk_tenant_object_field_value (tenant_id, object_type, object_id, field_definition_id),
  INDEX idx_tenant_object (tenant_id, object_type, object_id)
) COMMENT='CRM自定义字段值表';

CREATE TABLE IF NOT EXISTS crm_tag (
  id BIGINT PRIMARY KEY AUTO_INCREMENT COMMENT '标签ID',
  tenant_id BIGINT NOT NULL COMMENT '租户ID',
  tag_name VARCHAR(64) NOT NULL COMMENT '标签名称',
  color VARCHAR(32) NULL COMMENT '标签颜色',
  status VARCHAR(32) NOT NULL DEFAULT 'active' COMMENT '状态：active启用，deleted已删除',
  created_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
  updated_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
  UNIQUE KEY uk_tenant_tag_name (tenant_id, tag_name),
  INDEX idx_tenant_tag_status (tenant_id, status)
) COMMENT='CRM标签表';

CREATE TABLE IF NOT EXISTS crm_object_tag (
  id BIGINT PRIMARY KEY AUTO_INCREMENT COMMENT '对象标签关系ID',
  tenant_id BIGINT NOT NULL COMMENT '租户ID',
  object_type VARCHAR(32) NOT NULL COMMENT '对象类型：customer客户，lead线索，opportunity商机',
  object_id BIGINT NOT NULL COMMENT '对象ID',
  tag_id BIGINT NOT NULL COMMENT '标签ID',
  actor_user_id BIGINT NULL COMMENT '操作人用户ID',
  created_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
  UNIQUE KEY uk_tenant_object_tag (tenant_id, object_type, object_id, tag_id),
  INDEX idx_tenant_tag_object (tenant_id, tag_id, object_type),
  INDEX idx_tenant_object (tenant_id, object_type, object_id)
) COMMENT='CRM对象标签关系表';

CREATE TABLE IF NOT EXISTS crm_user_view_preference (
  id BIGINT PRIMARY KEY AUTO_INCREMENT COMMENT '视图偏好ID',
  tenant_id BIGINT NOT NULL COMMENT '租户ID',
  user_id BIGINT NOT NULL COMMENT '用户ID',
  object_type VARCHAR(32) NOT NULL COMMENT '对象类型',
  view_name VARCHAR(64) NOT NULL COMMENT '视图名称',
  filter_config TEXT NULL COMMENT '筛选配置JSON',
  column_config TEXT NULL COMMENT '列配置JSON',
  created_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
  updated_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
  UNIQUE KEY uk_tenant_user_object_view (tenant_id, user_id, object_type, view_name),
  INDEX idx_tenant_user_object (tenant_id, user_id, object_type)
) COMMENT='CRM用户视图偏好表';

CREATE TABLE IF NOT EXISTS crm_recycle_bin_record (
  id BIGINT PRIMARY KEY AUTO_INCREMENT COMMENT '回收站记录ID',
  tenant_id BIGINT NOT NULL COMMENT '租户ID',
  object_type VARCHAR(32) NOT NULL COMMENT '对象类型',
  object_id BIGINT NOT NULL COMMENT '对象ID',
  snapshot_json TEXT NULL COMMENT '对象快照JSON',
  status VARCHAR(32) NOT NULL DEFAULT 'deleted' COMMENT '状态：deleted已删除，restored已恢复',
  deleted_by BIGINT NOT NULL COMMENT '删除人用户ID',
  restored_by BIGINT NULL COMMENT '恢复人用户ID',
  deleted_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '删除时间',
  restored_at DATETIME NULL COMMENT '恢复时间',
  INDEX idx_tenant_status_deleted (tenant_id, status, deleted_at),
  INDEX idx_tenant_object (tenant_id, object_type, object_id)
) COMMENT='CRM回收站记录表';

CREATE TABLE IF NOT EXISTS platform_usage_event (
  id BIGINT PRIMARY KEY AUTO_INCREMENT COMMENT '使用事件ID',
  tenant_id BIGINT NOT NULL COMMENT '租户ID',
  feature_code VARCHAR(128) NOT NULL COMMENT '功能编码',
  usage_count INT NOT NULL DEFAULT 1 COMMENT '使用次数',
  occurred_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '发生时间',
  INDEX idx_tenant_feature_occurred (tenant_id, feature_code, occurred_at),
  INDEX idx_feature_occurred (feature_code, occurred_at)
) COMMENT='平台功能使用事件表';

DROP PROCEDURE IF EXISTS add_index_if_missing;
DROP PROCEDURE IF EXISTS add_column_if_missing;
