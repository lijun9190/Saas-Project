ALTER TABLE crm_contact
  ADD COLUMN decision_role VARCHAR(32) NULL COMMENT '决策角色' AFTER email,
  ADD COLUMN decision_relation VARCHAR(64) NULL COMMENT '决策关系' AFTER decision_role,
  ADD COLUMN influence_level VARCHAR(32) NULL COMMENT '影响力等级' AFTER decision_relation,
  ADD COLUMN is_key_contact TINYINT(1) NOT NULL DEFAULT 0 COMMENT '是否关键联系人' AFTER influence_level,
  ADD COLUMN department VARCHAR(64) NULL COMMENT '所属部门' AFTER is_key_contact,
  ADD COLUMN remark VARCHAR(255) NULL COMMENT '联系人备注' AFTER department;
