CREATE TABLE IF NOT EXISTS crm_customer_attachment (
  id BIGINT PRIMARY KEY AUTO_INCREMENT COMMENT '附件ID',
  tenant_id BIGINT NOT NULL COMMENT '租户ID',
  customer_id BIGINT NOT NULL COMMENT '客户ID',
  file_name VARCHAR(255) NOT NULL COMMENT '文件名',
  content_type VARCHAR(128) NULL COMMENT '文件类型',
  file_size BIGINT NOT NULL DEFAULT 0 COMMENT '文件大小字节',
  storage_key VARCHAR(255) NOT NULL COMMENT '外部存储键',
  uploaded_by_user_id BIGINT NOT NULL COMMENT '上传人用户ID',
  created_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
  INDEX idx_tenant_customer_created (tenant_id, customer_id, created_at),
  INDEX idx_tenant_uploader_created (tenant_id, uploaded_by_user_id, created_at)
) COMMENT='客户附件元数据表';
