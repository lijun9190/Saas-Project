-- 平台租户运营备注与待办结构补丁
CREATE TABLE IF NOT EXISTS platform_tenant_ops_note (
  id BIGINT PRIMARY KEY AUTO_INCREMENT COMMENT '运营备注ID',
  tenant_id BIGINT NOT NULL COMMENT '租户ID',
  note_type VARCHAR(32) NOT NULL DEFAULT 'follow_up' COMMENT '备注类型：follow_up跟进，delivery_issue交付问题，result处理结果',
  content VARCHAR(1000) NOT NULL COMMENT '运营备注内容',
  issue VARCHAR(500) NULL COMMENT '交付问题',
  result VARCHAR(500) NULL COMMENT '处理结果',
  next_follow_at DATETIME NULL COMMENT '下一步跟进时间',
  created_by_user_id BIGINT NOT NULL COMMENT '创建人用户ID',
  deleted TINYINT(1) NOT NULL DEFAULT 0 COMMENT '是否软删除',
  deleted_at DATETIME NULL COMMENT '删除时间',
  deleted_by BIGINT NULL COMMENT '删除人用户ID',
  created_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
  updated_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
  INDEX idx_platform_ops_note_tenant_created (tenant_id, deleted, created_at),
  INDEX idx_platform_ops_note_follow (tenant_id, next_follow_at)
) COMMENT='平台租户运营备注表';

CREATE TABLE IF NOT EXISTS platform_tenant_ops_todo (
  id BIGINT PRIMARY KEY AUTO_INCREMENT COMMENT '运营待办ID',
  tenant_id BIGINT NOT NULL COMMENT '租户ID',
  note_id BIGINT NOT NULL COMMENT '运营备注ID',
  owner_user_id BIGINT NOT NULL COMMENT '负责人用户ID',
  title VARCHAR(128) NOT NULL COMMENT '待办标题',
  content VARCHAR(1000) NULL COMMENT '待办内容',
  due_at DATETIME NOT NULL COMMENT '跟进截止时间',
  status VARCHAR(32) NOT NULL DEFAULT 'pending' COMMENT '状态：pending待完成，completed已完成，canceled已取消',
  completed_by_user_id BIGINT NULL COMMENT '完成人用户ID',
  canceled_by_user_id BIGINT NULL COMMENT '取消人用户ID',
  completed_at DATETIME NULL COMMENT '完成时间',
  canceled_at DATETIME NULL COMMENT '取消时间',
  created_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
  updated_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
  UNIQUE KEY uk_platform_ops_todo_note (note_id),
  INDEX idx_platform_ops_todo_tenant_status_due (tenant_id, status, due_at),
  INDEX idx_platform_ops_todo_owner_due (owner_user_id, due_at)
) COMMENT='平台租户运营待办表';
