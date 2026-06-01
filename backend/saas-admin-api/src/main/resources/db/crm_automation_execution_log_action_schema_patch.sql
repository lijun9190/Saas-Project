ALTER TABLE crm_automation_execution_log
  ADD COLUMN action_type VARCHAR(64) NULL COMMENT '动作类型' AFTER trigger_type,
  ADD COLUMN object_type VARCHAR(32) NULL COMMENT '对象类型' AFTER action_type,
  ADD COLUMN object_id BIGINT NULL COMMENT '对象ID' AFTER object_type,
  ADD COLUMN target_user_id BIGINT NULL COMMENT '动作目标用户ID' AFTER object_id,
  ADD INDEX idx_tenant_action_object (tenant_id, rule_code, action_type, object_type, object_id, target_user_id, executed_at);
