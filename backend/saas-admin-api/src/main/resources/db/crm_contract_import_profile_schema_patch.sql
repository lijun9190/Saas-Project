ALTER TABLE crm_contract
  ADD COLUMN contract_type VARCHAR(32) NULL COMMENT '合同类型编码' AFTER contract_name,
  ADD COLUMN owner_user_id BIGINT NOT NULL DEFAULT 0 COMMENT '负责人用户ID' AFTER contract_status,
  ADD COLUMN remark VARCHAR(500) NULL COMMENT '合同备注' AFTER owner_user_id;
