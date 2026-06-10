-- 新增销售区域、线索队列和队列成员容量表。
-- 执行边界：本脚本只创建缺失表，不删除、不清空、不覆盖已有业务数据。

CREATE TABLE IF NOT EXISTS crm_sales_region (
  id BIGINT PRIMARY KEY AUTO_INCREMENT COMMENT '销售区域ID',
  tenant_id BIGINT NOT NULL COMMENT '租户ID',
  region_code VARCHAR(64) NOT NULL COMMENT '区域编码',
  region_name VARCHAR(128) NOT NULL COMMENT '区域名称',
  owner_user_id BIGINT NULL COMMENT '区域负责人用户ID',
  status VARCHAR(32) NOT NULL DEFAULT 'active' COMMENT '状态：active启用，disabled停用',
  remark VARCHAR(500) NULL COMMENT '区域备注',
  created_by_user_id BIGINT NOT NULL COMMENT '创建人用户ID',
  created_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
  updated_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
  UNIQUE KEY uk_sales_region_tenant_code (tenant_id, region_code),
  INDEX idx_sales_region_tenant_status (tenant_id, status),
  INDEX idx_sales_region_tenant_owner (tenant_id, owner_user_id, status)
) COMMENT='CRM销售区域表';

CREATE TABLE IF NOT EXISTS crm_lead_queue (
  id BIGINT PRIMARY KEY AUTO_INCREMENT COMMENT '线索队列ID',
  tenant_id BIGINT NOT NULL COMMENT '租户ID',
  queue_code VARCHAR(64) NOT NULL COMMENT '队列编码',
  queue_name VARCHAR(128) NOT NULL COMMENT '队列名称',
  region_id BIGINT NULL COMMENT '所属销售区域ID',
  object_scope VARCHAR(32) NOT NULL DEFAULT 'lead' COMMENT '适用对象：lead线索，customer客户',
  priority INT NOT NULL DEFAULT 100 COMMENT '规则优先级，数字越小越优先',
  default_capacity INT NOT NULL DEFAULT 50 COMMENT '默认成员容量',
  claim_limit INT NOT NULL DEFAULT 20 COMMENT '单成员领取上限',
  status VARCHAR(32) NOT NULL DEFAULT 'active' COMMENT '状态：active启用，disabled停用',
  remark VARCHAR(500) NULL COMMENT '队列备注',
  created_by_user_id BIGINT NOT NULL COMMENT '创建人用户ID',
  created_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
  updated_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
  UNIQUE KEY uk_lead_queue_tenant_code (tenant_id, queue_code),
  INDEX idx_lead_queue_tenant_status_priority (tenant_id, status, priority),
  INDEX idx_lead_queue_tenant_region (tenant_id, region_id, status)
) COMMENT='CRM线索队列表';

CREATE TABLE IF NOT EXISTS crm_queue_member (
  id BIGINT PRIMARY KEY AUTO_INCREMENT COMMENT '队列成员ID',
  tenant_id BIGINT NOT NULL COMMENT '租户ID',
  queue_id BIGINT NOT NULL COMMENT '队列ID',
  member_user_id BIGINT NOT NULL COMMENT '成员用户ID',
  capacity INT NOT NULL DEFAULT 50 COMMENT '成员容量上限',
  current_load INT NOT NULL DEFAULT 0 COMMENT '当前分配负载',
  round_robin_weight INT NOT NULL DEFAULT 1 COMMENT '轮询权重',
  status VARCHAR(32) NOT NULL DEFAULT 'active' COMMENT '状态：active启用，disabled停用',
  created_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
  updated_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
  UNIQUE KEY uk_queue_member_tenant_user (tenant_id, queue_id, member_user_id),
  INDEX idx_queue_member_tenant_user (tenant_id, member_user_id, status),
  INDEX idx_queue_member_tenant_queue (tenant_id, queue_id, status)
) COMMENT='CRM队列成员容量表';
