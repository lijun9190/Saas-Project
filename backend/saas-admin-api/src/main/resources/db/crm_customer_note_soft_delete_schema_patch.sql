-- 为客户内部备注补齐软删除字段，历史备注默认未删除以保持详情和时间线兼容。
ALTER TABLE crm_customer_note
  ADD COLUMN deleted TINYINT(1) NOT NULL DEFAULT 0 COMMENT '是否软删除',
  ADD COLUMN deleted_at DATETIME NULL COMMENT '软删除时间',
  ADD COLUMN deleted_by BIGINT NULL COMMENT '删除人用户ID',
  DROP INDEX idx_tenant_customer_created,
  ADD INDEX idx_tenant_customer_deleted_created (tenant_id, customer_id, deleted, created_at);
