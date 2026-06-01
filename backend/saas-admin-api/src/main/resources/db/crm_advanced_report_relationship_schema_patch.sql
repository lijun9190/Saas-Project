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
