ALTER TABLE crm_automation_rule
  ADD COLUMN trigger_config TEXT NULL COMMENT '触发器配置JSON' AFTER trigger_type,
  ADD COLUMN condition_config TEXT NULL COMMENT '条件配置JSON' AFTER trigger_config,
  ADD COLUMN action_config TEXT NULL COMMENT '动作配置JSON' AFTER action_type,
  ADD COLUMN enabled TINYINT(1) NOT NULL DEFAULT 1 COMMENT '是否启用' AFTER action_config,
  ADD COLUMN priority INT NOT NULL DEFAULT 100 COMMENT '执行优先级' AFTER enabled,
  ADD COLUMN repeat_protect_key VARCHAR(128) NULL COMMENT '重复保护键' AFTER priority,
  ADD INDEX idx_tenant_enabled_priority (tenant_id, enabled, priority);
