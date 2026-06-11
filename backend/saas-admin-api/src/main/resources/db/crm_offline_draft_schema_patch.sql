CREATE TABLE IF NOT EXISTS crm_offline_draft (
  id BIGINT PRIMARY KEY AUTO_INCREMENT COMMENT '离线草稿ID',
  tenant_id BIGINT NOT NULL COMMENT '租户ID',
  user_id BIGINT NOT NULL COMMENT '用户ID',
  object_type VARCHAR(32) NOT NULL COMMENT '草稿对象类型：lead客户线索，customer客户，opportunity商机，visit拜访，follow跟进',
  object_id BIGINT NULL COMMENT '关联对象ID，新建对象可为空',
  source_page VARCHAR(128) NOT NULL COMMENT '来源页面',
  draft_content_json TEXT NOT NULL COMMENT '草稿业务内容JSON',
  submit_status VARCHAR(32) NOT NULL DEFAULT 'draft' COMMENT '提交状态：draft草稿，submitting提交中，failed失败，submitted已提交，discarded已放弃',
  failure_reason VARCHAR(500) NULL COMMENT '失败原因摘要',
  last_edited_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '最后编辑时间',
  created_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
  updated_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
  INDEX idx_offline_draft_tenant_user_status (tenant_id, user_id, submit_status, last_edited_at),
  INDEX idx_offline_draft_object (tenant_id, object_type, object_id, submit_status)
) COMMENT='CRM离线草稿表';
