CREATE TABLE IF NOT EXISTS platform_pilot_regression_checklist_item (
  id BIGINT PRIMARY KEY AUTO_INCREMENT COMMENT '回归清单项ID',
  tenant_id BIGINT NOT NULL COMMENT '租户ID',
  version_no VARCHAR(32) NOT NULL COMMENT '试点版本号',
  checklist_item VARCHAR(64) NOT NULL COMMENT '回归清单项编码',
  item_name VARCHAR(100) NOT NULL COMMENT '回归清单项名称',
  status VARCHAR(32) NOT NULL COMMENT '状态：pending待检查，passed通过，failed失败，skipped跳过',
  remark VARCHAR(1000) NOT NULL COMMENT '检查备注，不保存敏感业务明细',
  linked_issue_id BIGINT NULL COMMENT '失败项关联的问题ID',
  checked_by_user_id BIGINT NULL COMMENT '检查人用户ID',
  checked_at DATETIME NULL COMMENT '检查时间',
  created_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
  updated_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
  UNIQUE KEY uk_platform_pilot_regression_item (tenant_id, version_no, checklist_item),
  INDEX idx_platform_pilot_regression_status (tenant_id, version_no, status),
  INDEX idx_platform_pilot_regression_issue (linked_issue_id)
) COMMENT='平台试点发布回归清单项表';
