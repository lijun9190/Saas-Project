ALTER TABLE crm_opportunity
  ADD COLUMN source VARCHAR(64) NULL COMMENT '商机来源编码' AFTER suggestion_reason,
  ADD COLUMN remark VARCHAR(500) NULL COMMENT '商机备注' AFTER source;
