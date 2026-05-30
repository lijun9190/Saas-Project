CREATE TABLE IF NOT EXISTS crm_import_mapping_template (
  id BIGINT PRIMARY KEY AUTO_INCREMENT COMMENT '模板ID',
  tenant_id BIGINT NOT NULL COMMENT '租户ID',
  object_type VARCHAR(32) NOT NULL COMMENT '对象类型：lead/customer/contact/opportunity',
  template_name VARCHAR(128) NOT NULL COMMENT '模板名称',
  field_mapping_json TEXT NOT NULL COMMENT '字段映射JSON',
  created_by_user_id BIGINT NOT NULL COMMENT '创建人用户ID',
  created_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
  INDEX idx_import_template_tenant_object (tenant_id, object_type)
) COMMENT='CRM导入字段映射模板表';
