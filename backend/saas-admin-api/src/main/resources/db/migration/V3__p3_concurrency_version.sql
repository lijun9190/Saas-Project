ALTER TABLE crm_customer ADD COLUMN concurrency_version INT NOT NULL DEFAULT 1 COMMENT '并发控制版本';
ALTER TABLE crm_lead ADD COLUMN concurrency_version INT NOT NULL DEFAULT 1 COMMENT '并发控制版本';
ALTER TABLE crm_opportunity ADD COLUMN concurrency_version INT NOT NULL DEFAULT 1 COMMENT '并发控制版本';
ALTER TABLE crm_quote ADD COLUMN concurrency_version INT NOT NULL DEFAULT 1 COMMENT '并发控制版本';
ALTER TABLE crm_contract ADD COLUMN concurrency_version INT NOT NULL DEFAULT 1 COMMENT '并发控制版本';
ALTER TABLE crm_approval_instance ADD COLUMN concurrency_version INT NOT NULL DEFAULT 1 COMMENT '并发控制版本';

CREATE UNIQUE INDEX uk_quote_opportunity_version
  ON crm_quote (tenant_id, opportunity_id, version_no);
CREATE UNIQUE INDEX uk_contract_source_version
  ON crm_contract (tenant_id, source_contract_id, version_no);
