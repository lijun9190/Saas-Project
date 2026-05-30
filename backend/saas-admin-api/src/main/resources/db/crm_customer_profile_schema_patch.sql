ALTER TABLE crm_customer
  ADD COLUMN industry VARCHAR(64) NULL COMMENT '客户行业' AFTER priority,
  ADD COLUMN region VARCHAR(64) NULL COMMENT '客户地区' AFTER industry,
  ADD COLUMN company_size VARCHAR(64) NULL COMMENT '客户规模' AFTER region,
  ADD COLUMN customer_type VARCHAR(32) NULL COMMENT '客户类型' AFTER company_size,
  ADD COLUMN lifecycle_stage VARCHAR(32) NULL COMMENT '生命周期阶段' AFTER customer_type,
  ADD COLUMN source VARCHAR(64) NULL COMMENT '客户来源' AFTER lifecycle_stage,
  ADD COLUMN last_deal_at DATETIME NULL COMMENT '最近成交时间' AFTER source,
  ADD COLUMN health_status VARCHAR(32) NULL COMMENT '客户健康状态' AFTER last_deal_at,
  ADD INDEX idx_tenant_lifecycle (tenant_id, lifecycle_stage);
