-- 为客户负责人历史补充转移原因，支持客户交接时间线展示业务背景。
ALTER TABLE crm_customer_owner_history
  ADD COLUMN transfer_reason VARCHAR(255) NULL COMMENT '转移原因' AFTER actor_user_id;
