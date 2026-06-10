ALTER TABLE crm_lead
  MODIFY COLUMN owner_user_id BIGINT NULL COMMENT '负责人用户ID';

ALTER TABLE crm_customer
  MODIFY COLUMN owner_user_id BIGINT NULL COMMENT '负责人用户ID';

ALTER TABLE crm_lead_assignment_history
  MODIFY COLUMN to_owner_user_id BIGINT NULL COMMENT '新负责人用户ID';

ALTER TABLE crm_customer_owner_history
  MODIFY COLUMN to_owner_user_id BIGINT NULL COMMENT '新负责人用户ID';
