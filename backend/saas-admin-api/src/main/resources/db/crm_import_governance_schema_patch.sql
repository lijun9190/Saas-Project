CREATE TABLE IF NOT EXISTS crm_import_job (
  id BIGINT PRIMARY KEY AUTO_INCREMENT COMMENT '导入任务ID',
  tenant_id BIGINT NOT NULL COMMENT '租户ID',
  object_type VARCHAR(32) NOT NULL COMMENT '对象类型：customer客户，contact联系人，lead线索，opportunity商机，contract合同，ticket工单，visit拜访，follow_record跟进记录',
  file_name VARCHAR(255) NOT NULL COMMENT '导入文件名，已清理本地路径',
  file_size BIGINT NOT NULL DEFAULT 0 COMMENT '文件大小字节',
  file_digest VARCHAR(128) NULL COMMENT '文件摘要',
  status VARCHAR(32) NOT NULL DEFAULT 'pending_preview' COMMENT '状态：pending_preview待预检，preview_failed预检失败，preview_passed预检通过，importing导入中，import_success导入成功，partial_success部分成功，import_failed导入失败，retry_created已创建重试，rollback_preview回滚预览，non_rollbackable不可回滚，rolled_back已回滚',
  preview_result_json TEXT NULL COMMENT '预检结果摘要JSON',
  import_result_json TEXT NULL COMMENT '导入结果摘要JSON',
  created_by_user_id BIGINT NOT NULL COMMENT '创建人用户ID',
  created_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
  updated_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
  INDEX idx_import_job_tenant_status (tenant_id, status, created_at),
  INDEX idx_import_job_tenant_object (tenant_id, object_type, created_at)
) COMMENT='CRM导入任务表';

CREATE TABLE IF NOT EXISTS crm_import_batch (
  id BIGINT PRIMARY KEY AUTO_INCREMENT COMMENT '导入批次ID',
  tenant_id BIGINT NOT NULL COMMENT '租户ID',
  job_id BIGINT NOT NULL COMMENT '导入任务ID',
  batch_no VARCHAR(64) NOT NULL COMMENT '批次编号',
  object_type VARCHAR(32) NOT NULL COMMENT '对象类型',
  file_name VARCHAR(255) NOT NULL COMMENT '导入文件名，已清理本地路径',
  file_size BIGINT NOT NULL DEFAULT 0 COMMENT '文件大小字节',
  file_digest VARCHAR(128) NULL COMMENT '文件摘要',
  status VARCHAR(32) NOT NULL DEFAULT 'pending_preview' COMMENT '状态：pending_preview待预检，preview_failed预检失败，preview_passed预检通过，importing导入中，import_success导入成功，partial_success部分成功，import_failed导入失败，retry_created已创建重试，rollback_preview回滚预览，non_rollbackable不可回滚，rolled_back已回滚',
  total_count INT NOT NULL DEFAULT 0 COMMENT '总行数',
  success_count INT NOT NULL DEFAULT 0 COMMENT '成功行数',
  failed_count INT NOT NULL DEFAULT 0 COMMENT '失败行数',
  skipped_count INT NOT NULL DEFAULT 0 COMMENT '跳过行数',
  preview_result_json TEXT NULL COMMENT '预检结果摘要JSON',
  import_result_json TEXT NULL COMMENT '导入结果摘要JSON',
  created_by_user_id BIGINT NOT NULL COMMENT '创建人用户ID',
  created_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
  updated_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
  UNIQUE KEY uk_import_batch_no (tenant_id, batch_no),
  INDEX idx_import_batch_job (tenant_id, job_id),
  INDEX idx_import_batch_status (tenant_id, status, created_at)
) COMMENT='CRM导入批次表';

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
