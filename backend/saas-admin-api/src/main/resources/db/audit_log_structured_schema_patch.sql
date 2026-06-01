-- 补齐审计日志结构化对象和风险等级字段，供旧库升级到当前审计模型。
ALTER TABLE audit_log
  ADD COLUMN object_type VARCHAR(32) NULL COMMENT '审计对象类型' AFTER action,
  ADD COLUMN object_id BIGINT NULL COMMENT '审计对象ID' AFTER object_type,
  ADD COLUMN risk_level VARCHAR(16) NOT NULL DEFAULT 'normal' COMMENT '风险等级：normal普通，high高风险' AFTER object_id,
  ADD INDEX idx_audit_object (tenant_id, object_type, object_id, created_at),
  ADD INDEX idx_audit_actor_time (tenant_id, actor_user_id, created_at);
