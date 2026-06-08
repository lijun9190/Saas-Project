-- 补齐高级报表和客户关系网络结构；只增补字段和表，不清空、不删除业务数据。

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

CALL add_column_if_missing('crm_customer', 'parent_customer_id', '`parent_customer_id` BIGINT NULL COMMENT ''上级客户ID'' AFTER `owner_user_id`');
CALL add_index_if_missing('crm_customer', 'idx_tenant_parent_customer', 'INDEX `idx_tenant_parent_customer` (`tenant_id`, `parent_customer_id`)');

CREATE TABLE IF NOT EXISTS crm_customer_relationship (
  id BIGINT PRIMARY KEY AUTO_INCREMENT COMMENT '客户关系ID',
  tenant_id BIGINT NOT NULL COMMENT '租户ID',
  from_customer_id BIGINT NOT NULL COMMENT '来源客户ID',
  to_customer_id BIGINT NOT NULL COMMENT '目标客户ID',
  relation_type VARCHAR(32) NOT NULL COMMENT '关系类型：partner合作方，competitor竞争方，channel渠道商，supplier供应商，affiliate关联企业',
  remark VARCHAR(255) NULL COMMENT '关系说明',
  created_by_user_id BIGINT NOT NULL COMMENT '创建人用户ID',
  created_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
  INDEX idx_tenant_customer_relation_from (tenant_id, from_customer_id, relation_type),
  INDEX idx_tenant_customer_relation_to (tenant_id, to_customer_id, relation_type)
) COMMENT='CRM客户关系表';

CREATE TABLE IF NOT EXISTS crm_contact_relationship (
  id BIGINT PRIMARY KEY AUTO_INCREMENT COMMENT '联系人关系ID',
  tenant_id BIGINT NOT NULL COMMENT '租户ID',
  customer_id BIGINT NOT NULL COMMENT '客户ID',
  from_contact_id BIGINT NOT NULL COMMENT '来源联系人ID',
  to_contact_id BIGINT NOT NULL COMMENT '目标联系人ID',
  relation_type VARCHAR(32) NOT NULL COMMENT '关系类型：report_to汇报，influence影响，referral推荐，blocker阻碍',
  remark VARCHAR(255) NULL COMMENT '关系说明',
  created_by_user_id BIGINT NOT NULL COMMENT '创建人用户ID',
  created_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
  INDEX idx_tenant_customer_contact_relation (tenant_id, customer_id),
  INDEX idx_tenant_contact_relation_from (tenant_id, from_contact_id),
  INDEX idx_tenant_contact_relation_to (tenant_id, to_contact_id)
) COMMENT='CRM联系人关系表';

CREATE TABLE IF NOT EXISTS crm_report_snapshot (
  id BIGINT PRIMARY KEY AUTO_INCREMENT COMMENT '报表快照ID',
  tenant_id BIGINT NOT NULL COMMENT '租户ID',
  created_by_user_id BIGINT NOT NULL COMMENT '创建人用户ID',
  snapshot_name VARCHAR(128) NOT NULL COMMENT '快照名称',
  report_type VARCHAR(64) NOT NULL COMMENT '报表类型',
  filter_config TEXT NULL COMMENT '筛选配置JSON',
  metric_result_json TEXT NULL COMMENT '指标结果JSON',
  generated_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '生成时间',
  INDEX idx_tenant_snapshot_generated (tenant_id, report_type, generated_at)
) COMMENT='CRM报表快照表';

CREATE TABLE IF NOT EXISTS crm_visit_plan (
  id BIGINT PRIMARY KEY AUTO_INCREMENT COMMENT '拜访计划ID',
  tenant_id BIGINT NOT NULL COMMENT '租户ID',
  customer_id BIGINT NOT NULL COMMENT '客户ID',
  contact_id BIGINT NULL COMMENT '联系人ID',
  owner_user_id BIGINT NOT NULL COMMENT '负责人用户ID',
  planned_at DATETIME NOT NULL COMMENT '计划拜访时间',
  purpose VARCHAR(255) NOT NULL COMMENT '拜访目的',
  visit_status VARCHAR(32) NOT NULL DEFAULT 'planned' COMMENT '拜访状态：planned计划中，checked_in已签到，completed已完成，cancelled已取消',
  created_by_user_id BIGINT NOT NULL COMMENT '创建人用户ID',
  created_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
  updated_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
  INDEX idx_tenant_visit_owner_day (tenant_id, owner_user_id, planned_at),
  INDEX idx_tenant_visit_customer (tenant_id, customer_id, planned_at)
) COMMENT='CRM拜访计划表';

CREATE TABLE IF NOT EXISTS crm_visit_checkin (
  id BIGINT PRIMARY KEY AUTO_INCREMENT COMMENT '拜访签到ID',
  tenant_id BIGINT NOT NULL COMMENT '租户ID',
  visit_plan_id BIGINT NOT NULL COMMENT '拜访计划ID',
  customer_id BIGINT NOT NULL COMMENT '客户ID',
  actor_user_id BIGINT NOT NULL COMMENT '签到人用户ID',
  location_text VARCHAR(255) NOT NULL COMMENT '位置文本',
  longitude VARCHAR(32) NULL COMMENT '经度',
  latitude VARCHAR(32) NULL COMMENT '纬度',
  remark VARCHAR(1000) NULL COMMENT '签到备注',
  attachment_meta TEXT NULL COMMENT '附件元数据JSON',
  checked_in_at DATETIME NOT NULL COMMENT '签到时间',
  created_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
  INDEX idx_tenant_visit_checkin_plan (tenant_id, visit_plan_id, checked_in_at),
  INDEX idx_tenant_visit_checkin_customer (tenant_id, customer_id, checked_in_at)
) COMMENT='CRM拜访签到表';

CALL add_column_if_missing('crm_customer', 'address', '`address` VARCHAR(255) NULL COMMENT ''客户地址'' AFTER `source`');
CALL add_column_if_missing('crm_customer', 'longitude', '`longitude` VARCHAR(32) NULL COMMENT ''经度'' AFTER `address`');
CALL add_column_if_missing('crm_customer', 'latitude', '`latitude` VARCHAR(32) NULL COMMENT ''纬度'' AFTER `longitude`');

CREATE TABLE IF NOT EXISTS crm_visit_result (
  id BIGINT PRIMARY KEY AUTO_INCREMENT COMMENT '拜访结果ID',
  tenant_id BIGINT NOT NULL COMMENT '租户ID',
  visit_plan_id BIGINT NOT NULL COMMENT '拜访计划ID',
  customer_id BIGINT NOT NULL COMMENT '客户ID',
  owner_user_id BIGINT NOT NULL COMMENT '负责人用户ID',
  result_summary VARCHAR(1000) NOT NULL COMMENT '拜访结果摘要',
  customer_feedback VARCHAR(1000) NOT NULL COMMENT '客户反馈',
  next_action VARCHAR(1000) NOT NULL COMMENT '下一步动作',
  next_follow_at DATETIME NULL COMMENT '下次跟进时间',
  created_by_user_id BIGINT NOT NULL COMMENT '创建人用户ID',
  created_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
  INDEX idx_tenant_visit_result_plan (tenant_id, visit_plan_id),
  INDEX idx_tenant_visit_result_customer (tenant_id, customer_id, created_at)
) COMMENT='CRM拜访结果表';

CREATE TABLE IF NOT EXISTS integration_api_key (
  id BIGINT PRIMARY KEY AUTO_INCREMENT COMMENT 'API Key ID',
  tenant_id BIGINT NOT NULL COMMENT '租户ID',
  key_name VARCHAR(128) NOT NULL COMMENT '密钥名称',
  key_hash VARCHAR(128) NOT NULL COMMENT '密钥哈希',
  scope_config VARCHAR(1000) NOT NULL COMMENT '权限范围',
  key_status VARCHAR(32) NOT NULL DEFAULT 'active' COMMENT '状态',
  created_by_user_id BIGINT NOT NULL COMMENT '创建人用户ID',
  last_used_at DATETIME NULL COMMENT '最近使用时间',
  created_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
  UNIQUE KEY uk_api_key_hash (key_hash),
  INDEX idx_tenant_api_key (tenant_id, key_status)
) COMMENT='集成API密钥表';

CREATE TABLE IF NOT EXISTS integration_api_usage_log (
  id BIGINT PRIMARY KEY AUTO_INCREMENT COMMENT 'API调用日志ID',
  tenant_id BIGINT NOT NULL COMMENT '租户ID',
  api_key_id BIGINT NOT NULL COMMENT 'API Key ID',
  request_path VARCHAR(255) NOT NULL COMMENT '请求路径',
  status_code INT NOT NULL COMMENT '响应状态',
  duration_ms BIGINT NOT NULL DEFAULT 0 COMMENT '耗时毫秒',
  error_message VARCHAR(500) NULL COMMENT '脱敏错误信息',
  created_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
  INDEX idx_tenant_api_usage (tenant_id, api_key_id, created_at)
) COMMENT='集成API调用日志表';

CREATE TABLE IF NOT EXISTS integration_webhook_subscription (
  id BIGINT PRIMARY KEY AUTO_INCREMENT COMMENT 'Webhook订阅ID',
  tenant_id BIGINT NOT NULL COMMENT '租户ID',
  subscription_name VARCHAR(128) NOT NULL COMMENT '订阅名称',
  event_code VARCHAR(64) NOT NULL COMMENT '事件编码',
  target_url VARCHAR(255) NOT NULL COMMENT '目标地址',
  subscription_status VARCHAR(32) NOT NULL DEFAULT 'active' COMMENT '状态',
  created_by_user_id BIGINT NOT NULL COMMENT '创建人用户ID',
  created_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
  INDEX idx_tenant_webhook_event (tenant_id, event_code, subscription_status)
) COMMENT='集成Webhook订阅表';

CREATE TABLE IF NOT EXISTS integration_webhook_delivery_log (
  id BIGINT PRIMARY KEY AUTO_INCREMENT COMMENT 'Webhook投递日志ID',
  tenant_id BIGINT NOT NULL COMMENT '租户ID',
  subscription_id BIGINT NOT NULL COMMENT '订阅ID',
  event_code VARCHAR(64) NOT NULL COMMENT '事件编码',
  object_id BIGINT NULL COMMENT '业务对象ID',
  payload_json TEXT NULL COMMENT '投递载荷JSON',
  delivery_status VARCHAR(32) NOT NULL DEFAULT 'pending' COMMENT '投递状态',
  failure_reason VARCHAR(500) NULL COMMENT '失败原因',
  created_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
  INDEX idx_tenant_webhook_delivery (tenant_id, event_code, created_at)
) COMMENT='集成Webhook投递日志表';

DROP PROCEDURE IF EXISTS add_index_if_missing;
DROP PROCEDURE IF EXISTS add_column_if_missing;
