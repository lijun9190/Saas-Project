CREATE TABLE IF NOT EXISTS crm_attachment (
  id BIGINT PRIMARY KEY AUTO_INCREMENT COMMENT '附件ID',
  tenant_id BIGINT NOT NULL COMMENT '租户ID',
  object_type VARCHAR(32) NOT NULL COMMENT '对象类型：customer客户，contract合同，ticket工单，visit_checkin拜访签到，visit_result拜访结果',
  object_id BIGINT NOT NULL COMMENT '对象ID',
  customer_id BIGINT NULL COMMENT '所属客户ID',
  file_name VARCHAR(255) NOT NULL COMMENT '文件名',
  content_type VARCHAR(128) NULL COMMENT '文件类型',
  file_size BIGINT NOT NULL DEFAULT 0 COMMENT '文件大小字节',
  storage_key VARCHAR(255) NOT NULL COMMENT '相对存储键',
  uploaded_by_user_id BIGINT NOT NULL COMMENT '上传人用户ID',
  deleted TINYINT(1) NOT NULL DEFAULT 0 COMMENT '是否软删除',
  deleted_at DATETIME NULL COMMENT '软删除时间',
  created_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
  INDEX idx_tenant_object_attachment (tenant_id, object_type, object_id, deleted, created_at),
  INDEX idx_tenant_customer_attachment (tenant_id, customer_id, deleted, created_at),
  INDEX idx_tenant_uploader_attachment (tenant_id, uploaded_by_user_id, created_at)
) COMMENT='CRM通用附件元数据表';
