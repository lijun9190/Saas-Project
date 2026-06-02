ALTER TABLE crm_opportunity
  ADD COLUMN source_contract_id BIGINT NULL COMMENT '续约来源合同ID' AFTER lost_next_step,
  ADD COLUMN source_customer_id BIGINT NULL COMMENT '续约来源客户ID' AFTER source_contract_id,
  ADD COLUMN suggestion_reason VARCHAR(255) NULL COMMENT '续约商机建议原因' AFTER source_customer_id,
  ADD INDEX idx_tenant_source_contract (tenant_id, source_contract_id);
