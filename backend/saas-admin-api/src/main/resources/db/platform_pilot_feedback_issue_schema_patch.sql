CREATE TABLE IF NOT EXISTS platform_pilot_feedback (
  id BIGINT PRIMARY KEY AUTO_INCREMENT COMMENT '反馈ID',
  tenant_id BIGINT NOT NULL COMMENT '租户ID',
  submitted_by_user_id BIGINT NOT NULL COMMENT '提交人用户ID',
  source VARCHAR(64) NOT NULL COMMENT '来源：tenant_admin租户管理员，platform_ops平台运营',
  category VARCHAR(32) NOT NULL COMMENT '分类：bug缺陷，requirement需求，configuration配置问题，training培训问题，data数据问题，other其他',
  priority VARCHAR(32) NOT NULL COMMENT '优先级：low低，medium中，high高，urgent紧急',
  severity VARCHAR(32) NOT NULL COMMENT '严重级别：minor轻微，major一般，critical严重，blocker阻塞',
  status VARCHAR(32) NOT NULL COMMENT '状态：new新建，confirmed已确认，processing处理中，pending_customer待客户确认，resolved已解决，closed已关闭，deferred暂不处理',
  title VARCHAR(160) NOT NULL COMMENT '标题，不保存凭据或连接串',
  description VARCHAR(2000) NOT NULL COMMENT '描述，不保存密码、Token、密钥、连接串或堆栈',
  related_module VARCHAR(64) NOT NULL COMMENT '关联模块',
  created_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
  updated_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
  INDEX idx_platform_pilot_feedback_tenant_status (tenant_id, status, created_at),
  INDEX idx_platform_pilot_feedback_category_priority (category, priority, created_at)
) COMMENT='平台试点客户反馈表';

CREATE TABLE IF NOT EXISTS platform_pilot_issue (
  id BIGINT PRIMARY KEY AUTO_INCREMENT COMMENT '问题ID',
  tenant_id BIGINT NOT NULL COMMENT '租户ID',
  submitted_by_user_id BIGINT NOT NULL COMMENT '提交人用户ID',
  source VARCHAR(64) NOT NULL COMMENT '来源：tenant_admin租户管理员，platform_ops平台运营，feedback_follow_up反馈跟进',
  category VARCHAR(32) NOT NULL COMMENT '分类：bug缺陷，requirement需求，configuration配置问题，training培训问题，data数据问题，other其他',
  priority VARCHAR(32) NOT NULL COMMENT '优先级：low低，medium中，high高，urgent紧急',
  severity VARCHAR(32) NOT NULL COMMENT '严重级别：minor轻微，major一般，critical严重，blocker阻塞',
  status VARCHAR(32) NOT NULL COMMENT '状态：new新建，confirmed已确认，processing处理中，pending_customer待客户确认，resolved已解决，closed已关闭，deferred暂不处理',
  title VARCHAR(160) NOT NULL COMMENT '标题，不保存凭据或连接串',
  description VARCHAR(2000) NOT NULL COMMENT '描述，不保存密码、Token、密钥、连接串或堆栈',
  related_module VARCHAR(64) NOT NULL COMMENT '关联模块',
  owner_user_id BIGINT NULL COMMENT '负责人用户ID',
  blocking_pilot TINYINT(1) NOT NULL DEFAULT 0 COMMENT '是否阻塞试点',
  duplicate_of_issue_id BIGINT NULL COMMENT '重复问题原问题ID',
  processing_remark VARCHAR(1000) NULL COMMENT '处理备注',
  close_reason VARCHAR(500) NULL COMMENT '关闭原因',
  created_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
  updated_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
  INDEX idx_platform_pilot_issue_tenant_status (tenant_id, status, created_at),
  INDEX idx_platform_pilot_issue_priority_severity (priority, severity, created_at),
  INDEX idx_platform_pilot_issue_blocking (blocking_pilot, status, created_at)
) COMMENT='平台试点问题记录表';

CREATE TABLE IF NOT EXISTS platform_pilot_issue_history (
  id BIGINT PRIMARY KEY AUTO_INCREMENT COMMENT '问题处理历史ID',
  issue_id BIGINT NOT NULL COMMENT '问题ID',
  tenant_id BIGINT NOT NULL COMMENT '租户ID',
  from_status VARCHAR(32) NULL COMMENT '原状态',
  to_status VARCHAR(32) NOT NULL COMMENT '目标状态',
  changed_by_user_id BIGINT NOT NULL COMMENT '操作人用户ID',
  change_remark VARCHAR(1000) NULL COMMENT '处理备注',
  changed_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '变更时间',
  INDEX idx_platform_pilot_issue_history (issue_id, changed_at),
  INDEX idx_platform_pilot_issue_history_tenant (tenant_id, changed_at)
) COMMENT='平台试点问题处理历史表';
