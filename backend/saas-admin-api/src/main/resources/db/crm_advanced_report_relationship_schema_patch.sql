-- 补齐高级报表和客户关系网络结构；只增补字段和表，不清空、不删除业务数据。

ALTER TABLE crm_customer
  ADD COLUMN parent_customer_id BIGINT NULL COMMENT '上级客户ID' AFTER owner_user_id,
  ADD INDEX idx_tenant_parent_customer (tenant_id, parent_customer_id);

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
