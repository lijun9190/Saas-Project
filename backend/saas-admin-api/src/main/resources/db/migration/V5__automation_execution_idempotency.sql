ALTER TABLE crm_automation_execution_log
  ADD COLUMN idempotency_key VARCHAR(255) NULL COMMENT '原子幂等键' AFTER target_user_id;

ALTER TABLE crm_automation_execution_log
  ADD UNIQUE KEY uk_tenant_automation_idempotency (tenant_id, idempotency_key);
