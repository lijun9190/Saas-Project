-- 新增站内 Campaign 对象表。
-- 执行边界：本脚本只创建缺失表，不删除、不清空、不覆盖已有业务数据。

CREATE TABLE IF NOT EXISTS crm_campaign (
  id BIGINT PRIMARY KEY AUTO_INCREMENT COMMENT '活动ID',
  tenant_id BIGINT NOT NULL COMMENT '租户ID',
  campaign_code VARCHAR(64) NOT NULL COMMENT '活动编码',
  campaign_name VARCHAR(128) NOT NULL COMMENT '活动名称',
  source VARCHAR(64) NULL COMMENT '来源分类',
  channel VARCHAR(64) NULL COMMENT '获客渠道',
  batch_code VARCHAR(64) NULL COMMENT '活动批次编码',
  owner_user_id BIGINT NULL COMMENT '负责人用户ID',
  budget_cent BIGINT NOT NULL DEFAULT 0 COMMENT '预算金额(分)',
  budget_type VARCHAR(32) NOT NULL DEFAULT 'manual' COMMENT '预算口径',
  status VARCHAR(32) NOT NULL DEFAULT 'draft' COMMENT '状态',
  start_at DATETIME NULL COMMENT '开始时间',
  end_at DATETIME NULL COMMENT '结束时间',
  remark VARCHAR(500) NULL COMMENT '活动备注',
  created_by_user_id BIGINT NOT NULL COMMENT '创建人用户ID',
  created_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
  updated_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
  UNIQUE KEY uk_campaign_tenant_code (tenant_id, campaign_code),
  INDEX idx_campaign_tenant_status (tenant_id, status, start_at),
  INDEX idx_campaign_tenant_owner (tenant_id, owner_user_id, status),
  INDEX idx_campaign_tenant_batch (tenant_id, batch_code, status),
  INDEX idx_campaign_tenant_channel (tenant_id, channel, status)
) COMMENT='CRM营销活动表';
