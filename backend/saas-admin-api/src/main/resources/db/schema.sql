-- 本地需要全量重建时可手动取消下一行注释后执行
-- DROP DATABASE IF EXISTS saas_project;
CREATE DATABASE IF NOT EXISTS saas_project DEFAULT CHARACTER SET utf8mb4 DEFAULT COLLATE utf8mb4_unicode_ci;

USE saas_project;

SET NAMES utf8mb4;

CREATE TABLE sys_user (
  id BIGINT PRIMARY KEY AUTO_INCREMENT COMMENT '用户ID',
  name VARCHAR(64) NOT NULL COMMENT '用户姓名',
  email VARCHAR(128) NOT NULL UNIQUE COMMENT '邮箱',
  password_hash VARCHAR(255) NOT NULL COMMENT '密码哈希',
  user_type VARCHAR(32) NOT NULL DEFAULT 'tenant' COMMENT '用户类型：tenant租户用户，platform平台用户',
  role_code VARCHAR(32) NOT NULL DEFAULT 'member' COMMENT '全局角色或平台角色',
  status VARCHAR(32) NOT NULL DEFAULT 'active' COMMENT '状态',
  session_version BIGINT NOT NULL DEFAULT 0 COMMENT '会话版本号',
  credentials_updated_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '凭证更新时间',
  created_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
  INDEX idx_user_session_version (id, session_version)
) COMMENT='系统用户表';

CREATE TABLE auth_jwt_invalidated_token (
  token_hash CHAR(64) PRIMARY KEY COMMENT 'JWT 不可逆摘要',
  expires_at DATETIME NOT NULL COMMENT 'Token 自然过期时间',
  created_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '登记时间',
  INDEX idx_jwt_invalidated_expires (expires_at)
) COMMENT='JWT 失效令牌表';

CREATE TABLE auth_password_reset_token (
  token_hash CHAR(64) PRIMARY KEY COMMENT '重置令牌不可逆摘要',
  email VARCHAR(128) NOT NULL COMMENT '绑定邮箱',
  user_id BIGINT NOT NULL COMMENT '用户ID',
  tenant_id BIGINT NOT NULL COMMENT '租户ID',
  expires_at DATETIME NOT NULL COMMENT '令牌过期时间',
  created_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
  INDEX idx_password_reset_email (email),
  INDEX idx_password_reset_expires (expires_at)
) COMMENT='密码重置令牌表';

CREATE TABLE tenant (
  id BIGINT PRIMARY KEY AUTO_INCREMENT COMMENT '租户ID',
  name VARCHAR(128) NOT NULL COMMENT '企业名称',
  industry VARCHAR(64) NULL COMMENT '所属行业',
  company_size VARCHAR(64) NULL COMMENT '企业规模',
  contact_name VARCHAR(64) NULL COMMENT '联系人姓名',
  contact_phone VARCHAR(32) NULL COMMENT '联系电话',
  contact_email VARCHAR(128) NULL COMMENT '联系邮箱',
  address VARCHAR(255) NULL COMMENT '联系地址',
  status VARCHAR(32) NOT NULL DEFAULT 'active' COMMENT '状态',
  status_reason VARCHAR(255) NULL COMMENT '状态变更原因',
  created_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间'
) COMMENT='企业租户表';

CREATE TABLE platform_tenant_delivery_status (
  id BIGINT PRIMARY KEY AUTO_INCREMENT COMMENT '交付状态ID',
  tenant_id BIGINT NOT NULL COMMENT '租户ID',
  delivery_status VARCHAR(32) NOT NULL DEFAULT 'pending_initialization' COMMENT '交付状态：pending_initialization待初始化，initialized已初始化，pending_training待培训，trial试用中，production正式使用，suspended暂停，archived归档',
  previous_status VARCHAR(32) NULL COMMENT '上一交付状态',
  reason VARCHAR(500) NOT NULL COMMENT '状态变更原因',
  changed_by_user_id BIGINT NOT NULL COMMENT '状态变更人用户ID',
  changed_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '状态变更时间',
  created_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
  updated_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
  UNIQUE KEY uk_platform_tenant_delivery_status (tenant_id),
  INDEX idx_platform_tenant_delivery_status (delivery_status, changed_at)
) COMMENT='平台租户交付状态表';

CREATE TABLE platform_tenant_delivery_status_history (
  id BIGINT PRIMARY KEY AUTO_INCREMENT COMMENT '交付状态历史ID',
  tenant_id BIGINT NOT NULL COMMENT '租户ID',
  from_status VARCHAR(32) NULL COMMENT '原交付状态',
  to_status VARCHAR(32) NOT NULL COMMENT '目标交付状态',
  reason VARCHAR(500) NOT NULL COMMENT '状态变更原因',
  changed_by_user_id BIGINT NOT NULL COMMENT '状态变更人用户ID',
  changed_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '状态变更时间',
  INDEX idx_platform_tenant_delivery_history (tenant_id, changed_at),
  INDEX idx_platform_tenant_delivery_operator (changed_by_user_id, changed_at)
) COMMENT='平台租户交付状态历史表';

CREATE TABLE platform_pilot_release_gate (
  id BIGINT PRIMARY KEY AUTO_INCREMENT COMMENT '发布门禁ID',
  tenant_id BIGINT NOT NULL COMMENT '租户ID',
  gate_item VARCHAR(64) NOT NULL COMMENT '门禁项：tenant_initialization租户初始化，configuration_completion配置完成度，data_import数据导入，permission_assignment权限分配，system_health系统健康，security_ops安全运维，backup_drill_record备份演练记录，core_flow_validation核心流程验证',
  status VARCHAR(32) NOT NULL DEFAULT 'unchecked' COMMENT '状态：unchecked未检查，passed通过，warning警告，blocked阻塞，waived豁免',
  checked_by_user_id BIGINT NULL COMMENT '检查人用户ID',
  checked_at DATETIME NULL COMMENT '检查时间',
  block_reason VARCHAR(500) NULL COMMENT '阻塞原因',
  pass_remark VARCHAR(500) NULL COMMENT '通过备注',
  waiver_reason VARCHAR(500) NULL COMMENT '豁免原因',
  waiver_approved_by_user_id BIGINT NULL COMMENT '豁免审批人用户ID',
  waiver_valid_until DATETIME NULL COMMENT '豁免有效期',
  created_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
  updated_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
  UNIQUE KEY uk_platform_pilot_release_gate (tenant_id, gate_item),
  INDEX idx_platform_pilot_gate_tenant_status (tenant_id, status, checked_at),
  INDEX idx_platform_pilot_gate_item_status (gate_item, status)
) COMMENT='平台试点发布门禁表';

CREATE TABLE platform_pilot_release_readiness_snapshot (
  id BIGINT PRIMARY KEY AUTO_INCREMENT COMMENT '发布前检查快照ID',
  tenant_id BIGINT NOT NULL COMMENT '租户ID',
  readiness_status VARCHAR(32) NOT NULL COMMENT '准入结论：ready可进入，warning有警告，blocked阻塞',
  blocking_count INT NOT NULL DEFAULT 0 COMMENT '阻塞项数量',
  warning_count INT NOT NULL DEFAULT 0 COMMENT '警告项数量',
  summary_json TEXT NOT NULL COMMENT '脱敏聚合摘要JSON',
  refreshed_by_user_id BIGINT NOT NULL COMMENT '刷新人用户ID',
  refreshed_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '刷新时间',
  created_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
  INDEX idx_platform_pilot_readiness_tenant_time (tenant_id, refreshed_at),
  INDEX idx_platform_pilot_readiness_status (readiness_status, refreshed_at)
) COMMENT='平台试点发布前检查快照表';

CREATE TABLE platform_pilot_release_version (
  id BIGINT PRIMARY KEY AUTO_INCREMENT COMMENT '版本发布记录ID',
  version_no VARCHAR(32) NOT NULL COMMENT '版本号，后端校验语义化数字格式',
  release_date DATE NOT NULL COMMENT '发布日期',
  change_summary VARCHAR(1000) NOT NULL COMMENT '变更摘要，不保存敏感配置或内部堆栈',
  affected_modules VARCHAR(500) NOT NULL COMMENT '影响模块，逗号分隔',
  rollback_instruction VARCHAR(1000) NOT NULL COMMENT '回滚说明，不保存连接串或凭据',
  released_by_user_id BIGINT NOT NULL COMMENT '发布人用户ID',
  applicable_tenant_ids VARCHAR(1000) NOT NULL COMMENT '适用试点租户ID列表，逗号分隔',
  created_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
  UNIQUE KEY uk_platform_pilot_release_version_no (version_no),
  INDEX idx_platform_pilot_release_version_date (release_date, created_at)
) COMMENT='平台试点版本发布记录表';

CREATE TABLE platform_pilot_tenant_version_state (
  id BIGINT PRIMARY KEY AUTO_INCREMENT COMMENT '租户版本状态ID',
  tenant_id BIGINT NOT NULL COMMENT '租户ID',
  current_version_no VARCHAR(32) NOT NULL COMMENT '当前试点版本号',
  last_release_version_id BIGINT NOT NULL COMMENT '最近发布记录ID',
  last_upgraded_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '最近升级时间',
  upgraded_by_user_id BIGINT NOT NULL COMMENT '最近升级人用户ID',
  created_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
  updated_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
  UNIQUE KEY uk_platform_pilot_tenant_version_state (tenant_id),
  INDEX idx_platform_pilot_tenant_version_current (current_version_no, last_upgraded_at)
) COMMENT='平台试点租户当前版本表';

CREATE TABLE platform_pilot_tenant_version_history (
  id BIGINT PRIMARY KEY AUTO_INCREMENT COMMENT '租户版本升级历史ID',
  tenant_id BIGINT NOT NULL COMMENT '租户ID',
  release_version_id BIGINT NOT NULL COMMENT '发布记录ID',
  previous_version_no VARCHAR(32) NULL COMMENT '升级前版本号',
  version_no VARCHAR(32) NOT NULL COMMENT '升级后版本号',
  upgraded_by_user_id BIGINT NOT NULL COMMENT '升级人用户ID',
  upgraded_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '升级时间',
  INDEX idx_platform_pilot_tenant_version_history (tenant_id, upgraded_at),
  INDEX idx_platform_pilot_tenant_version_release (release_version_id, upgraded_at)
) COMMENT='平台试点租户版本升级历史表';

CREATE TABLE platform_pilot_tenant_acceptance_state (
  id BIGINT PRIMARY KEY AUTO_INCREMENT COMMENT '租户验收状态ID',
  tenant_id BIGINT NOT NULL COMMENT '租户ID',
  acceptance_status VARCHAR(32) NOT NULL COMMENT '验收状态：not_started未开始，trial试点中，blocked阻塞中，pending_review待复验，accepted已通过，exited已退出',
  acceptance_owner_user_id BIGINT NOT NULL COMMENT '验收负责人用户ID',
  acceptance_at DATETIME NOT NULL COMMENT '验收时间',
  conclusion VARCHAR(500) NOT NULL COMMENT '验收结论，不保存敏感业务明细',
  remark VARCHAR(1000) NOT NULL COMMENT '验收备注，不保存敏感业务明细',
  updated_by_user_id BIGINT NOT NULL COMMENT '最近更新人用户ID',
  created_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
  updated_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
  UNIQUE KEY uk_platform_pilot_acceptance_state (tenant_id),
  INDEX idx_platform_pilot_acceptance_status (acceptance_status, acceptance_at)
) COMMENT='平台试点租户验收状态表';

CREATE TABLE platform_pilot_tenant_acceptance_history (
  id BIGINT PRIMARY KEY AUTO_INCREMENT COMMENT '租户验收状态历史ID',
  tenant_id BIGINT NOT NULL COMMENT '租户ID',
  previous_status VARCHAR(32) NULL COMMENT '变更前状态',
  target_status VARCHAR(32) NOT NULL COMMENT '变更后状态',
  acceptance_owner_user_id BIGINT NOT NULL COMMENT '验收负责人用户ID',
  acceptance_at DATETIME NOT NULL COMMENT '验收时间',
  conclusion VARCHAR(500) NOT NULL COMMENT '验收结论，不保存敏感业务明细',
  remark VARCHAR(1000) NOT NULL COMMENT '验收备注，不保存敏感业务明细',
  changed_by_user_id BIGINT NOT NULL COMMENT '变更人用户ID',
  changed_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '变更时间',
  INDEX idx_platform_pilot_acceptance_history (tenant_id, changed_at),
  INDEX idx_platform_pilot_acceptance_operator (changed_by_user_id, changed_at)
) COMMENT='平台试点租户验收状态历史表';

CREATE TABLE platform_pilot_regression_checklist_item (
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

CREATE TABLE platform_pilot_feedback (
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

CREATE TABLE platform_pilot_issue (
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

CREATE TABLE platform_pilot_issue_history (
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

CREATE TABLE platform_tenant_ops_note (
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

CREATE TABLE platform_tenant_ops_todo (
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

CREATE TABLE platform_ops_event (
  id BIGINT PRIMARY KEY AUTO_INCREMENT COMMENT '异常事件ID',
  tenant_id BIGINT NOT NULL COMMENT '租户ID',
  module VARCHAR(64) NOT NULL COMMENT '事件模块',
  event_type VARCHAR(64) NOT NULL COMMENT '事件类型',
  severity VARCHAR(32) NOT NULL DEFAULT 'warning' COMMENT '严重级别：info提示，warning关注，critical异常',
  status VARCHAR(32) NOT NULL DEFAULT 'pending' COMMENT '状态：pending待处理，processing处理中，resolved已处理，ignored忽略',
  summary VARCHAR(500) NOT NULL COMMENT '脱敏事件摘要',
  summary_fingerprint VARCHAR(64) NOT NULL COMMENT '脱敏摘要指纹',
  first_occurred_at DATETIME NOT NULL COMMENT '首次发生时间',
  last_occurred_at DATETIME NOT NULL COMMENT '最近发生时间',
  occurrence_count INT NOT NULL DEFAULT 1 COMMENT '发生次数',
  handled_by_user_id BIGINT NULL COMMENT '处理人用户ID',
  handled_at DATETIME NULL COMMENT '处理时间',
  handling_remark VARCHAR(500) NULL COMMENT '脱敏处理备注',
  created_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
  updated_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
  UNIQUE KEY uk_platform_ops_event_fingerprint (tenant_id, module, event_type, summary_fingerprint),
  INDEX idx_platform_ops_event_tenant_status (tenant_id, status, severity, last_occurred_at),
  INDEX idx_platform_ops_event_module_type (module, event_type, last_occurred_at)
) COMMENT='平台异常事件表';

CREATE TABLE tenant_member (
  id BIGINT PRIMARY KEY AUTO_INCREMENT COMMENT '成员ID',
  tenant_id BIGINT NOT NULL COMMENT '租户ID',
  user_id BIGINT NOT NULL COMMENT '用户ID',
  role_code VARCHAR(32) NOT NULL COMMENT '角色编码',
  department_id BIGINT NULL COMMENT '所属部门ID',
  status VARCHAR(32) NOT NULL DEFAULT 'active' COMMENT '状态',
  joined_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '加入时间',
  UNIQUE KEY uk_tenant_user (tenant_id, user_id),
  INDEX idx_tenant_department (tenant_id, department_id)
) COMMENT='企业成员表';

CREATE TABLE tenant_department (
  id BIGINT PRIMARY KEY AUTO_INCREMENT COMMENT '部门ID',
  tenant_id BIGINT NOT NULL COMMENT '租户ID',
  parent_id BIGINT NULL COMMENT '上级部门ID',
  department_name VARCHAR(128) NOT NULL COMMENT '部门名称',
  manager_user_id BIGINT NULL COMMENT '部门负责人用户ID',
  sort_order INT NOT NULL DEFAULT 0 COMMENT '排序号',
  status VARCHAR(32) NOT NULL DEFAULT 'active' COMMENT '状态',
  created_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
  updated_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
  INDEX idx_tenant_parent (tenant_id, parent_id),
  INDEX idx_tenant_manager (tenant_id, manager_user_id),
  INDEX idx_tenant_sort (tenant_id, sort_order)
) COMMENT='租户部门表';

CREATE TABLE sys_role (
  id BIGINT PRIMARY KEY AUTO_INCREMENT COMMENT '角色ID',
  role_code VARCHAR(64) NOT NULL COMMENT '角色编码',
  role_name VARCHAR(64) NOT NULL COMMENT '角色名称',
  role_scope VARCHAR(32) NOT NULL COMMENT '角色范围：tenant租户，platform平台',
  built_in TINYINT NOT NULL DEFAULT 1 COMMENT '是否内置角色',
  data_scope VARCHAR(32) NOT NULL DEFAULT 'self' COMMENT '数据范围：self本人，department本部门，department_and_children部门及下级，all全租户',
  status VARCHAR(32) NOT NULL DEFAULT 'active' COMMENT '状态',
  UNIQUE KEY uk_role_scope_code (role_scope, role_code)
) COMMENT='角色表';

CREATE TABLE sys_permission (
  id BIGINT PRIMARY KEY AUTO_INCREMENT COMMENT '权限ID',
  permission_code VARCHAR(128) NOT NULL UNIQUE COMMENT '权限编码',
  permission_name VARCHAR(64) NOT NULL COMMENT '权限名称',
  permission_group VARCHAR(64) NOT NULL COMMENT '权限分组',
  status VARCHAR(32) NOT NULL DEFAULT 'active' COMMENT '状态'
) COMMENT='权限表';

CREATE TABLE sys_role_permission (
  id BIGINT PRIMARY KEY AUTO_INCREMENT COMMENT '关系ID',
  role_code VARCHAR(64) NOT NULL COMMENT '角色编码',
  role_scope VARCHAR(32) NOT NULL COMMENT '角色范围',
  permission_code VARCHAR(128) NOT NULL COMMENT '权限编码',
  UNIQUE KEY uk_role_permission (role_scope, role_code, permission_code)
) COMMENT='角色权限关系表';

CREATE TABLE crm_campaign (
  id BIGINT PRIMARY KEY AUTO_INCREMENT COMMENT '活动ID',
  tenant_id BIGINT NOT NULL COMMENT '租户ID',
  campaign_code VARCHAR(64) NOT NULL COMMENT '活动编码',
  campaign_name VARCHAR(128) NOT NULL COMMENT '活动名称',
  source VARCHAR(64) NULL COMMENT '来源分类',
  channel VARCHAR(64) NULL COMMENT '获客渠道',
  batch_code VARCHAR(64) NULL COMMENT '活动批次编码',
  owner_user_id BIGINT NULL COMMENT '负责人用户ID',
  budget_cent BIGINT NOT NULL DEFAULT 0 COMMENT '预算金额(分)',
  budget_type VARCHAR(32) NOT NULL DEFAULT 'manual' COMMENT '预算口径',
  status VARCHAR(32) NOT NULL DEFAULT 'draft' COMMENT '状态',
  start_at DATETIME NULL COMMENT '开始时间',
  end_at DATETIME NULL COMMENT '结束时间',
  remark VARCHAR(500) NULL COMMENT '活动备注',
  created_by_user_id BIGINT NOT NULL COMMENT '创建人用户ID',
  created_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
  updated_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
  UNIQUE KEY uk_campaign_tenant_code (tenant_id, campaign_code),
  INDEX idx_campaign_tenant_status (tenant_id, status, start_at),
  INDEX idx_campaign_tenant_owner (tenant_id, owner_user_id, status),
  INDEX idx_campaign_tenant_batch (tenant_id, batch_code, status),
  INDEX idx_campaign_tenant_channel (tenant_id, channel, status)
) COMMENT='CRM营销活动表';

CREATE TABLE crm_lead (
  id BIGINT PRIMARY KEY AUTO_INCREMENT COMMENT '线索ID',
  tenant_id BIGINT NOT NULL COMMENT '租户ID',
  name VARCHAR(128) NOT NULL COMMENT '线索名称',
  company VARCHAR(128) NULL COMMENT '线索公司',
  source VARCHAR(64) NOT NULL COMMENT '来源',
  phone VARCHAR(32) NULL COMMENT '联系电话',
  email VARCHAR(128) NULL COMMENT '联系邮箱',
  remark VARCHAR(500) NULL COMMENT '线索备注',
  channel VARCHAR(64) NULL COMMENT '获客渠道',
  campaign VARCHAR(128) NULL COMMENT '营销活动',
  campaign_id BIGINT NULL COMMENT '关联Campaign ID',
  utm_source VARCHAR(128) NULL COMMENT 'UTM来源',
  utm_medium VARCHAR(128) NULL COMMENT 'UTM媒介',
  utm_campaign VARCHAR(128) NULL COMMENT 'UTM活动',
  utm_content VARCHAR(128) NULL COMMENT 'UTM内容',
  utm_term VARCHAR(128) NULL COMMENT 'UTM关键词',
  queue_id BIGINT NULL COMMENT '所属线索队列ID',
  queue_status VARCHAR(32) NOT NULL DEFAULT 'unqueued' COMMENT '队列状态：unqueued未入队，queued排队中，assigned已分配，review_pending待复核',
  owner_user_id BIGINT NULL COMMENT '负责人用户ID',
  status VARCHAR(32) NOT NULL DEFAULT 'new' COMMENT '状态',
  nurture_stage VARCHAR(32) NOT NULL DEFAULT 'new' COMMENT '培育阶段：new新线索，nurturing培育中，qualified已合格，invalid无效',
  lead_score INT NOT NULL DEFAULT 0 COMMENT '线索评分',
  sla_deadline_at DATETIME NULL COMMENT '首次响应SLA截止时间',
  first_response_at DATETIME NULL COMMENT '首次响应时间',
  invalid_reason VARCHAR(255) NULL COMMENT '无效原因',
  assignment_review_status VARCHAR(32) NOT NULL DEFAULT 'none' COMMENT '分配复核状态：none无需复核，pending待复核，approved已通过，rejected已退回',
  assignment_reviewed_by_user_id BIGINT NULL COMMENT '分配复核人用户ID',
  assignment_reviewed_at DATETIME NULL COMMENT '分配复核时间',
  assignment_review_remark VARCHAR(500) NULL COMMENT '分配复核备注',
  converted_customer_id BIGINT NULL COMMENT '转化客户ID',
  created_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
  concurrency_version INT NOT NULL DEFAULT 1 COMMENT '并发控制版本',
  INDEX idx_tenant_owner (tenant_id, owner_user_id),
  INDEX idx_tenant_queue_status (tenant_id, queue_id, queue_status),
  INDEX idx_tenant_assignment_review (tenant_id, assignment_review_status),
  INDEX idx_tenant_channel (tenant_id, channel),
  INDEX idx_tenant_campaign (tenant_id, campaign_id),
  INDEX idx_tenant_nurture_stage (tenant_id, nurture_stage, sla_deadline_at),
  INDEX idx_tenant_phone (tenant_id, phone),
  INDEX idx_tenant_email (tenant_id, email)
) COMMENT='CRM线索表';

CREATE TABLE crm_tenant_lead_form (
  id BIGINT PRIMARY KEY AUTO_INCREMENT COMMENT '表单ID',
  tenant_id BIGINT NOT NULL COMMENT '租户ID',
  form_key VARCHAR(128) NOT NULL COMMENT '公开表单key',
  default_source VARCHAR(64) NOT NULL COMMENT '默认线索来源',
  owner_strategy VARCHAR(32) NOT NULL DEFAULT 'load' COMMENT '负责人策略：load按负载，pool线索池，specified指定成员',
  default_owner_user_id BIGINT NULL COMMENT '默认负责人用户ID',
  status VARCHAR(32) NOT NULL DEFAULT 'active' COMMENT '状态',
  created_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
  UNIQUE KEY uk_form_key (form_key),
  INDEX idx_tenant_status (tenant_id, status)
) COMMENT='租户公开线索表单表';

CREATE TABLE crm_customer (
  id BIGINT PRIMARY KEY AUTO_INCREMENT COMMENT '客户ID',
  tenant_id BIGINT NOT NULL COMMENT '租户ID',
  customer_no VARCHAR(64) NOT NULL COMMENT '客户编号',
  name VARCHAR(128) NOT NULL COMMENT '客户名称',
  owner_user_id BIGINT NULL COMMENT '负责人用户ID',
  parent_customer_id BIGINT NULL COMMENT '上级客户ID',
  source_lead_id BIGINT NULL COMMENT '来源线索ID',
  contact_name VARCHAR(64) NULL COMMENT '联系人姓名',
  priority VARCHAR(32) NOT NULL DEFAULT 'normal' COMMENT '客户优先级：normal普通，high高，vip重点',
  industry VARCHAR(64) NULL COMMENT '客户行业',
  region VARCHAR(64) NULL COMMENT '客户地区',
  company_size VARCHAR(64) NULL COMMENT '客户规模',
  customer_type VARCHAR(32) NULL COMMENT '客户类型',
  lifecycle_stage VARCHAR(32) NULL COMMENT '生命周期阶段',
  source VARCHAR(64) NULL COMMENT '客户来源',
  address VARCHAR(255) NULL COMMENT '客户地址',
  longitude VARCHAR(32) NULL COMMENT '经度',
  latitude VARCHAR(32) NULL COMMENT '纬度',
  last_deal_at DATETIME NULL COMMENT '最近成交时间',
  health_status VARCHAR(32) NULL COMMENT '客户健康状态',
  public_pool_status VARCHAR(32) NOT NULL DEFAULT 'owned' COMMENT '公海状态：owned已分配，public_pool公海中，pending_recycle待回收，review_pending待复核',
  public_pool_reason VARCHAR(255) NULL COMMENT '公海回收原因',
  public_pool_retain_until DATETIME NULL COMMENT '公海保留截止时间',
  public_pool_due_at DATETIME NULL COMMENT '公海到期提醒时间',
  public_pool_review_status VARCHAR(32) NOT NULL DEFAULT 'none' COMMENT '公海复核状态：none无需复核，pending待复核，approved已通过，rejected已退回',
  public_pool_reviewed_by_user_id BIGINT NULL COMMENT '公海复核人用户ID',
  public_pool_reviewed_at DATETIME NULL COMMENT '公海复核时间',
  public_pool_review_remark VARCHAR(500) NULL COMMENT '公海复核备注',
  created_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
  concurrency_version INT NOT NULL DEFAULT 1 COMMENT '并发控制版本',
  UNIQUE KEY uk_tenant_customer_no (tenant_id, customer_no),
  INDEX idx_tenant_owner (tenant_id, owner_user_id),
  INDEX idx_tenant_parent_customer (tenant_id, parent_customer_id),
  INDEX idx_tenant_priority (tenant_id, priority),
  INDEX idx_tenant_lifecycle (tenant_id, lifecycle_stage),
  INDEX idx_tenant_public_pool_status (tenant_id, public_pool_status, public_pool_due_at),
  INDEX idx_tenant_public_pool_review (tenant_id, public_pool_review_status)
) COMMENT='CRM客户表';

CREATE TABLE crm_customer_relationship (
  id BIGINT PRIMARY KEY AUTO_INCREMENT COMMENT '客户关系ID',
  tenant_id BIGINT NOT NULL COMMENT '租户ID',
  from_customer_id BIGINT NOT NULL COMMENT '来源客户ID',
  to_customer_id BIGINT NOT NULL COMMENT '目标客户ID',
  relation_type VARCHAR(32) NOT NULL COMMENT '关系类型：partner合作方，competitor竞争方，channel渠道商，supplier供应商，affiliate关联企业',
  remark VARCHAR(255) NULL COMMENT '关系说明',
  created_by_user_id BIGINT NOT NULL COMMENT '创建人用户ID',
  created_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
  INDEX idx_tenant_customer_relation_from (tenant_id, from_customer_id, relation_type),
  INDEX idx_tenant_customer_relation_to (tenant_id, to_customer_id, relation_type)
) COMMENT='CRM客户关系表';

CREATE TABLE crm_tenant_setting (
  id BIGINT PRIMARY KEY AUTO_INCREMENT COMMENT '设置ID',
  tenant_id BIGINT NOT NULL COMMENT '租户ID',
  stale_customer_days INT NOT NULL DEFAULT 30 COMMENT '长期未跟进客户天数阈值',
  monthly_sales_goal_cent BIGINT NOT NULL DEFAULT 0 COMMENT '月度销售目标金额分',
  due_soon_task_hours INT NOT NULL DEFAULT 24 COMMENT '任务临近截止提醒小时数',
  opportunity_close_reminder_days INT NOT NULL DEFAULT 7 COMMENT '预计成交临近提醒天数',
  customer_priority_score_weight INT NOT NULL DEFAULT 65 COMMENT '客户评分优先级权重',
  customer_unfollowed_score_weight INT NOT NULL DEFAULT 20 COMMENT '客户评分未跟进权重',
  customer_opportunity_score_weight INT NOT NULL DEFAULT 35 COMMENT '客户评分商机金额权重',
  updated_by BIGINT NULL COMMENT '最后更新人用户ID',
  updated_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
  UNIQUE KEY uk_tenant_setting (tenant_id)
) COMMENT='租户CRM设置表';

CREATE TABLE crm_import_job (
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
  UNIQUE KEY uk_import_job_tenant_id (tenant_id, id),
  INDEX idx_import_job_tenant_status (tenant_id, status, created_at),
  INDEX idx_import_job_tenant_object (tenant_id, object_type, created_at)
) COMMENT='CRM导入任务表';

CREATE TABLE crm_import_batch (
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
  INDEX idx_import_batch_status (tenant_id, status, created_at),
  CONSTRAINT fk_import_batch_job FOREIGN KEY (tenant_id, job_id)
    REFERENCES crm_import_job (tenant_id, id)
) COMMENT='CRM导入批次表';

CREATE TABLE crm_import_mapping_template (
  id BIGINT PRIMARY KEY AUTO_INCREMENT COMMENT '模板ID',
  tenant_id BIGINT NOT NULL COMMENT '租户ID',
  object_type VARCHAR(32) NOT NULL COMMENT '对象类型：lead/customer/contact/opportunity',
  template_name VARCHAR(128) NOT NULL COMMENT '模板名称',
  field_mapping_json TEXT NOT NULL COMMENT '字段映射JSON',
  created_by_user_id BIGINT NOT NULL COMMENT '创建人用户ID',
  created_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
  INDEX idx_import_template_tenant_object (tenant_id, object_type)
) COMMENT='CRM导入字段映射模板表';

CREATE TABLE crm_import_quality_task (
  id BIGINT PRIMARY KEY AUTO_INCREMENT COMMENT '质量任务ID',
  tenant_id BIGINT NOT NULL COMMENT '租户ID',
  import_job_id BIGINT NOT NULL COMMENT '导入任务ID',
  task_key VARCHAR(160) NOT NULL COMMENT '导入任务内幂等键',
  object_type VARCHAR(32) NOT NULL COMMENT '导入对象类型',
  object_id BIGINT NULL COMMENT '影响业务对象ID',
  line_number INT NULL COMMENT 'CSV行号',
  issue_type VARCHAR(32) NOT NULL COMMENT '问题类型：duplicate重复，missing_field缺失字段，abnormal_amount金额异常，missing_relation缺少关联客户，unassigned_owner未分配负责人',
  issue_label VARCHAR(64) NOT NULL COMMENT '问题类型中文标签',
  field_code VARCHAR(64) NULL COMMENT '涉及字段编码',
  issue_summary VARCHAR(255) NOT NULL COMMENT '脱敏问题摘要',
  status VARCHAR(16) NOT NULL DEFAULT 'pending' COMMENT '状态：pending待处理，resolved已解决，ignored已忽略',
  route_path VARCHAR(255) NULL COMMENT '站内处理上下文路由',
  created_by_user_id BIGINT NOT NULL COMMENT '创建任务的导入操作者',
  resolved_by_user_id BIGINT NULL COMMENT '最近处理人用户ID',
  resolved_at DATETIME NULL COMMENT '最近处理时间',
  created_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
  updated_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
  UNIQUE KEY uk_import_quality_task (tenant_id, import_job_id, task_key),
  INDEX idx_import_quality_job_status (tenant_id, import_job_id, status),
  INDEX idx_import_quality_tenant_status (tenant_id, status, created_at)
) COMMENT='CRM导入数据质量任务表';

CREATE TABLE crm_data_quality_task (
  id BIGINT PRIMARY KEY AUTO_INCREMENT COMMENT '治理任务ID',
  tenant_id BIGINT NOT NULL COMMENT '租户ID',
  task_key VARCHAR(180) NOT NULL COMMENT '治理任务幂等键',
  rule_code VARCHAR(64) NOT NULL COMMENT '规则编码',
  issue_type VARCHAR(32) NOT NULL COMMENT '问题类型',
  issue_label VARCHAR(64) NOT NULL COMMENT '问题中文标签',
  object_type VARCHAR(32) NOT NULL COMMENT '影响对象类型',
  object_id BIGINT NULL COMMENT '影响对象ID',
  owner_user_id BIGINT NULL COMMENT '负责人用户ID',
  field_code VARCHAR(64) NULL COMMENT '涉及字段编码',
  issue_summary VARCHAR(255) NOT NULL COMMENT '脱敏问题摘要',
  suggested_action VARCHAR(255) NOT NULL COMMENT '建议动作',
  status VARCHAR(16) NOT NULL DEFAULT 'pending' COMMENT '状态：pending待处理，resolved已解决，ignored已忽略',
  source_type VARCHAR(32) NOT NULL DEFAULT 'manual_scan' COMMENT '来源类型：manual_scan/import_job',
  source_id BIGINT NULL COMMENT '来源对象ID',
  source_line_number INT NULL COMMENT '来源行号',
  created_by_user_id BIGINT NOT NULL COMMENT '创建人用户ID',
  handled_by_user_id BIGINT NULL COMMENT '最近处理人用户ID',
  handled_at DATETIME NULL COMMENT '最近处理时间',
  handle_remark VARCHAR(500) NULL COMMENT '处理备注',
  created_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
  updated_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
  UNIQUE KEY uk_data_quality_task (tenant_id, task_key),
  INDEX idx_data_quality_status (tenant_id, status, issue_type),
  INDEX idx_data_quality_owner (tenant_id, owner_user_id, status),
  INDEX idx_data_quality_object (tenant_id, object_type, object_id)
) COMMENT='CRM数据质量治理任务表';

CREATE TABLE crm_member_sales_target (
  id BIGINT PRIMARY KEY AUTO_INCREMENT COMMENT '目标ID',
  tenant_id BIGINT NOT NULL COMMENT '租户ID',
  owner_user_id BIGINT NOT NULL COMMENT '目标成员用户ID',
  target_month CHAR(7) NOT NULL COMMENT '目标月份yyyy-MM',
  target_period_type VARCHAR(16) NOT NULL DEFAULT 'month' COMMENT '目标周期类型：month月，quarter季，year年',
  target_period_key VARCHAR(16) NOT NULL COMMENT '目标周期键',
  target_amount_cent BIGINT NOT NULL DEFAULT 0 COMMENT '目标成交金额分',
  updated_by BIGINT NULL COMMENT '最后更新人用户ID',
  updated_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
  UNIQUE KEY uk_tenant_owner_month (tenant_id, owner_user_id, target_month),
  INDEX idx_tenant_month (tenant_id, target_month)
) COMMENT='成员销售目标表';

CREATE TABLE crm_sales_pipeline (
  id BIGINT PRIMARY KEY AUTO_INCREMENT COMMENT '管道ID',
  tenant_id BIGINT NOT NULL COMMENT '租户ID',
  pipeline_code VARCHAR(64) NOT NULL COMMENT '管道编码',
  pipeline_name VARCHAR(128) NOT NULL COMMENT '管道名称',
  status VARCHAR(32) NOT NULL DEFAULT 'active' COMMENT '状态',
  created_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
  updated_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
  UNIQUE KEY uk_tenant_pipeline (tenant_id, pipeline_code),
  INDEX idx_tenant_pipeline_status (tenant_id, status)
) COMMENT='租户销售管道表';

CREATE TABLE crm_sales_stage (
  id BIGINT PRIMARY KEY AUTO_INCREMENT COMMENT '阶段ID',
  tenant_id BIGINT NOT NULL COMMENT '租户ID',
  pipeline_code VARCHAR(64) NOT NULL COMMENT '管道编码',
  stage_code VARCHAR(64) NOT NULL COMMENT '阶段编码',
  stage_name VARCHAR(64) NOT NULL COMMENT '阶段名称',
  stage_type VARCHAR(32) NOT NULL DEFAULT 'open' COMMENT '阶段类型：open推进中，won赢单，lost输单',
  win_probability INT NOT NULL DEFAULT 0 COMMENT '阶段赢率百分比',
  stay_limit_days INT NOT NULL DEFAULT 14 COMMENT '建议停留天数',
  required_fields VARCHAR(255) NOT NULL DEFAULT '' COMMENT '阶段推进必填字段',
  sort_order INT NOT NULL DEFAULT 0 COMMENT '阶段排序',
  status VARCHAR(32) NOT NULL DEFAULT 'active' COMMENT '状态',
  created_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
  updated_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
  UNIQUE KEY uk_tenant_pipeline_stage (tenant_id, pipeline_code, stage_code),
  INDEX idx_tenant_pipeline_sort (tenant_id, pipeline_code, sort_order)
) COMMENT='租户销售阶段表';

CREATE TABLE crm_loss_reason (
  id BIGINT PRIMARY KEY AUTO_INCREMENT COMMENT '原因ID',
  tenant_id BIGINT NOT NULL COMMENT '租户ID',
  reason_code VARCHAR(64) NOT NULL COMMENT '输单原因编码',
  reason_name VARCHAR(128) NOT NULL COMMENT '输单原因名称',
  sort_order INT NOT NULL DEFAULT 0 COMMENT '原因排序',
  status VARCHAR(32) NOT NULL DEFAULT 'active' COMMENT '状态',
  created_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
  updated_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
  UNIQUE KEY uk_tenant_loss_reason (tenant_id, reason_code),
  INDEX idx_tenant_loss_reason_sort (tenant_id, sort_order)
) COMMENT='租户输单原因表';

CREATE TABLE crm_customer_owner_history (
  id BIGINT PRIMARY KEY AUTO_INCREMENT COMMENT '历史ID',
  tenant_id BIGINT NOT NULL COMMENT '租户ID',
  customer_id BIGINT NOT NULL COMMENT '客户ID',
  from_owner_user_id BIGINT NULL COMMENT '原负责人用户ID',
  to_owner_user_id BIGINT NULL COMMENT '新负责人用户ID',
  actor_user_id BIGINT NOT NULL COMMENT '操作人用户ID',
  transfer_reason VARCHAR(255) NULL COMMENT '转移原因',
  changed_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '变更时间',
  INDEX idx_tenant_customer_changed (tenant_id, customer_id, changed_at),
  INDEX idx_tenant_to_owner (tenant_id, to_owner_user_id)
) COMMENT='客户负责人变更历史表';

CREATE TABLE crm_customer_lifecycle_history (
  id BIGINT PRIMARY KEY AUTO_INCREMENT COMMENT '生命周期历史ID',
  tenant_id BIGINT NOT NULL COMMENT '租户ID',
  customer_id BIGINT NOT NULL COMMENT '客户ID',
  from_stage VARCHAR(32) NULL COMMENT '原生命周期阶段',
  to_stage VARCHAR(32) NOT NULL COMMENT '新生命周期阶段',
  actor_user_id BIGINT NOT NULL COMMENT '操作人用户ID',
  change_reason VARCHAR(255) NULL COMMENT '变更原因',
  changed_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '变更时间',
  INDEX idx_tenant_customer_changed (tenant_id, customer_id, changed_at)
) COMMENT='客户生命周期变更历史表';

CREATE TABLE crm_customer_collaborator (
  id BIGINT PRIMARY KEY AUTO_INCREMENT COMMENT '协作人ID',
  tenant_id BIGINT NOT NULL COMMENT '租户ID',
  customer_id BIGINT NOT NULL COMMENT '客户ID',
  user_id BIGINT NOT NULL COMMENT '协作成员用户ID',
  permission VARCHAR(32) NOT NULL DEFAULT 'read' COMMENT '协作权限：read查看，follow跟进',
  status VARCHAR(32) NOT NULL DEFAULT 'active' COMMENT '状态：active有效，inactive停用',
  created_by BIGINT NOT NULL COMMENT '创建人用户ID',
  created_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
  UNIQUE KEY uk_customer_collaborator (tenant_id, customer_id, user_id),
  INDEX idx_tenant_customer_collaborator (tenant_id, customer_id, status),
  INDEX idx_tenant_collaborator_user (tenant_id, user_id, status)
) COMMENT='客户协作人表';

CREATE TABLE crm_object_sharing (
  id BIGINT PRIMARY KEY AUTO_INCREMENT COMMENT '协作关系ID',
  tenant_id BIGINT NOT NULL COMMENT '租户ID',
  object_type VARCHAR(32) NOT NULL COMMENT '对象类型：customer客户，opportunity商机，contract合同，ticket工单',
  object_id BIGINT NOT NULL COMMENT '对象ID',
  shared_user_id BIGINT NOT NULL COMMENT '协作成员用户ID',
  permission VARCHAR(32) NOT NULL DEFAULT 'read' COMMENT '协作权限：read查看，follow跟进，edit编辑',
  status VARCHAR(32) NOT NULL DEFAULT 'active' COMMENT '状态：active有效，inactive停用',
  created_by BIGINT NOT NULL COMMENT '创建人用户ID',
  created_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
  updated_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
  UNIQUE KEY uk_tenant_object_shared_user (tenant_id, object_type, object_id, shared_user_id),
  INDEX idx_tenant_shared_user (tenant_id, shared_user_id, object_type, status),
  INDEX idx_tenant_object_sharing (tenant_id, object_type, object_id, status)
) COMMENT='CRM对象协作人表';

CREATE TABLE crm_customer_note (
  id BIGINT PRIMARY KEY AUTO_INCREMENT COMMENT '备注ID',
  tenant_id BIGINT NOT NULL COMMENT '租户ID',
  customer_id BIGINT NOT NULL COMMENT '客户ID',
  actor_user_id BIGINT NOT NULL COMMENT '操作人用户ID',
  content VARCHAR(1000) NOT NULL COMMENT '备注内容',
  deleted TINYINT(1) NOT NULL DEFAULT 0 COMMENT '是否软删除',
  deleted_at DATETIME NULL COMMENT '软删除时间',
  deleted_by BIGINT NULL COMMENT '删除人用户ID',
  created_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
  INDEX idx_tenant_customer_deleted_created (tenant_id, customer_id, deleted, created_at)
) COMMENT='客户内部备注表';

CREATE TABLE crm_customer_attachment (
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

CREATE TABLE crm_attachment (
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

CREATE TABLE crm_customer_communication (
  id BIGINT PRIMARY KEY AUTO_INCREMENT COMMENT '沟通ID',
  tenant_id BIGINT NOT NULL COMMENT '租户ID',
  customer_id BIGINT NOT NULL COMMENT '客户ID',
  communication_type VARCHAR(32) NOT NULL COMMENT '沟通类型：phone电话，email邮件，meeting会议，im即时消息，other其他',
  content VARCHAR(1000) NOT NULL COMMENT '沟通内容',
  actor_user_id BIGINT NOT NULL COMMENT '记录人用户ID',
  communicated_at DATETIME NOT NULL COMMENT '沟通时间',
  created_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
  INDEX idx_tenant_customer_communicated (tenant_id, customer_id, communicated_at),
  INDEX idx_tenant_actor_created (tenant_id, actor_user_id, created_at)
) COMMENT='客户沟通记录表';

CREATE TABLE crm_customer_business_record (
  id BIGINT PRIMARY KEY AUTO_INCREMENT COMMENT '业务记录ID',
  tenant_id BIGINT NOT NULL COMMENT '租户ID',
  customer_id BIGINT NOT NULL COMMENT '客户ID',
  opportunity_id BIGINT NULL COMMENT '关联商机ID',
  record_name VARCHAR(128) NOT NULL COMMENT '业务记录名称',
  amount_cent BIGINT NOT NULL DEFAULT 0 COMMENT '金额分',
  record_status VARCHAR(32) NOT NULL COMMENT '业务状态',
  start_date DATE NULL COMMENT '开始日期',
  end_date DATE NULL COMMENT '结束日期',
  created_by_user_id BIGINT NOT NULL COMMENT '创建人用户ID',
  created_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
  INDEX idx_tenant_customer_business (tenant_id, customer_id, created_at),
  INDEX idx_tenant_opportunity_business (tenant_id, opportunity_id)
) COMMENT='客户业务记录表';

CREATE TABLE crm_product (
  id BIGINT PRIMARY KEY AUTO_INCREMENT COMMENT '产品ID',
  tenant_id BIGINT NOT NULL COMMENT '租户ID',
  name VARCHAR(128) NOT NULL COMMENT '产品名称',
  product_code VARCHAR(64) NOT NULL COMMENT '产品编码',
  product_type VARCHAR(32) NOT NULL COMMENT '产品类型：service服务，goods商品',
  standard_price_cent BIGINT NOT NULL DEFAULT 0 COMMENT '标准价分',
  unit VARCHAR(32) NULL COMMENT '计价单位',
  status VARCHAR(32) NOT NULL DEFAULT 'active' COMMENT '状态：active启用，inactive停用',
  description VARCHAR(500) NULL COMMENT '说明',
  created_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
  updated_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
  UNIQUE KEY uk_tenant_product_code (tenant_id, product_code),
  INDEX idx_tenant_product_status (tenant_id, status)
) COMMENT='CRM产品服务目录表';

CREATE TABLE crm_product_price_version (
  id BIGINT PRIMARY KEY AUTO_INCREMENT COMMENT '价格版本ID',
  tenant_id BIGINT NOT NULL COMMENT '租户ID',
  product_id BIGINT NOT NULL COMMENT '产品ID',
  version_no INT NOT NULL COMMENT '价格版本号',
  price_cent BIGINT NOT NULL DEFAULT 0 COMMENT '价格分',
  effective_date DATE NULL COMMENT '生效日期',
  expire_date DATE NULL COMMENT '失效日期',
  change_reason VARCHAR(500) NULL COMMENT '价格变更原因',
  created_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
  UNIQUE KEY uk_tenant_product_version (tenant_id, product_id, version_no),
  INDEX idx_tenant_product_price_version (tenant_id, product_id, created_at)
) COMMENT='CRM产品价格版本表';

CREATE TABLE crm_product_bundle_item (
  id BIGINT PRIMARY KEY AUTO_INCREMENT COMMENT '组合明细ID',
  tenant_id BIGINT NOT NULL COMMENT '租户ID',
  bundle_product_id BIGINT NOT NULL COMMENT '组合产品ID',
  component_product_id BIGINT NOT NULL COMMENT '组合成员产品ID',
  component_product_name VARCHAR(128) NOT NULL COMMENT '组合成员产品名称快照',
  quantity INT NOT NULL DEFAULT 1 COMMENT '成员数量',
  created_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
  INDEX idx_tenant_bundle_product (tenant_id, bundle_product_id),
  INDEX idx_tenant_bundle_component (tenant_id, component_product_id)
) COMMENT='CRM产品组合明细表';

CREATE TABLE crm_product_status_history (
  id BIGINT PRIMARY KEY AUTO_INCREMENT COMMENT '启停历史ID',
  tenant_id BIGINT NOT NULL COMMENT '租户ID',
  product_id BIGINT NOT NULL COMMENT '产品ID',
  from_status VARCHAR(32) NULL COMMENT '变更前状态',
  to_status VARCHAR(32) NOT NULL COMMENT '变更后状态',
  changed_by_user_id BIGINT NOT NULL COMMENT '操作人用户ID',
  change_reason VARCHAR(500) NULL COMMENT '状态变更原因',
  created_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
  INDEX idx_tenant_product_status_history (tenant_id, product_id, created_at)
) COMMENT='CRM产品启停历史表';

CREATE TABLE crm_opportunity_line_item (
  id BIGINT PRIMARY KEY AUTO_INCREMENT COMMENT '明细ID',
  tenant_id BIGINT NOT NULL COMMENT '租户ID',
  opportunity_id BIGINT NOT NULL COMMENT '商机ID',
  product_id BIGINT NOT NULL COMMENT '产品ID',
  product_name VARCHAR(128) NOT NULL COMMENT '产品名称快照',
  quantity INT NOT NULL DEFAULT 1 COMMENT '数量',
  unit_price_cent BIGINT NOT NULL DEFAULT 0 COMMENT '单价分',
  discount_rate INT NOT NULL DEFAULT 100 COMMENT '折扣百分比',
  amount_cent BIGINT NOT NULL DEFAULT 0 COMMENT '明细金额分',
  created_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
  INDEX idx_tenant_opportunity (tenant_id, opportunity_id),
  INDEX idx_tenant_product (tenant_id, product_id)
) COMMENT='商机产品明细表';

CREATE TABLE crm_quote (
  id BIGINT PRIMARY KEY AUTO_INCREMENT COMMENT '报价单ID',
  tenant_id BIGINT NOT NULL COMMENT '租户ID',
  opportunity_id BIGINT NOT NULL COMMENT '商机ID',
  quote_no VARCHAR(64) NOT NULL COMMENT '报价单编号',
  quote_name VARCHAR(128) NOT NULL COMMENT '报价单名称',
  quote_status VARCHAR(32) NOT NULL COMMENT '报价状态',
  total_amount_cent BIGINT NOT NULL DEFAULT 0 COMMENT '报价总金额分',
  version_no INT NOT NULL DEFAULT 1 COMMENT '报价版本号',
  source_quote_id BIGINT NULL COMMENT '来源报价ID',
  valid_until DATE NULL COMMENT '报价有效期',
  discount_reason VARCHAR(500) NULL COMMENT '折扣原因',
  created_by_user_id BIGINT NOT NULL COMMENT '创建人用户ID',
  created_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
  updated_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
  concurrency_version INT NOT NULL DEFAULT 1 COMMENT '并发控制版本',
  UNIQUE KEY uk_tenant_quote_no (tenant_id, quote_no),
  INDEX idx_tenant_opportunity_quote (tenant_id, opportunity_id, created_at),
  INDEX idx_tenant_quote_version (tenant_id, opportunity_id, version_no)
) COMMENT='CRM报价单表';

CREATE TABLE crm_quote_line_item (
  id BIGINT PRIMARY KEY AUTO_INCREMENT COMMENT '报价明细ID',
  tenant_id BIGINT NOT NULL COMMENT '租户ID',
  quote_id BIGINT NOT NULL COMMENT '报价单ID',
  source_line_item_id BIGINT NULL COMMENT '来源报价明细ID',
  product_id BIGINT NOT NULL COMMENT '产品ID',
  product_name VARCHAR(128) NOT NULL COMMENT '产品名称快照',
  quantity INT NOT NULL DEFAULT 1 COMMENT '数量',
  unit_price_cent BIGINT NOT NULL DEFAULT 0 COMMENT '单价分',
  discount_rate INT NOT NULL DEFAULT 100 COMMENT '折扣百分比',
  amount_cent BIGINT NOT NULL DEFAULT 0 COMMENT '明细金额分',
  created_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
  INDEX idx_tenant_quote (tenant_id, quote_id)
) COMMENT='报价单明细表';

CREATE TABLE crm_quote_status_history (
  id BIGINT PRIMARY KEY AUTO_INCREMENT COMMENT '报价状态历史ID',
  tenant_id BIGINT NOT NULL COMMENT '租户ID',
  quote_id BIGINT NOT NULL COMMENT '报价单ID',
  from_status VARCHAR(32) NULL COMMENT '变更前状态',
  to_status VARCHAR(32) NOT NULL COMMENT '变更后状态',
  changed_by_user_id BIGINT NOT NULL COMMENT '操作人用户ID',
  change_reason VARCHAR(500) NULL COMMENT '状态变更原因',
  created_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
  INDEX idx_tenant_quote_status_history (tenant_id, quote_id, created_at)
) COMMENT='CRM报价状态历史表';

CREATE TABLE crm_contract (
  id BIGINT PRIMARY KEY AUTO_INCREMENT COMMENT '合同ID',
  tenant_id BIGINT NOT NULL COMMENT '租户ID',
  customer_id BIGINT NOT NULL COMMENT '客户ID',
  opportunity_id BIGINT NOT NULL COMMENT '商机ID',
  quote_id BIGINT NULL COMMENT '报价单ID',
  contract_no VARCHAR(64) NOT NULL COMMENT '合同编号',
  contract_name VARCHAR(128) NOT NULL COMMENT '合同名称',
  contract_type VARCHAR(32) NULL COMMENT '合同类型编码',
  amount_cent BIGINT NOT NULL DEFAULT 0 COMMENT '合同金额分',
  signed_date DATE NULL COMMENT '签约日期',
  effective_date DATE NULL COMMENT '生效日期',
  expire_date DATE NULL COMMENT '到期日期',
  contract_status VARCHAR(32) NOT NULL COMMENT '合同状态',
  version_no INT NOT NULL DEFAULT 1 COMMENT '合同版本号',
  source_contract_id BIGINT NULL COMMENT '来源合同ID',
  change_type VARCHAR(32) NULL COMMENT '合同版本类型：new新签，change变更，renewal续签',
  change_reason VARCHAR(500) NULL COMMENT '合同变更或续签原因',
  terminate_reason VARCHAR(500) NULL COMMENT '合同终止原因',
  void_reason VARCHAR(500) NULL COMMENT '合同作废原因',
  approval_status VARCHAR(32) NULL COMMENT '合同审批状态',
  attachment_template_code VARCHAR(64) NULL COMMENT '合同附件模板编码',
  owner_user_id BIGINT NOT NULL COMMENT '负责人用户ID',
  remark VARCHAR(500) NULL COMMENT '合同备注',
  created_by_user_id BIGINT NOT NULL COMMENT '创建人用户ID',
  created_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
  updated_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
  concurrency_version INT NOT NULL DEFAULT 1 COMMENT '并发控制版本',
  UNIQUE KEY uk_tenant_contract_no (tenant_id, contract_no),
  INDEX idx_tenant_customer_contract (tenant_id, customer_id, created_at),
  INDEX idx_tenant_opportunity_contract (tenant_id, opportunity_id),
  INDEX idx_tenant_source_contract (tenant_id, source_contract_id, version_no)
) COMMENT='CRM合同记录表';

CREATE TABLE crm_contract_status_history (
  id BIGINT PRIMARY KEY AUTO_INCREMENT COMMENT '合同状态历史ID',
  tenant_id BIGINT NOT NULL COMMENT '租户ID',
  contract_id BIGINT NOT NULL COMMENT '合同ID',
  from_status VARCHAR(32) NULL COMMENT '变更前状态',
  to_status VARCHAR(32) NOT NULL COMMENT '变更后状态',
  changed_by_user_id BIGINT NOT NULL COMMENT '操作人用户ID',
  change_reason VARCHAR(500) NULL COMMENT '状态变更原因',
  created_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
  INDEX idx_tenant_contract_status_history (tenant_id, contract_id, created_at)
) COMMENT='CRM合同状态历史表';

CREATE TABLE crm_approval_definition (
  id BIGINT PRIMARY KEY AUTO_INCREMENT COMMENT '审批定义ID',
  tenant_id BIGINT NOT NULL COMMENT '租户ID',
  object_type VARCHAR(32) NOT NULL COMMENT '审批对象类型：quote报价，contract合同，contract_void合同作废，customer_transfer客户转移，handover_review交接复核，quote_discount折扣，bulk_operation批量操作',
  definition_name VARCHAR(128) NOT NULL COMMENT '审批定义名称',
  approver_role_code VARCHAR(64) NOT NULL COMMENT '审批角色编码',
  active TINYINT(1) NOT NULL DEFAULT 1 COMMENT '是否启用',
  created_by_user_id BIGINT NOT NULL COMMENT '创建人用户ID',
  created_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
  updated_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
  UNIQUE KEY uk_tenant_object_definition (tenant_id, object_type, definition_name),
  INDEX idx_tenant_object_active (tenant_id, object_type, active)
) COMMENT='CRM审批定义表';

CREATE TABLE crm_approval_instance (
  id BIGINT PRIMARY KEY AUTO_INCREMENT COMMENT '审批实例ID',
  tenant_id BIGINT NOT NULL COMMENT '租户ID',
  definition_id BIGINT NOT NULL COMMENT '审批定义ID',
  object_type VARCHAR(32) NOT NULL COMMENT '审批对象类型',
  object_id BIGINT NOT NULL COMMENT '审批对象ID',
  initiator_user_id BIGINT NOT NULL COMMENT '发起人用户ID',
  instance_status VARCHAR(32) NOT NULL COMMENT '审批实例状态',
  current_approver_role_code VARCHAR(64) NOT NULL COMMENT '当前审批角色编码',
  created_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
  updated_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
  concurrency_version INT NOT NULL DEFAULT 1 COMMENT '并发控制版本',
  INDEX idx_tenant_object_approval (tenant_id, object_type, object_id, instance_status),
  INDEX idx_tenant_status_created (tenant_id, instance_status, created_at)
) COMMENT='CRM审批实例表';

CREATE TABLE crm_approval_node (
  id BIGINT PRIMARY KEY AUTO_INCREMENT COMMENT '审批节点ID',
  tenant_id BIGINT NOT NULL COMMENT '租户ID',
  instance_id BIGINT NOT NULL COMMENT '审批实例ID',
  node_order INT NOT NULL DEFAULT 1 COMMENT '节点顺序',
  approver_role_code VARCHAR(64) NOT NULL COMMENT '审批角色编码',
  node_status VARCHAR(32) NOT NULL COMMENT '节点状态',
  created_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
  updated_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
  INDEX idx_tenant_instance_node (tenant_id, instance_id, node_order)
) COMMENT='CRM审批节点表';

CREATE TABLE crm_approval_action_record (
  id BIGINT PRIMARY KEY AUTO_INCREMENT COMMENT '审批操作记录ID',
  tenant_id BIGINT NOT NULL COMMENT '租户ID',
  instance_id BIGINT NOT NULL COMMENT '审批实例ID',
  actor_user_id BIGINT NOT NULL COMMENT '操作人用户ID',
  action_type VARCHAR(32) NOT NULL COMMENT '操作类型：submit提交，approve通过，reject拒绝',
  action_comment VARCHAR(500) NULL COMMENT '操作备注',
  from_status VARCHAR(32) NULL COMMENT '操作前状态',
  to_status VARCHAR(32) NOT NULL COMMENT '操作后状态',
  created_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
  INDEX idx_tenant_instance_action (tenant_id, instance_id, created_at)
) COMMENT='CRM审批操作记录表';

CREATE TABLE crm_approval_rule (
  id BIGINT PRIMARY KEY AUTO_INCREMENT COMMENT '审批规则ID',
  tenant_id BIGINT NOT NULL COMMENT '租户ID',
  quote_discount_threshold_rate INT NOT NULL DEFAULT 80 COMMENT '报价折扣审批阈值百分比',
  contract_amount_threshold_cent BIGINT NOT NULL DEFAULT 0 COMMENT '合同金额审批阈值分',
  approver_role_code VARCHAR(64) NOT NULL COMMENT '审批角色编码',
  updated_by BIGINT NULL COMMENT '最后更新人用户ID',
  updated_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
  UNIQUE KEY uk_tenant_approval_rule (tenant_id)
) COMMENT='CRM审批阈值规则表';

CREATE TABLE crm_ticket (
  id BIGINT PRIMARY KEY AUTO_INCREMENT COMMENT '工单ID',
  tenant_id BIGINT NOT NULL COMMENT '租户ID',
  ticket_no VARCHAR(64) NOT NULL COMMENT '工单编号',
  customer_id BIGINT NOT NULL COMMENT '客户ID',
  contact_id BIGINT NULL COMMENT '联系人ID',
  title VARCHAR(128) NOT NULL COMMENT '工单标题',
  issue_type VARCHAR(64) NOT NULL COMMENT '问题类型',
  priority VARCHAR(32) NOT NULL COMMENT '工单优先级',
  ticket_status VARCHAR(32) NOT NULL COMMENT '工单状态',
  owner_user_id BIGINT NOT NULL COMMENT '负责人用户ID',
  queue_code VARCHAR(64) NOT NULL DEFAULT 'default' COMMENT '工单队列编码',
  first_response_due_at DATETIME NULL COMMENT '首次响应截止时间',
  resolve_due_at DATETIME NULL COMMENT '解决截止时间',
  sla_paused TINYINT(1) NOT NULL DEFAULT 0 COMMENT 'SLA是否暂停',
  sla_pause_reason VARCHAR(128) NULL COMMENT 'SLA暂停原因',
  sla_breached TINYINT(1) NOT NULL DEFAULT 0 COMMENT 'SLA是否超时',
  escalation_level INT NOT NULL DEFAULT 0 COMMENT '升级级别',
  escalation_reason VARCHAR(128) NULL COMMENT '升级原因',
  handling_template_code VARCHAR(64) NULL COMMENT '处理模板编码',
  close_reason VARCHAR(128) NULL COMMENT '关闭原因',
  reopen_reason VARCHAR(128) NULL COMMENT '最近复开原因',
  reopen_count INT NOT NULL DEFAULT 0 COMMENT '复开次数',
  source VARCHAR(32) NOT NULL DEFAULT 'manual' COMMENT '工单来源',
  created_by_user_id BIGINT NOT NULL COMMENT '创建人用户ID',
  created_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
  updated_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
  UNIQUE KEY uk_tenant_ticket_no (tenant_id, ticket_no),
  INDEX idx_tenant_customer_ticket (tenant_id, customer_id, created_at),
  INDEX idx_tenant_owner_status_due (tenant_id, owner_user_id, ticket_status, resolve_due_at)
) COMMENT='CRM客户工单表';

CREATE TABLE crm_ticket_record (
  id BIGINT PRIMARY KEY AUTO_INCREMENT COMMENT '工单处理记录ID',
  tenant_id BIGINT NOT NULL COMMENT '租户ID',
  ticket_id BIGINT NOT NULL COMMENT '工单ID',
  actor_user_id BIGINT NOT NULL COMMENT '操作人用户ID',
  action_type VARCHAR(32) NOT NULL COMMENT '处理动作',
  from_status VARCHAR(32) NULL COMMENT '变更前状态',
  to_status VARCHAR(32) NOT NULL COMMENT '变更后状态',
  content VARCHAR(1000) NULL COMMENT '处理内容',
  created_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
  INDEX idx_tenant_ticket_record (tenant_id, ticket_id, created_at)
) COMMENT='CRM工单处理记录表';

CREATE TABLE crm_ticket_sla_rule (
  id BIGINT PRIMARY KEY AUTO_INCREMENT COMMENT 'SLA规则ID',
  tenant_id BIGINT NOT NULL COMMENT '租户ID',
  priority VARCHAR(32) NOT NULL COMMENT '工单优先级',
  first_response_hours INT NOT NULL DEFAULT 4 COMMENT '首次响应时限小时',
  resolve_hours INT NOT NULL DEFAULT 48 COMMENT '解决时限小时',
  business_calendar_code VARCHAR(64) NOT NULL DEFAULT 'natural_hours' COMMENT '业务时间日历编码',
  business_start_hour INT NOT NULL DEFAULT 9 COMMENT '业务开始小时',
  business_end_hour INT NOT NULL DEFAULT 18 COMMENT '业务结束小时',
  include_weekend TINYINT(1) NOT NULL DEFAULT 1 COMMENT '是否包含周末',
  updated_by BIGINT NULL COMMENT '最后更新人用户ID',
  updated_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
  UNIQUE KEY uk_tenant_ticket_priority (tenant_id, priority)
) COMMENT='CRM工单SLA规则表';

CREATE TABLE crm_customer_success_visit (
  id BIGINT PRIMARY KEY AUTO_INCREMENT COMMENT '客户成功回访ID',
  tenant_id BIGINT NOT NULL COMMENT '租户ID',
  customer_id BIGINT NOT NULL COMMENT '客户ID',
  target_type VARCHAR(32) NOT NULL COMMENT '回访目标类型',
  target_id BIGINT NOT NULL COMMENT '回访目标ID',
  satisfaction_score INT NOT NULL COMMENT '满意度评分1到5',
  issue_summary VARCHAR(1000) NOT NULL COMMENT '问题摘要',
  next_action VARCHAR(1000) NOT NULL COMMENT '下一步动作',
  visitor_user_id BIGINT NOT NULL COMMENT '回访人用户ID',
  visited_at DATETIME NOT NULL COMMENT '回访时间',
  created_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
  updated_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
  INDEX idx_tenant_customer_visit (tenant_id, customer_id, visited_at),
  INDEX idx_tenant_target_visit (tenant_id, target_type, target_id)
) COMMENT='CRM客户成功回访记录表';

CREATE TABLE crm_visit_plan (
  id BIGINT PRIMARY KEY AUTO_INCREMENT COMMENT '拜访计划ID',
  tenant_id BIGINT NOT NULL COMMENT '租户ID',
  visit_no VARCHAR(64) NOT NULL COMMENT '拜访计划编号',
  customer_id BIGINT NOT NULL COMMENT '客户ID',
  contact_id BIGINT NULL COMMENT '联系人ID',
  owner_user_id BIGINT NOT NULL COMMENT '负责人用户ID',
  planned_at DATETIME NOT NULL COMMENT '计划拜访时间',
  purpose VARCHAR(255) NOT NULL COMMENT '拜访目的',
  visit_status VARCHAR(32) NOT NULL DEFAULT 'planned' COMMENT '拜访状态：planned计划中，checked_in已签到，completed已完成，cancelled已取消',
  created_by_user_id BIGINT NOT NULL COMMENT '创建人用户ID',
  created_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
  updated_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
  UNIQUE KEY uk_tenant_visit_no (tenant_id, visit_no),
  INDEX idx_tenant_visit_owner_day (tenant_id, owner_user_id, planned_at),
  INDEX idx_tenant_visit_customer (tenant_id, customer_id, planned_at)
) COMMENT='CRM拜访计划表';

CREATE TABLE crm_visit_checkin (
  id BIGINT PRIMARY KEY AUTO_INCREMENT COMMENT '拜访签到ID',
  tenant_id BIGINT NOT NULL COMMENT '租户ID',
  visit_plan_id BIGINT NOT NULL COMMENT '拜访计划ID',
  customer_id BIGINT NOT NULL COMMENT '客户ID',
  actor_user_id BIGINT NOT NULL COMMENT '签到人用户ID',
  location_text VARCHAR(255) NOT NULL COMMENT '位置文本',
  longitude VARCHAR(32) NULL COMMENT '经度',
  latitude VARCHAR(32) NULL COMMENT '纬度',
  remark VARCHAR(1000) NULL COMMENT '签到备注',
  attachment_meta TEXT NULL COMMENT '附件元数据JSON',
  checked_in_at DATETIME NOT NULL COMMENT '签到时间',
  created_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
  INDEX idx_tenant_visit_checkin_plan (tenant_id, visit_plan_id, checked_in_at),
  INDEX idx_tenant_visit_checkin_customer (tenant_id, customer_id, checked_in_at)
) COMMENT='CRM拜访签到表';

CREATE TABLE crm_visit_result (
  id BIGINT PRIMARY KEY AUTO_INCREMENT COMMENT '拜访结果ID',
  tenant_id BIGINT NOT NULL COMMENT '租户ID',
  visit_plan_id BIGINT NOT NULL COMMENT '拜访计划ID',
  customer_id BIGINT NOT NULL COMMENT '客户ID',
  owner_user_id BIGINT NOT NULL COMMENT '负责人用户ID',
  result_summary VARCHAR(1000) NOT NULL COMMENT '拜访结果摘要',
  customer_feedback VARCHAR(1000) NOT NULL COMMENT '客户反馈',
  next_action VARCHAR(1000) NOT NULL COMMENT '下一步动作',
  next_follow_at DATETIME NULL COMMENT '下次跟进时间',
  created_by_user_id BIGINT NOT NULL COMMENT '创建人用户ID',
  created_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
  INDEX idx_tenant_visit_result_plan (tenant_id, visit_plan_id),
  INDEX idx_tenant_visit_result_customer (tenant_id, customer_id, created_at)
) COMMENT='CRM拜访结果表';

CREATE TABLE crm_offline_draft (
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

CREATE TABLE crm_sales_content (
  id BIGINT PRIMARY KEY AUTO_INCREMENT COMMENT '销售内容ID',
  tenant_id BIGINT NOT NULL COMMENT '租户ID',
  content_code VARCHAR(64) NOT NULL COMMENT '租户内内容编码',
  content_type VARCHAR(32) NOT NULL COMMENT '内容类型：talk话术，quote报价说明，renewal续约模板，ticket工单模板',
  title VARCHAR(128) NOT NULL COMMENT '标题',
  content_body TEXT NOT NULL COMMENT '站内内容正文',
  applicable_industries VARCHAR(500) NULL COMMENT '适用行业编码，逗号分隔',
  applicable_stages VARCHAR(500) NULL COMMENT '适用阶段编码，逗号分隔',
  applicable_customer_types VARCHAR(500) NULL COMMENT '适用客户类型编码，逗号分隔',
  visible_roles VARCHAR(500) NULL COMMENT '可见角色编码，逗号分隔',
  enabled TINYINT(1) NOT NULL DEFAULT 1 COMMENT '是否启用',
  version_no INT NOT NULL DEFAULT 1 COMMENT '内容版本号',
  sort_order INT NOT NULL DEFAULT 0 COMMENT '推荐排序',
  created_by_user_id BIGINT NOT NULL COMMENT '创建人用户ID',
  updated_by_user_id BIGINT NOT NULL COMMENT '最后更新人用户ID',
  created_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
  updated_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
  UNIQUE KEY uk_sales_content_tenant_code (tenant_id, content_code),
  INDEX idx_sales_content_tenant_type_status (tenant_id, content_type, enabled, sort_order)
) COMMENT='CRM销售内容库表';

CREATE TABLE crm_playbook_checklist (
  id BIGINT PRIMARY KEY AUTO_INCREMENT COMMENT 'Playbook检查项ID',
  tenant_id BIGINT NOT NULL COMMENT '租户ID',
  checklist_code VARCHAR(64) NOT NULL COMMENT '租户内检查项编码',
  scene_type VARCHAR(32) NOT NULL COMMENT '场景：stage阶段推进，quote报价确认，renewal续约处理，ticket工单关闭',
  title VARCHAR(128) NOT NULL COMMENT '检查项标题',
  description VARCHAR(1000) NULL COMMENT '检查项说明',
  applicable_stages VARCHAR(500) NULL COMMENT '适用阶段编码，逗号分隔',
  applicable_roles VARCHAR(500) NULL COMMENT '适用角色编码，逗号分隔',
  required_flag TINYINT(1) NOT NULL DEFAULT 0 COMMENT '是否必填检查项',
  default_owner_role VARCHAR(64) NULL COMMENT '默认负责人角色',
  due_days INT NOT NULL DEFAULT 0 COMMENT '默认截止天数',
  enabled TINYINT(1) NOT NULL DEFAULT 1 COMMENT '是否启用',
  version_no INT NOT NULL DEFAULT 1 COMMENT '检查项版本号',
  sort_order INT NOT NULL DEFAULT 0 COMMENT '展示排序',
  created_by_user_id BIGINT NOT NULL COMMENT '创建人用户ID',
  updated_by_user_id BIGINT NOT NULL COMMENT '最后更新人用户ID',
  created_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
  updated_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
  UNIQUE KEY uk_playbook_checklist_tenant_code (tenant_id, checklist_code),
  INDEX idx_playbook_checklist_scene (tenant_id, scene_type, enabled, sort_order)
) COMMENT='CRM Playbook检查清单表';

CREATE TABLE crm_playbook_execution (
  id BIGINT PRIMARY KEY AUTO_INCREMENT COMMENT 'Playbook执行ID',
  tenant_id BIGINT NOT NULL COMMENT '租户ID',
  checklist_id BIGINT NOT NULL COMMENT '检查项ID',
  object_type VARCHAR(32) NOT NULL COMMENT '关联对象类型',
  object_id BIGINT NOT NULL COMMENT '关联对象ID',
  execution_status VARCHAR(32) NOT NULL DEFAULT 'pending' COMMENT '执行状态：pending待完成，completed已完成，skipped已跳过',
  owner_user_id BIGINT NOT NULL COMMENT '负责人用户ID',
  due_at DATETIME NULL COMMENT '截止时间',
  skip_reason VARCHAR(500) NULL COMMENT '跳过原因',
  recommendation_reason VARCHAR(500) NULL COMMENT '推荐原因',
  completed_by_user_id BIGINT NULL COMMENT '完成人用户ID',
  completed_at DATETIME NULL COMMENT '完成时间',
  created_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
  updated_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
  UNIQUE KEY uk_playbook_execution_object (tenant_id, checklist_id, object_type, object_id),
  INDEX idx_playbook_execution_owner_status (tenant_id, owner_user_id, execution_status, due_at),
  INDEX idx_playbook_execution_object (tenant_id, object_type, object_id, execution_status)
) COMMENT='CRM Playbook执行记录表';

CREATE TABLE crm_sales_content_usage (
  id BIGINT PRIMARY KEY AUTO_INCREMENT COMMENT '销售内容使用记录ID',
  tenant_id BIGINT NOT NULL COMMENT '租户ID',
  content_id BIGINT NULL COMMENT '销售内容ID',
  checklist_id BIGINT NULL COMMENT '检查项ID',
  object_type VARCHAR(32) NOT NULL COMMENT '关联对象类型',
  object_id BIGINT NOT NULL COMMENT '关联对象ID',
  action_type VARCHAR(32) NOT NULL COMMENT '动作：view查看，copy复制，apply应用，complete完成，skip跳过，result对象结果',
  actor_user_id BIGINT NOT NULL COMMENT '操作者用户ID',
  actor_role_code VARCHAR(64) NOT NULL COMMENT '操作者角色编码',
  object_result VARCHAR(64) NULL COMMENT '对象结果摘要',
  created_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '记录时间',
  INDEX idx_sales_content_usage_content (tenant_id, content_id, action_type, created_at),
  INDEX idx_sales_content_usage_checklist (tenant_id, checklist_id, action_type, created_at),
  INDEX idx_sales_content_usage_object (tenant_id, object_type, object_id, created_at)
) COMMENT='CRM销售内容使用记录表';

CREATE TABLE integration_api_key (
  id BIGINT PRIMARY KEY AUTO_INCREMENT COMMENT 'API Key ID',
  tenant_id BIGINT NOT NULL COMMENT '租户ID',
  key_name VARCHAR(128) NOT NULL COMMENT '密钥名称',
  key_hash VARCHAR(128) NOT NULL COMMENT '密钥哈希',
  scope_config VARCHAR(1000) NOT NULL COMMENT '权限范围',
  key_status VARCHAR(32) NOT NULL DEFAULT 'active' COMMENT '状态',
  created_by_user_id BIGINT NOT NULL COMMENT '创建人用户ID',
  last_used_at DATETIME NULL COMMENT '最近使用时间',
  created_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
  UNIQUE KEY uk_api_key_hash (key_hash),
  INDEX idx_tenant_api_key (tenant_id, key_status)
) COMMENT='集成API密钥表';

CREATE TABLE integration_api_usage_log (
  id BIGINT PRIMARY KEY AUTO_INCREMENT COMMENT 'API调用日志ID',
  tenant_id BIGINT NOT NULL COMMENT '租户ID',
  api_key_id BIGINT NOT NULL COMMENT 'API Key ID',
  request_path VARCHAR(255) NOT NULL COMMENT '请求路径',
  status_code INT NOT NULL COMMENT '响应状态',
  duration_ms BIGINT NOT NULL DEFAULT 0 COMMENT '耗时毫秒',
  error_message VARCHAR(500) NULL COMMENT '脱敏错误信息',
  created_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
  INDEX idx_tenant_api_usage (tenant_id, api_key_id, created_at)
) COMMENT='集成API调用日志表';

CREATE TABLE integration_webhook_subscription (
  id BIGINT PRIMARY KEY AUTO_INCREMENT COMMENT 'Webhook订阅ID',
  tenant_id BIGINT NOT NULL COMMENT '租户ID',
  subscription_name VARCHAR(128) NOT NULL COMMENT '订阅名称',
  event_code VARCHAR(64) NOT NULL COMMENT '事件编码',
  target_url VARCHAR(255) NOT NULL COMMENT '目标地址',
  subscription_status VARCHAR(32) NOT NULL DEFAULT 'active' COMMENT '状态',
  created_by_user_id BIGINT NOT NULL COMMENT '创建人用户ID',
  created_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
  INDEX idx_tenant_webhook_event (tenant_id, event_code, subscription_status)
) COMMENT='集成Webhook订阅表';

CREATE TABLE integration_webhook_delivery_log (
  id BIGINT PRIMARY KEY AUTO_INCREMENT COMMENT 'Webhook投递日志ID',
  tenant_id BIGINT NOT NULL COMMENT '租户ID',
  subscription_id BIGINT NOT NULL COMMENT '订阅ID',
  event_code VARCHAR(64) NOT NULL COMMENT '事件编码',
  object_id BIGINT NULL COMMENT '业务对象ID',
  payload_json TEXT NULL COMMENT '投递载荷JSON',
  delivery_status VARCHAR(32) NOT NULL DEFAULT 'pending' COMMENT '投递状态',
  failure_reason VARCHAR(500) NULL COMMENT '失败原因',
  created_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
  INDEX idx_tenant_webhook_delivery (tenant_id, event_code, created_at)
) COMMENT='集成Webhook投递日志表';

CREATE TABLE crm_object_layout (
  id BIGINT PRIMARY KEY AUTO_INCREMENT COMMENT '对象布局ID',
  tenant_id BIGINT NOT NULL COMMENT '租户ID',
  object_type VARCHAR(32) NOT NULL COMMENT 'CRM对象类型',
  layout_name VARCHAR(128) NOT NULL COMMENT '布局名称',
  field_groups TEXT NOT NULL COMMENT '字段分组配置JSON',
  status VARCHAR(32) NOT NULL DEFAULT 'active' COMMENT '状态',
  created_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
  updated_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
  INDEX idx_tenant_object_layout (tenant_id, object_type, status)
) COMMENT='CRM对象布局配置表';

CREATE TABLE crm_field_rule (
  id BIGINT PRIMARY KEY AUTO_INCREMENT COMMENT '字段规则ID',
  tenant_id BIGINT NOT NULL COMMENT '租户ID',
  object_type VARCHAR(32) NOT NULL COMMENT 'CRM对象类型',
  rule_type VARCHAR(32) NOT NULL COMMENT '规则类型',
  field_code VARCHAR(128) NOT NULL COMMENT '字段编码',
  condition_status VARCHAR(64) NULL COMMENT '生效状态条件',
  condition_stage VARCHAR(64) NULL COMMENT '生效阶段条件',
  condition_role VARCHAR(64) NULL COMMENT '生效角色条件',
  rule_config TEXT NULL COMMENT '规则配置JSON',
  status VARCHAR(32) NOT NULL DEFAULT 'active' COMMENT '状态',
  created_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
  updated_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
  INDEX idx_tenant_object_rule (tenant_id, object_type, rule_type, status)
) COMMENT='CRM字段规则配置表';

CREATE TABLE crm_tenant_business_config (
  id BIGINT PRIMARY KEY AUTO_INCREMENT COMMENT '配置ID',
  tenant_id BIGINT NULL COMMENT '租户ID，NULL表示平台默认配置',
  config_category VARCHAR(64) NOT NULL COMMENT '配置分类',
  config_key VARCHAR(128) NOT NULL COMMENT '配置键',
  config_value TEXT NOT NULL COMMENT '配置值',
  enabled TINYINT NOT NULL DEFAULT 1 COMMENT '是否启用',
  version INT NOT NULL DEFAULT 1 COMMENT '配置版本',
  config_source VARCHAR(32) NOT NULL DEFAULT 'tenant' COMMENT '配置来源：platform平台默认，tenant租户覆盖',
  created_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
  updated_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
  UNIQUE KEY uk_tenant_config_key (tenant_id, config_category, config_key),
  INDEX idx_config_category_key (config_category, config_key)
) COMMENT='租户业务配置中心表';

CREATE TABLE crm_tenant_dictionary_item (
  id BIGINT PRIMARY KEY AUTO_INCREMENT COMMENT '字典项ID',
  tenant_id BIGINT NULL COMMENT '租户ID，NULL表示平台默认字典',
  dictionary_type VARCHAR(64) NOT NULL COMMENT '字典类型',
  item_code VARCHAR(64) NOT NULL COMMENT '字典项编码',
  item_name VARCHAR(128) NOT NULL COMMENT '字典项名称',
  sort_order INT NOT NULL DEFAULT 0 COMMENT '排序值',
  enabled TINYINT NOT NULL DEFAULT 1 COMMENT '是否启用',
  built_in TINYINT NOT NULL DEFAULT 0 COMMENT '是否系统内置',
  created_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
  updated_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
  UNIQUE KEY uk_tenant_dictionary_item (tenant_id, dictionary_type, item_code),
  INDEX idx_dictionary_type_sort (dictionary_type, sort_order)
) COMMENT='租户业务字典项表';

CREATE TABLE crm_tenant_stage_config (
  id BIGINT PRIMARY KEY AUTO_INCREMENT COMMENT '阶段配置ID',
  tenant_id BIGINT NULL COMMENT '租户ID，NULL表示平台默认阶段',
  stage_group VARCHAR(64) NOT NULL COMMENT '阶段分组',
  stage_code VARCHAR(64) NOT NULL COMMENT '阶段编码',
  stage_name VARCHAR(128) NOT NULL COMMENT '阶段名称',
  stage_type VARCHAR(32) NOT NULL DEFAULT 'open' COMMENT '阶段类型：open推进中，won赢单，lost输单，closed关闭',
  sort_order INT NOT NULL DEFAULT 0 COMMENT '排序值',
  default_stage TINYINT NOT NULL DEFAULT 0 COMMENT '是否默认阶段',
  enabled TINYINT NOT NULL DEFAULT 1 COMMENT '是否启用',
  built_in TINYINT NOT NULL DEFAULT 0 COMMENT '是否系统内置',
  created_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
  updated_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
  UNIQUE KEY uk_tenant_stage_config (tenant_id, stage_group, stage_code),
  INDEX idx_stage_group_sort (stage_group, sort_order)
) COMMENT='租户阶段配置表';

CREATE TABLE crm_tenant_field_config (
  id BIGINT PRIMARY KEY AUTO_INCREMENT COMMENT '字段配置ID',
  tenant_id BIGINT NULL COMMENT '租户ID，NULL表示平台默认字段',
  user_id BIGINT NULL COMMENT '用户ID，NULL表示租户级配置',
  object_type VARCHAR(32) NOT NULL COMMENT 'CRM对象类型',
  field_code VARCHAR(128) NOT NULL COMMENT '字段编码',
  display_name VARCHAR(128) NOT NULL COMMENT '字段显示名称',
  visible TINYINT NOT NULL DEFAULT 1 COMMENT '是否显示',
  sort_order INT NOT NULL DEFAULT 0 COMMENT '排序值',
  default_hidden TINYINT NOT NULL DEFAULT 0 COMMENT '是否默认隐藏',
  sensitive_field TINYINT NOT NULL DEFAULT 0 COMMENT '是否敏感字段',
  scope VARCHAR(32) NOT NULL DEFAULT 'tenant' COMMENT '配置范围：tenant租户，user用户',
  created_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
  updated_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
  UNIQUE KEY uk_tenant_user_object_field (tenant_id, user_id, object_type, field_code, scope),
  INDEX idx_tenant_object_field_sort (tenant_id, object_type, scope, sort_order)
) COMMENT='租户字段显示配置表';

CREATE TABLE crm_tenant_numbering_rule (
  id BIGINT PRIMARY KEY AUTO_INCREMENT COMMENT '编号规则ID',
  tenant_id BIGINT NOT NULL COMMENT '租户ID',
  object_type VARCHAR(32) NOT NULL COMMENT '编号对象类型',
  prefix VARCHAR(32) NOT NULL COMMENT '编号前缀',
  date_pattern VARCHAR(16) NOT NULL COMMENT '日期片段格式',
  sequence_value INT NOT NULL DEFAULT 0 COMMENT '当前序列值',
  min_width INT NOT NULL DEFAULT 4 COMMENT '序列最小位数',
  enabled TINYINT NOT NULL DEFAULT 1 COMMENT '是否启用',
  created_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
  updated_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
  UNIQUE KEY uk_tenant_numbering_object (tenant_id, object_type),
  INDEX idx_tenant_numbering_enabled (tenant_id, enabled)
) COMMENT='租户自动编号规则表';

CREATE TABLE crm_tenant_initialization_status (
  id BIGINT PRIMARY KEY AUTO_INCREMENT COMMENT '初始化状态ID',
  tenant_id BIGINT NOT NULL COMMENT '租户ID',
  template_version VARCHAR(32) NOT NULL COMMENT '模板版本',
  status VARCHAR(32) NOT NULL DEFAULT 'pending' COMMENT '状态：pending待初始化，success成功，failed失败',
  created_count INT NOT NULL DEFAULT 0 COMMENT '本次创建配置数量',
  skipped_count INT NOT NULL DEFAULT 0 COMMENT '本次跳过配置数量',
  last_error VARCHAR(500) NULL COMMENT '最近失败错误摘要',
  reason VARCHAR(255) NULL COMMENT '初始化原因',
  initialized_at DATETIME NULL COMMENT '初始化成功时间',
  created_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
  updated_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
  UNIQUE KEY uk_tenant_initialization_status (tenant_id),
  INDEX idx_initialization_status (status, updated_at)
) COMMENT='租户初始化状态表';

CREATE TABLE crm_tenant_config_history (
  id BIGINT PRIMARY KEY AUTO_INCREMENT COMMENT '配置历史ID',
  tenant_id BIGINT NOT NULL COMMENT '租户ID',
  config_category VARCHAR(64) NOT NULL COMMENT '配置分类',
  config_key VARCHAR(128) NOT NULL COMMENT '配置键',
  change_type VARCHAR(32) NOT NULL COMMENT '变更类型：created创建，updated更新，restored恢复默认',
  before_value TEXT NULL COMMENT '变更前值',
  after_value TEXT NULL COMMENT '变更后值',
  reason VARCHAR(255) NULL COMMENT '变更原因',
  impact_scope VARCHAR(500) NOT NULL COMMENT '影响范围',
  actor_user_id BIGINT NULL COMMENT '操作人用户ID',
  created_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
  INDEX idx_tenant_config_history (tenant_id, config_category, config_key, created_at),
  INDEX idx_tenant_config_actor (tenant_id, actor_user_id, created_at)
) COMMENT='租户配置历史表';

CREATE TABLE crm_customer_score_history (
  id BIGINT PRIMARY KEY AUTO_INCREMENT COMMENT '历史ID',
  tenant_id BIGINT NOT NULL COMMENT '租户ID',
  customer_id BIGINT NOT NULL COMMENT '客户ID',
  old_score INT NOT NULL COMMENT '变更前评分',
  new_score INT NOT NULL COMMENT '变更后评分',
  old_level VARCHAR(32) NOT NULL COMMENT '变更前等级',
  new_level VARCHAR(32) NOT NULL COMMENT '变更后等级',
  change_reason VARCHAR(255) NOT NULL COMMENT '变化原因',
  actor_user_id BIGINT NOT NULL COMMENT '操作人用户ID',
  changed_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '变更时间',
  INDEX idx_tenant_customer_changed (tenant_id, customer_id, changed_at)
) COMMENT='客户评分变化历史表';

CREATE TABLE crm_contact (
  id BIGINT PRIMARY KEY AUTO_INCREMENT COMMENT '联系人ID',
  tenant_id BIGINT NOT NULL COMMENT '租户ID',
  customer_id BIGINT NOT NULL COMMENT '客户ID',
  name VARCHAR(64) NOT NULL COMMENT '联系人姓名',
  title VARCHAR(64) NULL COMMENT '职务',
  phone VARCHAR(32) NULL COMMENT '联系电话',
  email VARCHAR(128) NULL COMMENT '联系邮箱',
  decision_role VARCHAR(32) NULL COMMENT '决策角色',
  decision_relation VARCHAR(64) NULL COMMENT '决策关系',
  influence_level VARCHAR(32) NULL COMMENT '影响力等级',
  is_key_contact TINYINT(1) NOT NULL DEFAULT 0 COMMENT '是否关键联系人',
  department VARCHAR(64) NULL COMMENT '所属部门',
  remark VARCHAR(255) NULL COMMENT '联系人备注',
  is_primary TINYINT(1) NOT NULL DEFAULT 0 COMMENT '是否主要联系人',
  primary_customer_id BIGINT GENERATED ALWAYS AS (CASE WHEN is_primary = 1 THEN customer_id ELSE NULL END) STORED COMMENT '主联系人客户ID',
  created_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
  INDEX idx_tenant_customer (tenant_id, customer_id),
  UNIQUE KEY uk_tenant_primary_contact (tenant_id, primary_customer_id)
) COMMENT='CRM联系人表';

CREATE TABLE crm_contact_relationship (
  id BIGINT PRIMARY KEY AUTO_INCREMENT COMMENT '联系人关系ID',
  tenant_id BIGINT NOT NULL COMMENT '租户ID',
  customer_id BIGINT NOT NULL COMMENT '客户ID',
  from_contact_id BIGINT NOT NULL COMMENT '来源联系人ID',
  to_contact_id BIGINT NOT NULL COMMENT '目标联系人ID',
  relation_type VARCHAR(32) NOT NULL COMMENT '关系类型：report_to汇报，influence影响，referral推荐，blocker阻碍',
  remark VARCHAR(255) NULL COMMENT '关系说明',
  created_by_user_id BIGINT NOT NULL COMMENT '创建人用户ID',
  created_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
  INDEX idx_tenant_customer_contact_relation (tenant_id, customer_id),
  INDEX idx_tenant_contact_relation_from (tenant_id, from_contact_id),
  INDEX idx_tenant_contact_relation_to (tenant_id, to_contact_id)
) COMMENT='CRM联系人关系表';

CREATE TABLE crm_lead_follow_record (
  id BIGINT PRIMARY KEY AUTO_INCREMENT COMMENT '跟进记录ID',
  tenant_id BIGINT NOT NULL COMMENT '租户ID',
  lead_id BIGINT NOT NULL COMMENT '线索ID',
  actor_user_id BIGINT NOT NULL COMMENT '跟进人用户ID',
  follow_type VARCHAR(32) NOT NULL DEFAULT 'note' COMMENT '跟进类型',
  content VARCHAR(1000) NOT NULL COMMENT '跟进内容',
  followed_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '跟进时间',
  INDEX idx_tenant_lead_time (tenant_id, lead_id, followed_at)
) COMMENT='CRM线索跟进记录表';

CREATE TABLE crm_lead_assignment_history (
  id BIGINT PRIMARY KEY AUTO_INCREMENT COMMENT '历史ID',
  tenant_id BIGINT NOT NULL COMMENT '租户ID',
  lead_id BIGINT NOT NULL COMMENT '线索ID',
  from_owner_user_id BIGINT NULL COMMENT '原负责人用户ID',
  to_owner_user_id BIGINT NULL COMMENT '新负责人用户ID',
  actor_user_id BIGINT NOT NULL COMMENT '操作人用户ID',
  assigned_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '分配时间',
  INDEX idx_tenant_lead_assigned (tenant_id, lead_id, assigned_at),
  INDEX idx_tenant_to_owner (tenant_id, to_owner_user_id)
) COMMENT='线索负责人变更历史表';

CREATE TABLE crm_sales_region (
  id BIGINT PRIMARY KEY AUTO_INCREMENT COMMENT '销售区域ID',
  tenant_id BIGINT NOT NULL COMMENT '租户ID',
  region_code VARCHAR(64) NOT NULL COMMENT '区域编码',
  region_name VARCHAR(128) NOT NULL COMMENT '区域名称',
  owner_user_id BIGINT NULL COMMENT '区域负责人用户ID',
  status VARCHAR(32) NOT NULL DEFAULT 'active' COMMENT '状态：active启用，disabled停用',
  remark VARCHAR(500) NULL COMMENT '区域备注',
  created_by_user_id BIGINT NOT NULL COMMENT '创建人用户ID',
  created_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
  updated_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
  UNIQUE KEY uk_sales_region_tenant_code (tenant_id, region_code),
  INDEX idx_sales_region_tenant_status (tenant_id, status),
  INDEX idx_sales_region_tenant_owner (tenant_id, owner_user_id, status)
) COMMENT='CRM销售区域表';

CREATE TABLE crm_lead_queue (
  id BIGINT PRIMARY KEY AUTO_INCREMENT COMMENT '线索队列ID',
  tenant_id BIGINT NOT NULL COMMENT '租户ID',
  queue_code VARCHAR(64) NOT NULL COMMENT '队列编码',
  queue_name VARCHAR(128) NOT NULL COMMENT '队列名称',
  region_id BIGINT NULL COMMENT '所属销售区域ID',
  object_scope VARCHAR(32) NOT NULL DEFAULT 'lead' COMMENT '适用对象：lead线索，customer客户',
  priority INT NOT NULL DEFAULT 100 COMMENT '规则优先级，数字越小越优先',
  default_capacity INT NOT NULL DEFAULT 50 COMMENT '默认成员容量',
  claim_limit INT NOT NULL DEFAULT 20 COMMENT '单成员领取上限',
  status VARCHAR(32) NOT NULL DEFAULT 'active' COMMENT '状态：active启用，disabled停用',
  remark VARCHAR(500) NULL COMMENT '队列备注',
  created_by_user_id BIGINT NOT NULL COMMENT '创建人用户ID',
  created_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
  updated_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
  UNIQUE KEY uk_lead_queue_tenant_code (tenant_id, queue_code),
  INDEX idx_lead_queue_tenant_status_priority (tenant_id, status, priority),
  INDEX idx_lead_queue_tenant_region (tenant_id, region_id, status)
) COMMENT='CRM线索队列表';

CREATE TABLE crm_queue_member (
  id BIGINT PRIMARY KEY AUTO_INCREMENT COMMENT '队列成员ID',
  tenant_id BIGINT NOT NULL COMMENT '租户ID',
  queue_id BIGINT NOT NULL COMMENT '队列ID',
  member_user_id BIGINT NOT NULL COMMENT '成员用户ID',
  capacity INT NOT NULL DEFAULT 50 COMMENT '成员容量上限',
  current_load INT NOT NULL DEFAULT 0 COMMENT '当前分配负载',
  round_robin_weight INT NOT NULL DEFAULT 1 COMMENT '轮询权重',
  status VARCHAR(32) NOT NULL DEFAULT 'active' COMMENT '状态：active启用，disabled停用',
  created_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
  updated_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
  UNIQUE KEY uk_queue_member_tenant_user (tenant_id, queue_id, member_user_id),
  INDEX idx_queue_member_tenant_user (tenant_id, member_user_id, status),
  INDEX idx_queue_member_tenant_queue (tenant_id, queue_id, status)
) COMMENT='CRM队列成员容量表';

CREATE TABLE crm_handover_batch (
  id BIGINT PRIMARY KEY AUTO_INCREMENT COMMENT '交接批次ID',
  tenant_id BIGINT NOT NULL COMMENT '租户ID',
  from_owner_user_id BIGINT NOT NULL COMMENT '原负责人用户ID',
  to_owner_user_id BIGINT NOT NULL COMMENT '新负责人用户ID',
  actor_user_id BIGINT NOT NULL COMMENT '操作人用户ID',
  reason VARCHAR(255) NOT NULL COMMENT '交接原因',
  lead_count INT NOT NULL DEFAULT 0 COMMENT '交接线索数',
  customer_count INT NOT NULL DEFAULT 0 COMMENT '交接客户数',
  opportunity_count INT NOT NULL DEFAULT 0 COMMENT '交接商机数',
  task_count INT NOT NULL DEFAULT 0 COMMENT '交接任务数',
  status VARCHAR(32) NOT NULL DEFAULT 'pending' COMMENT '交接状态：pending待确认，confirmed已确认，rejected已退回',
  review_remark VARCHAR(500) NULL COMMENT '确认或退回备注',
  reviewed_by_user_id BIGINT NULL COMMENT '复核人用户ID',
  reviewed_at DATETIME NULL COMMENT '复核时间',
  created_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
  INDEX idx_tenant_handover_created (tenant_id, created_at),
  INDEX idx_tenant_from_owner (tenant_id, from_owner_user_id)
) COMMENT='CRM批量交接批次表';

CREATE TABLE crm_opportunity (
  id BIGINT PRIMARY KEY AUTO_INCREMENT COMMENT '商机ID',
  tenant_id BIGINT NOT NULL COMMENT '租户ID',
  customer_id BIGINT NOT NULL COMMENT '客户ID',
  name VARCHAR(128) NOT NULL COMMENT '商机名称',
  owner_user_id BIGINT NOT NULL COMMENT '负责人用户ID',
  amount_cent INT NOT NULL DEFAULT 0 COMMENT '预计成交金额分',
  pipeline_code VARCHAR(64) NOT NULL DEFAULT 'default' COMMENT '销售管道编码',
  stage VARCHAR(32) NOT NULL DEFAULT 'qualified' COMMENT '阶段：qualified需求确认，proposal报价，negotiation谈判，won赢单，lost输单',
  status VARCHAR(32) NOT NULL DEFAULT 'open' COMMENT '状态：open推进中，won赢单，lost输单',
  loss_reason VARCHAR(255) NULL COMMENT '输单原因',
  lost_competitor VARCHAR(128) NULL COMMENT '输单竞争对手',
  lost_review VARCHAR(500) NULL COMMENT '输单复盘说明',
  lost_next_step VARCHAR(500) NULL COMMENT '输单下一步建议',
  close_type VARCHAR(32) NULL COMMENT '关闭类型：won赢单，lost输单，invalid无效关闭',
  close_reason VARCHAR(255) NULL COMMENT '关闭原因',
  close_competitor VARCHAR(128) NULL COMMENT '关闭相关竞品',
  close_review VARCHAR(500) NULL COMMENT '关闭复盘说明',
  close_next_step VARCHAR(500) NULL COMMENT '关闭下一步动作',
  source_contract_id BIGINT NULL COMMENT '续约来源合同ID',
  source_customer_id BIGINT NULL COMMENT '续约来源客户ID',
  suggestion_reason VARCHAR(255) NULL COMMENT '续约商机建议原因',
  source VARCHAR(64) NULL COMMENT '商机来源编码',
  remark VARCHAR(500) NULL COMMENT '商机备注',
  expected_close_date DATE NULL COMMENT '预计成交日期',
  next_follow_at DATETIME NULL COMMENT '下次跟进时间',
  created_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
  updated_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
  INDEX idx_tenant_owner_stage (tenant_id, owner_user_id, pipeline_code, stage),
  INDEX idx_tenant_source_contract (tenant_id, source_contract_id),
  INDEX idx_tenant_next_follow (tenant_id, next_follow_at)
) COMMENT='CRM销售商机表';

CREATE TABLE crm_opportunity_stage_history (
  id BIGINT PRIMARY KEY AUTO_INCREMENT COMMENT '历史ID',
  tenant_id BIGINT NOT NULL COMMENT '租户ID',
  customer_id BIGINT NOT NULL COMMENT '客户ID',
  opportunity_id BIGINT NOT NULL COMMENT '商机ID',
  from_stage VARCHAR(32) NULL COMMENT '原阶段',
  to_stage VARCHAR(32) NOT NULL COMMENT '新阶段',
  actor_user_id BIGINT NOT NULL COMMENT '操作人用户ID',
  close_type VARCHAR(32) NULL COMMENT '关闭类型：won赢单，lost输单，invalid无效关闭',
  close_reason VARCHAR(255) NULL COMMENT '关闭原因',
  close_competitor VARCHAR(128) NULL COMMENT '关闭相关竞品',
  close_review VARCHAR(500) NULL COMMENT '关闭复盘说明',
  close_next_step VARCHAR(500) NULL COMMENT '关闭下一步动作',
  changed_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '变更时间',
  INDEX idx_tenant_customer_changed (tenant_id, customer_id, changed_at),
  INDEX idx_tenant_opportunity_changed (tenant_id, opportunity_id, changed_at)
) COMMENT='商机阶段变更历史表';

CREATE TABLE crm_opportunity_forecast_commit (
  id BIGINT PRIMARY KEY AUTO_INCREMENT COMMENT '预测提交ID',
  tenant_id BIGINT NOT NULL COMMENT '租户ID',
  period_type VARCHAR(16) NOT NULL COMMENT '预测周期类型：month月，quarter季，year年',
  period_key VARCHAR(16) NOT NULL COMMENT '预测周期键，如2026-06、2026-Q2或2026',
  forecast_start_date DATE NOT NULL COMMENT '预测开始日期',
  forecast_end_date DATE NOT NULL COMMENT '预测结束日期',
  scope_type VARCHAR(16) NOT NULL COMMENT '提交范围：owner个人，department部门，tenant租户',
  owner_user_id BIGINT NULL COMMENT '负责人用户ID',
  department_id BIGINT NULL COMMENT '部门ID',
  pipeline_code VARCHAR(64) NOT NULL DEFAULT 'default' COMMENT '销售管道编码',
  commit_amount_cent BIGINT NOT NULL DEFAULT 0 COMMENT '提交承诺金额，单位分',
  best_case_amount_cent BIGINT NOT NULL DEFAULT 0 COMMENT '最佳预测金额，单位分',
  conservative_amount_cent BIGINT NOT NULL DEFAULT 0 COMMENT '保守预测金额，单位分',
  note VARCHAR(500) NULL COMMENT '提交备注',
  submitted_by BIGINT NOT NULL COMMENT '提交人用户ID',
  submitted_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '提交时间',
  revision_status VARCHAR(16) NOT NULL DEFAULT 'current' COMMENT '修正状态：current当前，revised已修正',
  revised_from_id BIGINT NULL COMMENT '修正来源提交ID',
  INDEX idx_forecast_commit_scope (tenant_id, period_type, period_key, scope_type, owner_user_id, department_id),
  INDEX idx_forecast_commit_submitter (tenant_id, submitted_by, submitted_at),
  INDEX idx_forecast_commit_revision (tenant_id, revision_status, revised_from_id)
) COMMENT='商机预测提交表';

CREATE TABLE crm_opportunity_forecast_snapshot (
  id BIGINT PRIMARY KEY AUTO_INCREMENT COMMENT '预测快照ID',
  tenant_id BIGINT NOT NULL COMMENT '租户ID',
  forecast_commit_id BIGINT NOT NULL COMMENT '预测提交ID',
  period_type VARCHAR(16) NOT NULL COMMENT '预测周期类型：month月，quarter季，year年',
  period_key VARCHAR(16) NOT NULL COMMENT '预测周期键',
  scope_type VARCHAR(16) NOT NULL COMMENT '提交范围：owner个人，department部门，tenant租户',
  owner_user_id BIGINT NOT NULL COMMENT '商机负责人用户ID',
  department_id BIGINT NULL COMMENT '提交部门ID',
  pipeline_code VARCHAR(64) NOT NULL DEFAULT 'default' COMMENT '销售管道编码',
  opportunity_id BIGINT NOT NULL COMMENT '商机ID',
  stage VARCHAR(64) NOT NULL COMMENT '提交时商机阶段',
  status VARCHAR(32) NOT NULL COMMENT '提交时商机状态',
  amount_cent BIGINT NOT NULL DEFAULT 0 COMMENT '提交时商机金额，单位分',
  win_probability INT NOT NULL DEFAULT 0 COMMENT '提交时阶段赢率百分比',
  forecast_amount_cent BIGINT NOT NULL DEFAULT 0 COMMENT '提交时预测金额，单位分',
  expected_close_date DATE NULL COMMENT '提交时预计成交日期',
  snapshotted_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '快照时间',
  INDEX idx_forecast_snapshot_commit (forecast_commit_id, opportunity_id),
  INDEX idx_forecast_snapshot_tenant_period (tenant_id, period_type, period_key, owner_user_id),
  INDEX idx_forecast_snapshot_opportunity (tenant_id, opportunity_id, snapshotted_at)
) COMMENT='商机预测快照表';

CREATE TABLE crm_renewal_risk_handle_record (
  id BIGINT PRIMARY KEY AUTO_INCREMENT COMMENT '处理记录ID',
  tenant_id BIGINT NOT NULL COMMENT '租户ID',
  customer_id BIGINT NOT NULL COMMENT '客户ID',
  risk_window_key VARCHAR(64) NOT NULL COMMENT '风险窗口标识',
  risk_level VARCHAR(32) NULL COMMENT '风险等级',
  status VARCHAR(32) NOT NULL COMMENT '处理状态：processing处理中，resolved已处理，ignored暂不处理',
  handled_by_user_id BIGINT NOT NULL COMMENT '处理人用户ID',
  handled_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '处理时间',
  remark VARCHAR(500) NULL COMMENT '处理备注',
  created_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
  updated_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
  concurrency_version INT NOT NULL DEFAULT 1 COMMENT '并发控制版本',
  UNIQUE KEY uk_tenant_customer_window (tenant_id, customer_id, risk_window_key),
  INDEX idx_tenant_status (tenant_id, status),
  INDEX idx_tenant_handled_at (tenant_id, handled_at)
) COMMENT='CRM续约风险处理记录表';

CREATE TABLE crm_follow_task (
  id BIGINT PRIMARY KEY AUTO_INCREMENT COMMENT '跟进任务ID',
  tenant_id BIGINT NOT NULL COMMENT '租户ID',
  owner_user_id BIGINT NOT NULL COMMENT '负责人用户ID',
  source_type VARCHAR(32) NOT NULL COMMENT '来源对象类型：lead线索，customer客户，opportunity商机，manual手动',
  source_id BIGINT NULL COMMENT '来源对象ID',
  title VARCHAR(128) NOT NULL COMMENT '任务标题',
  content VARCHAR(1000) NULL COMMENT '任务说明',
  due_at DATETIME NOT NULL COMMENT '截止时间',
  status VARCHAR(32) NOT NULL DEFAULT 'pending' COMMENT '状态：pending待完成，completed已完成，closed已关闭',
  completed_at DATETIME NULL COMMENT '完成时间',
  created_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
  updated_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
  INDEX idx_tenant_owner_status_due (tenant_id, owner_user_id, status, due_at),
  INDEX idx_tenant_source (tenant_id, source_type, source_id)
) COMMENT='CRM跟进任务表';

CREATE TABLE crm_activity (
  id BIGINT PRIMARY KEY AUTO_INCREMENT COMMENT '活动ID',
  tenant_id BIGINT NOT NULL COMMENT '租户ID',
  activity_type VARCHAR(64) NOT NULL COMMENT '活动类型',
  channel VARCHAR(32) NULL COMMENT '沟通渠道',
  title VARCHAR(128) NOT NULL COMMENT '活动标题',
  content VARCHAR(1000) NULL COMMENT '活动内容',
  next_action VARCHAR(1000) NULL COMMENT '下一步动作',
  primary_object_type VARCHAR(32) NOT NULL COMMENT '主对象类型',
  primary_object_id BIGINT NOT NULL COMMENT '主对象ID',
  customer_id BIGINT NULL COMMENT '关联客户ID',
  lead_id BIGINT NULL COMMENT '关联线索ID',
  opportunity_id BIGINT NULL COMMENT '关联商机ID',
  owner_user_id BIGINT NOT NULL COMMENT '活动负责人用户ID',
  actor_user_id BIGINT NULL COMMENT '实际操作者用户ID',
  occurred_at DATETIME NULL COMMENT '实际发生时间',
  due_at DATETIME NULL COMMENT '计划或截止时间',
  activity_status VARCHAR(32) NOT NULL DEFAULT 'pending' COMMENT '活动状态：pending待处理，completed已完成，closed已关闭，cancelled已取消',
  priority VARCHAR(32) NOT NULL DEFAULT 'normal' COMMENT '优先级：normal普通，medium中，high高，urgent紧急',
  source_object_type VARCHAR(64) NOT NULL COMMENT '来源对象类型',
  source_object_id BIGINT NULL COMMENT '来源对象ID',
  source_event_key VARCHAR(128) NOT NULL COMMENT '来源事件幂等键',
  created_by_user_id BIGINT NOT NULL COMMENT '创建人用户ID',
  updated_by_user_id BIGINT NULL COMMENT '更新人用户ID',
  created_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
  updated_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
  UNIQUE KEY uk_tenant_activity_source_event (tenant_id, source_event_key),
  INDEX idx_tenant_owner_status_due (tenant_id, owner_user_id, activity_status, due_at),
  INDEX idx_tenant_owner_occurred (tenant_id, owner_user_id, occurred_at),
  INDEX idx_tenant_primary_object (tenant_id, primary_object_type, primary_object_id),
  INDEX idx_tenant_customer_time (tenant_id, customer_id, occurred_at, due_at),
  INDEX idx_tenant_lead_time (tenant_id, lead_id, occurred_at, due_at),
  INDEX idx_tenant_opportunity_time (tenant_id, opportunity_id, occurred_at, due_at),
  INDEX idx_tenant_activity_status_due (tenant_id, activity_status, due_at)
) COMMENT='CRM统一活动表';

CREATE TABLE crm_activity_relation (
  id BIGINT PRIMARY KEY AUTO_INCREMENT COMMENT '活动关联ID',
  tenant_id BIGINT NOT NULL COMMENT '租户ID',
  activity_id BIGINT NOT NULL COMMENT '活动ID',
  object_type VARCHAR(32) NOT NULL COMMENT '关联对象类型',
  object_id BIGINT NOT NULL COMMENT '关联对象ID',
  relation_role VARCHAR(32) NOT NULL COMMENT '关系角色：primary主对象，customer客户，source来源，context上下文',
  created_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
  INDEX idx_tenant_activity_relation (tenant_id, activity_id),
  INDEX idx_tenant_object_activity (tenant_id, object_type, object_id, activity_id),
  UNIQUE KEY uk_tenant_activity_object_role (tenant_id, activity_id, object_type, object_id, relation_role)
) COMMENT='CRM活动关联对象表';

CREATE TABLE tenant_notification (
  id BIGINT PRIMARY KEY AUTO_INCREMENT COMMENT '通知ID',
  tenant_id BIGINT NOT NULL COMMENT '租户ID',
  recipient_user_id BIGINT NOT NULL COMMENT '接收人用户ID',
  notification_type VARCHAR(64) NOT NULL COMMENT '通知类型',
  title VARCHAR(128) NOT NULL COMMENT '通知标题',
  content VARCHAR(1000) NULL COMMENT '通知内容',
  read_status VARCHAR(32) NOT NULL DEFAULT 'unread' COMMENT '已读状态：unread未读，read已读',
  source_type VARCHAR(32) NULL COMMENT '来源对象类型',
  source_id BIGINT NULL COMMENT '来源对象ID',
  read_at DATETIME NULL COMMENT '已读时间',
  created_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
  updated_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
  INDEX idx_tenant_recipient_status_created (tenant_id, recipient_user_id, read_status, created_at),
  INDEX idx_tenant_source (tenant_id, source_type, source_id)
) COMMENT='租户站内通知表';

CREATE TABLE crm_automation_rule (
  id BIGINT PRIMARY KEY AUTO_INCREMENT COMMENT '规则ID',
  tenant_id BIGINT NOT NULL COMMENT '租户ID',
  name VARCHAR(128) NOT NULL COMMENT '规则名称',
  trigger_type VARCHAR(64) NOT NULL COMMENT '触发类型',
  trigger_config TEXT NULL COMMENT '触发器配置JSON',
  condition_config TEXT NULL COMMENT '条件配置JSON',
  action_type VARCHAR(64) NOT NULL COMMENT '动作类型',
  action_config TEXT NULL COMMENT '动作配置JSON',
  enabled TINYINT(1) NOT NULL DEFAULT 1 COMMENT '是否启用',
  priority INT NOT NULL DEFAULT 100 COMMENT '执行优先级',
  repeat_protect_key VARCHAR(128) NULL COMMENT '重复保护键',
  status VARCHAR(32) NOT NULL DEFAULT 'active' COMMENT '状态',
  created_by BIGINT NOT NULL COMMENT '创建人用户ID',
  created_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
  INDEX idx_tenant_status (tenant_id, status),
  INDEX idx_tenant_enabled_priority (tenant_id, enabled, priority)
) COMMENT='租户自定义自动化规则表';

CREATE TABLE crm_automation_execution_log (
  id BIGINT PRIMARY KEY AUTO_INCREMENT COMMENT '执行日志ID',
  tenant_id BIGINT NOT NULL COMMENT '租户ID',
  rule_code VARCHAR(64) NOT NULL COMMENT '规则编码',
  rule_name VARCHAR(128) NOT NULL COMMENT '规则名称',
  trigger_type VARCHAR(64) NOT NULL COMMENT '触发类型',
  action_type VARCHAR(64) NULL COMMENT '动作类型',
  object_type VARCHAR(32) NULL COMMENT '对象类型',
  object_id BIGINT NULL COMMENT '对象ID',
  target_user_id BIGINT NULL COMMENT '动作目标用户ID',
  idempotency_key VARCHAR(255) NULL COMMENT '原子幂等键',
  status VARCHAR(32) NOT NULL COMMENT '执行状态：success成功，skipped跳过，failed失败',
  created_count INT NOT NULL DEFAULT 0 COMMENT '创建数量',
  skipped_count INT NOT NULL DEFAULT 0 COMMENT '跳过数量',
  detail VARCHAR(500) NULL COMMENT '执行说明',
  executed_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '执行时间',
  INDEX idx_tenant_executed_at (tenant_id, executed_at),
  INDEX idx_tenant_rule (tenant_id, rule_code),
  INDEX idx_tenant_action_object (tenant_id, rule_code, action_type, object_type, object_id, target_user_id, executed_at),
  UNIQUE KEY uk_tenant_automation_idempotency (tenant_id, idempotency_key)
) COMMENT='CRM自动化执行日志表';

CREATE TABLE crm_custom_field_definition (
  id BIGINT PRIMARY KEY AUTO_INCREMENT COMMENT '字段定义ID',
  tenant_id BIGINT NOT NULL COMMENT '租户ID',
  object_type VARCHAR(32) NOT NULL COMMENT '对象类型：customer客户，lead线索，opportunity商机',
  field_code VARCHAR(64) NOT NULL COMMENT '字段编码',
  field_name VARCHAR(128) NOT NULL COMMENT '字段名称',
  field_type VARCHAR(32) NOT NULL COMMENT '字段类型：text文本，number数字，date日期，select单选',
  option_config VARCHAR(1000) NULL COMMENT '选项配置',
  status VARCHAR(32) NOT NULL DEFAULT 'active' COMMENT '状态',
  created_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
  updated_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
  UNIQUE KEY uk_tenant_object_field (tenant_id, object_type, field_code),
  INDEX idx_tenant_object_status (tenant_id, object_type, status)
) COMMENT='CRM自定义字段定义表';

CREATE TABLE crm_custom_field_value (
  id BIGINT PRIMARY KEY AUTO_INCREMENT COMMENT '字段值ID',
  tenant_id BIGINT NOT NULL COMMENT '租户ID',
  object_type VARCHAR(32) NOT NULL COMMENT '对象类型',
  object_id BIGINT NOT NULL COMMENT '对象ID',
  field_definition_id BIGINT NOT NULL COMMENT '字段定义ID',
  field_code VARCHAR(64) NOT NULL COMMENT '字段编码',
  field_value VARCHAR(2000) NULL COMMENT '字段值',
  created_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
  updated_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
  UNIQUE KEY uk_tenant_object_field_value (tenant_id, object_type, object_id, field_definition_id),
  INDEX idx_tenant_object (tenant_id, object_type, object_id)
) COMMENT='CRM自定义字段值表';

CREATE TABLE crm_tag (
  id BIGINT PRIMARY KEY AUTO_INCREMENT COMMENT '标签ID',
  tenant_id BIGINT NOT NULL COMMENT '租户ID',
  tag_name VARCHAR(64) NOT NULL COMMENT '标签名称',
  color VARCHAR(32) NULL COMMENT '标签颜色',
  status VARCHAR(32) NOT NULL DEFAULT 'active' COMMENT '状态：active启用，deleted已删除',
  created_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
  updated_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
  UNIQUE KEY uk_tenant_tag_name (tenant_id, tag_name),
  INDEX idx_tenant_tag_status (tenant_id, status)
) COMMENT='CRM标签表';

CREATE TABLE crm_object_tag (
  id BIGINT PRIMARY KEY AUTO_INCREMENT COMMENT '对象标签关系ID',
  tenant_id BIGINT NOT NULL COMMENT '租户ID',
  object_type VARCHAR(32) NOT NULL COMMENT '对象类型：customer客户，lead线索，opportunity商机',
  object_id BIGINT NOT NULL COMMENT '对象ID',
  tag_id BIGINT NOT NULL COMMENT '标签ID',
  actor_user_id BIGINT NULL COMMENT '操作人用户ID',
  created_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
  UNIQUE KEY uk_tenant_object_tag (tenant_id, object_type, object_id, tag_id),
  INDEX idx_tenant_tag_object (tenant_id, tag_id, object_type),
  INDEX idx_tenant_object (tenant_id, object_type, object_id)
) COMMENT='CRM对象标签关系表';

CREATE TABLE crm_user_view_preference (
  id BIGINT PRIMARY KEY AUTO_INCREMENT COMMENT '视图偏好ID',
  tenant_id BIGINT NOT NULL COMMENT '租户ID',
  user_id BIGINT NOT NULL COMMENT '用户ID',
  object_type VARCHAR(32) NOT NULL COMMENT '对象类型',
  view_name VARCHAR(64) NOT NULL COMMENT '视图名称',
  filter_config TEXT NULL COMMENT '筛选配置JSON',
  column_config TEXT NULL COMMENT '列配置JSON',
  sort_config TEXT NULL COMMENT '排序配置JSON',
  column_width_config TEXT NULL COMMENT '列宽配置JSON',
  shared TINYINT(1) NOT NULL DEFAULT 0 COMMENT '是否团队共享',
  created_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
  updated_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
  UNIQUE KEY uk_tenant_user_object_view (tenant_id, user_id, object_type, view_name),
  INDEX idx_tenant_user_object (tenant_id, user_id, object_type),
  INDEX idx_tenant_object_shared (tenant_id, object_type, shared)
) COMMENT='CRM用户视图偏好表';

CREATE TABLE crm_industry_template (
  id BIGINT PRIMARY KEY AUTO_INCREMENT COMMENT '行业模板ID',
  template_code VARCHAR(64) NOT NULL COMMENT '模板编码',
  template_name VARCHAR(128) NOT NULL COMMENT '模板名称',
  template_category VARCHAR(64) NOT NULL COMMENT '模板分类',
  field_config TEXT NOT NULL COMMENT '字段配置JSON',
  layout_config TEXT NOT NULL COMMENT '布局配置JSON',
  sales_stage_config TEXT NOT NULL COMMENT '销售阶段配置JSON',
  automation_config TEXT NOT NULL COMMENT '自动化示例配置JSON',
  created_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
  updated_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
  UNIQUE KEY uk_industry_template_code (template_code)
) COMMENT='CRM行业模板表';

CREATE TABLE crm_report_view (
  id BIGINT PRIMARY KEY AUTO_INCREMENT COMMENT '报表视图ID',
  tenant_id BIGINT NOT NULL COMMENT '租户ID',
  user_id BIGINT NOT NULL COMMENT '用户ID',
  view_name VARCHAR(128) NOT NULL COMMENT '视图名称',
  report_type VARCHAR(64) NOT NULL COMMENT '报表类型',
  chart_type VARCHAR(32) NOT NULL COMMENT '图表类型',
  filter_config TEXT NULL COMMENT '筛选配置JSON',
  group_config TEXT NULL COMMENT '分组配置JSON',
  sort_config TEXT NULL COMMENT '排序配置JSON',
  field_config TEXT NULL COMMENT '字段偏好JSON',
  dimension_config TEXT NULL COMMENT '维度配置JSON',
  metric_config TEXT NULL COMMENT '指标配置JSON',
  column_config TEXT NULL COMMENT '列配置JSON',
  share_scope VARCHAR(32) NOT NULL DEFAULT 'private' COMMENT '共享范围：private个人，team团队，tenant全租户',
  default_view TINYINT(1) NOT NULL DEFAULT 0 COMMENT '是否默认视图',
  copied_from_view_id BIGINT NULL COMMENT '复制来源视图ID',
  shared TINYINT(1) NOT NULL DEFAULT 0 COMMENT '是否团队共享',
  created_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
  updated_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
  INDEX idx_tenant_report_view (tenant_id, user_id, report_type),
  INDEX idx_tenant_report_shared (tenant_id, shared),
  INDEX idx_report_view_tenant_user_type (tenant_id, user_id, report_type, default_view),
  INDEX idx_report_view_scope (tenant_id, report_type, share_scope, updated_at),
  INDEX idx_report_view_copy_source (tenant_id, copied_from_view_id)
) COMMENT='CRM报表视图表';

CREATE TABLE crm_business_goal (
  id BIGINT PRIMARY KEY AUTO_INCREMENT COMMENT '经营目标ID',
  tenant_id BIGINT NOT NULL COMMENT '租户ID',
  metric_code VARCHAR(64) NOT NULL COMMENT '目标指标编码',
  period_type VARCHAR(16) NOT NULL COMMENT '周期类型：month月度，quarter季度',
  period_key VARCHAR(16) NOT NULL COMMENT '周期键，如2026-06或2026-Q2',
  dimension_type VARCHAR(16) NOT NULL COMMENT '目标维度：tenant租户，department部门，owner负责人',
  department_id BIGINT NULL COMMENT '部门ID',
  owner_user_id BIGINT NULL COMMENT '负责人用户ID',
  target_value BIGINT NOT NULL DEFAULT 0 COMMENT '目标值，金额用分，数量用个，比例用百分比整数',
  status VARCHAR(16) NOT NULL DEFAULT 'active' COMMENT '状态：active有效，disabled停用',
  created_by BIGINT NOT NULL COMMENT '创建人用户ID',
  created_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
  updated_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
  UNIQUE KEY uk_business_goal_active (tenant_id, metric_code, period_type, period_key, dimension_type, department_id, owner_user_id, status),
  INDEX idx_business_goal_period (tenant_id, period_type, period_key, metric_code),
  INDEX idx_business_goal_dimension (tenant_id, dimension_type, department_id, owner_user_id)
) COMMENT='CRM经营目标表';

CREATE TABLE crm_report_metric (
  id BIGINT PRIMARY KEY AUTO_INCREMENT COMMENT '报表指标ID',
  tenant_id BIGINT NOT NULL COMMENT '租户ID',
  metric_name VARCHAR(128) NOT NULL COMMENT '指标名称',
  object_type VARCHAR(32) NOT NULL COMMENT '指标对象类型',
  calc_type VARCHAR(32) NOT NULL COMMENT '计算类型',
  field_code VARCHAR(128) NOT NULL COMMENT '指标字段编码',
  filter_config TEXT NULL COMMENT '筛选配置JSON',
  created_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
  updated_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
  INDEX idx_tenant_metric_object (tenant_id, object_type, calc_type)
) COMMENT='CRM报表指标配置表';

CREATE TABLE crm_report_snapshot (
  id BIGINT PRIMARY KEY AUTO_INCREMENT COMMENT '报表快照ID',
  tenant_id BIGINT NOT NULL COMMENT '租户ID',
  created_by_user_id BIGINT NOT NULL COMMENT '创建人用户ID',
  snapshot_name VARCHAR(128) NOT NULL COMMENT '快照名称',
  report_type VARCHAR(64) NOT NULL COMMENT '报表类型',
  filter_config TEXT NULL COMMENT '筛选配置JSON',
  metric_result_json TEXT NULL COMMENT '指标结果JSON',
  period_type VARCHAR(16) NOT NULL DEFAULT 'month' COMMENT '快照周期类型：day日，week周，month月',
  period_key VARCHAR(16) NOT NULL DEFAULT '' COMMENT '快照周期键',
  metric_code VARCHAR(64) NOT NULL DEFAULT 'manual' COMMENT '指标编码',
  calc_version VARCHAR(32) NOT NULL DEFAULT 'p2-v1' COMMENT '计算口径版本',
  snapshot_status VARCHAR(32) NOT NULL DEFAULT 'generated' COMMENT '快照状态：generated已生成，failed失败',
  generation_type VARCHAR(32) NOT NULL DEFAULT 'manual' COMMENT '生成方式：manual站内手动，scheduled站内调度',
  safe_summary VARCHAR(500) NULL COMMENT '安全摘要',
  generated_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '生成时间',
  INDEX idx_tenant_snapshot_generated (tenant_id, report_type, generated_at),
  INDEX idx_report_snapshot_period (tenant_id, period_type, period_key, metric_code),
  INDEX idx_report_snapshot_status (tenant_id, snapshot_status, generated_at)
) COMMENT='CRM报表快照表';

CREATE TABLE crm_recycle_bin_record (
  id BIGINT PRIMARY KEY AUTO_INCREMENT COMMENT '回收站记录ID',
  tenant_id BIGINT NOT NULL COMMENT '租户ID',
  object_type VARCHAR(32) NOT NULL COMMENT '对象类型',
  object_id BIGINT NOT NULL COMMENT '对象ID',
  snapshot_json TEXT NULL COMMENT '对象快照JSON',
  status VARCHAR(32) NOT NULL DEFAULT 'deleted' COMMENT '状态：deleted已删除，restored已恢复',
  deleted_by BIGINT NOT NULL COMMENT '删除人用户ID',
  restored_by BIGINT NULL COMMENT '恢复人用户ID',
  deleted_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '删除时间',
  restored_at DATETIME NULL COMMENT '恢复时间',
  INDEX idx_tenant_status_deleted (tenant_id, status, deleted_at),
  INDEX idx_tenant_object (tenant_id, object_type, object_id)
) COMMENT='CRM回收站记录表';

CREATE TABLE system_background_task (
  id BIGINT PRIMARY KEY AUTO_INCREMENT COMMENT '后台任务主键',
  task_id VARCHAR(96) NOT NULL COMMENT '公开任务标识',
  task_type VARCHAR(64) NOT NULL COMMENT '任务类型',
  tenant_id BIGINT NOT NULL COMMENT '租户ID',
  actor_user_id BIGINT NOT NULL COMMENT '操作人用户ID',
  status VARCHAR(32) NOT NULL DEFAULT 'pending' COMMENT '状态：pending待执行，running执行中，retry_pending待重试，success成功，failed失败',
  progress INT NOT NULL DEFAULT 0 COMMENT '任务进度0至100',
  idempotency_key VARCHAR(160) NULL COMMENT '租户内任务幂等键',
  claim_node VARCHAR(128) NULL COMMENT '认领节点',
  claimed_at DATETIME NULL COMMENT '认领时间',
  heartbeat_at DATETIME NULL COMMENT '最近心跳时间',
  retry_count INT NOT NULL DEFAULT 0 COMMENT '已重试次数',
  max_retries INT NOT NULL DEFAULT 2 COMMENT '最大重试次数',
  failure_summary VARCHAR(500) NULL COMMENT '脱敏失败摘要',
  result_summary TEXT NULL COMMENT '安全结果摘要',
  result_content LONGTEXT NULL COMMENT '受控结果内容',
  filename VARCHAR(255) NULL COMMENT '结果文件名',
  expires_at DATETIME NULL COMMENT '任务结果过期时间',
  available_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '可认领时间',
  created_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
  updated_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
  finished_at DATETIME NULL COMMENT '完成时间',
  UNIQUE KEY uk_background_task_id (task_id),
  UNIQUE KEY uk_background_task_idempotency (tenant_id, task_type, idempotency_key),
  INDEX idx_background_task_claim (status, available_at, heartbeat_at),
  INDEX idx_background_task_tenant (tenant_id, task_type, created_at)
) COMMENT='统一后台任务表';

CREATE TABLE platform_usage_event (
  id BIGINT PRIMARY KEY AUTO_INCREMENT COMMENT '使用事件ID',
  tenant_id BIGINT NOT NULL COMMENT '租户ID',
  feature_code VARCHAR(128) NOT NULL COMMENT '功能编码',
  usage_count INT NOT NULL DEFAULT 1 COMMENT '使用次数',
  occurred_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '发生时间',
  INDEX idx_tenant_feature_occurred (tenant_id, feature_code, occurred_at),
  INDEX idx_feature_occurred (feature_code, occurred_at)
) COMMENT='平台功能使用事件表';

CREATE TABLE billing_plan (
  code VARCHAR(32) PRIMARY KEY COMMENT '套餐编码',
  name VARCHAR(64) NOT NULL COMMENT '套餐名称',
  description VARCHAR(500) NULL COMMENT '套餐说明',
  status VARCHAR(32) NOT NULL DEFAULT 'active' COMMENT '套餐状态：active启用，inactive停用，archived归档',
  billing_cycle VARCHAR(32) NOT NULL DEFAULT 'monthly' COMMENT '适用周期：monthly月付，yearly年付，trial试用',
  price_cent INT NOT NULL COMMENT '价格分',
  price_mode VARCHAR(32) NOT NULL DEFAULT 'fixed' COMMENT '价格口径：fixed固定价，negotiated商务议价，free免费',
  sort_order INT NOT NULL DEFAULT 0 COMMENT '展示排序',
  member_limit INT NOT NULL COMMENT '成员上限',
  customer_limit INT NOT NULL COMMENT '客户上限',
  lead_limit INT NOT NULL DEFAULT 50 COMMENT '线索上限',
  export_enabled TINYINT(1) NOT NULL DEFAULT 0 COMMENT '是否允许导出',
  analytics_enabled TINYINT(1) NOT NULL DEFAULT 0 COMMENT '是否允许看板',
  monthly_export_limit INT NOT NULL DEFAULT 0 COMMENT '每月导出次数上限',
  automation_rule_limit INT NOT NULL DEFAULT 0 COMMENT '可配置自动化规则上限',
  report_level VARCHAR(32) NOT NULL DEFAULT 'none' COMMENT '报表访问等级：none无，basic基础，advanced高级',
  INDEX idx_billing_plan_status_sort (status, sort_order)
) COMMENT='套餐定义表';

CREATE TABLE billing_plan_entitlement (
  id BIGINT PRIMARY KEY AUTO_INCREMENT COMMENT '权益定义ID',
  plan_code VARCHAR(32) NOT NULL COMMENT '套餐编码',
  entitlement_code VARCHAR(64) NOT NULL COMMENT '权益编码',
  entitlement_name VARCHAR(128) NOT NULL COMMENT '权益名称',
  entitlement_type VARCHAR(32) NOT NULL COMMENT '权益类型：feature功能，quantity数量，usage用量',
  enabled TINYINT(1) NOT NULL DEFAULT 1 COMMENT '是否启用',
  limit_value INT NULL COMMENT '权益限制值，功能权益可为空',
  unit VARCHAR(32) NULL COMMENT '权益单位',
  allow_overage TINYINT(1) NOT NULL DEFAULT 0 COMMENT '是否允许超限',
  display_order INT NOT NULL DEFAULT 0 COMMENT '展示排序',
  created_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
  updated_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
  UNIQUE KEY uk_plan_entitlement (plan_code, entitlement_code),
  INDEX idx_plan_entitlement_type (plan_code, entitlement_type, display_order)
) COMMENT='套餐权益定义表';

CREATE TABLE billing_subscription (
  id BIGINT PRIMARY KEY AUTO_INCREMENT COMMENT '订阅ID',
  tenant_id BIGINT NOT NULL UNIQUE COMMENT '租户ID',
  plan_code VARCHAR(32) NOT NULL COMMENT '套餐编码',
  status VARCHAR(32) NOT NULL DEFAULT 'active' COMMENT '状态',
  source VARCHAR(32) NOT NULL COMMENT '开通来源',
  started_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '开始时间',
  expires_at DATETIME NULL COMMENT '正式到期时间，历史数据为空时由服务端按 started_at 加 30 天过渡判断',
  ended_at DATETIME NULL COMMENT '订阅结束时间',
  trial TINYINT(1) NOT NULL DEFAULT 0 COMMENT '是否试用订阅',
  renewal_reminder_at DATETIME NULL COMMENT '续费提醒时间',
  remark VARCHAR(500) NULL COMMENT '平台订阅备注'
) COMMENT='企业订阅表';

CREATE TABLE billing_subscription_status_history (
  id BIGINT PRIMARY KEY AUTO_INCREMENT COMMENT '订阅状态历史ID',
  subscription_id BIGINT NULL COMMENT '订阅ID',
  tenant_id BIGINT NOT NULL COMMENT '租户ID',
  from_status VARCHAR(32) NULL COMMENT '变更前状态',
  to_status VARCHAR(32) NOT NULL COMMENT '变更后状态',
  actor_user_id BIGINT NULL COMMENT '操作人用户ID',
  reason VARCHAR(500) NOT NULL COMMENT '变更原因',
  changed_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '变更时间',
  INDEX idx_subscription_history_tenant (tenant_id, changed_at),
  INDEX idx_subscription_history_subscription (subscription_id, changed_at)
) COMMENT='订阅状态历史表';

CREATE TABLE billing_internal_bill (
  id BIGINT PRIMARY KEY AUTO_INCREMENT COMMENT '内部账单ID',
  tenant_id BIGINT NOT NULL COMMENT '租户ID',
  subscription_id BIGINT NOT NULL COMMENT '订阅ID',
  plan_code VARCHAR(32) NOT NULL COMMENT '套餐编码',
  period_start DATETIME NOT NULL COMMENT '账期开始时间',
  period_end DATETIME NOT NULL COMMENT '账期结束时间',
  plan_amount_cent INT NOT NULL COMMENT '套餐金额分',
  discount_cent INT NOT NULL DEFAULT 0 COMMENT '折扣金额分',
  receivable_amount_cent INT NOT NULL COMMENT '应收金额分',
  status VARCHAR(32) NOT NULL DEFAULT 'draft' COMMENT '内部账单状态：draft草稿，pending_confirm待确认，confirmed已确认，voided已作废，archived已归档',
  created_by_user_id BIGINT NOT NULL COMMENT '创建人用户ID',
  remark VARCHAR(500) NULL COMMENT '内部账单备注',
  void_reason VARCHAR(500) NULL COMMENT '作废原因',
  voided_by_user_id BIGINT NULL COMMENT '作废人用户ID',
  voided_at DATETIME NULL COMMENT '作废时间',
  created_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
  updated_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
  INDEX idx_internal_bill_tenant_status (tenant_id, status, period_end),
  INDEX idx_internal_bill_subscription (subscription_id, period_start)
) COMMENT='内部账单表';

CREATE TABLE billing_commercial_limit_exemption (
  id BIGINT PRIMARY KEY AUTO_INCREMENT COMMENT '限额豁免ID',
  tenant_id BIGINT NOT NULL COMMENT '租户ID',
  action_code VARCHAR(64) NOT NULL COMMENT '豁免动作编码',
  entitlement_code VARCHAR(64) NOT NULL COMMENT '权益编码',
  module_name VARCHAR(128) NOT NULL COMMENT '模块名称',
  reason VARCHAR(500) NOT NULL COMMENT '豁免原因',
  valid_until DATETIME NOT NULL COMMENT '豁免有效期',
  active TINYINT(1) NOT NULL DEFAULT 1 COMMENT '是否有效',
  created_by_user_id BIGINT NOT NULL COMMENT '创建人用户ID',
  created_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
  updated_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
  INDEX idx_commercial_limit_exemption_active (tenant_id, action_code, active, valid_until),
  INDEX idx_commercial_limit_exemption_entitlement (tenant_id, entitlement_code, active, valid_until)
) COMMENT='商业限额豁免表';

CREATE TABLE billing_commercial_followup (
  id BIGINT PRIMARY KEY AUTO_INCREMENT COMMENT '商业跟进ID',
  tenant_id BIGINT NOT NULL COMMENT '租户ID',
  subscription_id BIGINT NULL COMMENT '订阅ID',
  internal_bill_id BIGINT NULL COMMENT '内部账单ID',
  followup_type VARCHAR(64) NOT NULL COMMENT '跟进类型',
  source_type VARCHAR(64) NULL COMMENT '来源类型',
  source_id BIGINT NULL COMMENT '来源ID',
  content VARCHAR(1000) NOT NULL COMMENT '跟进内容',
  quote_communication VARCHAR(500) NULL COMMENT '报价沟通摘要',
  discount_reason VARCHAR(500) NULL COMMENT '折扣原因',
  pending_items VARCHAR(500) NULL COMMENT '待确认事项',
  next_follow_at DATETIME NULL COMMENT '下一步跟进时间',
  todo_status VARCHAR(32) NOT NULL DEFAULT 'none' COMMENT '平台待办状态：none无，pending待跟进，completed已完成，canceled已取消',
  created_by_user_id BIGINT NOT NULL COMMENT '创建人用户ID',
  created_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
  updated_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
  INDEX idx_commercial_followup_tenant_next (tenant_id, todo_status, next_follow_at),
  INDEX idx_commercial_followup_source (source_type, source_id)
) COMMENT='商业跟进记录表';

CREATE TABLE billing_entitlement_usage (
  id BIGINT PRIMARY KEY AUTO_INCREMENT COMMENT '使用记录ID',
  tenant_id BIGINT NOT NULL COMMENT '租户ID',
  feature_code VARCHAR(64) NOT NULL COMMENT '权益编码',
  period_month VARCHAR(7) NOT NULL COMMENT '统计月份，格式 yyyy-MM',
  used_count INT NOT NULL DEFAULT 0 COMMENT '已使用次数',
  updated_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
  UNIQUE KEY uk_tenant_feature_month (tenant_id, feature_code, period_month)
) COMMENT='套餐权益使用记录表';

CREATE TABLE billing_order (
  id BIGINT PRIMARY KEY AUTO_INCREMENT COMMENT '订单ID',
  tenant_id BIGINT NOT NULL COMMENT '租户ID',
  order_no VARCHAR(64) NOT NULL UNIQUE COMMENT '订单号',
  plan_code VARCHAR(32) NOT NULL COMMENT '套餐编码',
  order_type VARCHAR(32) NOT NULL DEFAULT 'purchase' COMMENT '订单类型：purchase新购，renewal续费，upgrade升级差价',
  channel VARCHAR(32) NOT NULL COMMENT '支付渠道',
  amount_cent INT NOT NULL COMMENT '金额分',
  status VARCHAR(32) NOT NULL DEFAULT 'pending' COMMENT '状态',
  provider_trade_no VARCHAR(128) NULL COMMENT '支付平台流水号',
  failure_reason VARCHAR(255) NULL COMMENT '失败原因摘要',
  handling_status VARCHAR(32) NOT NULL DEFAULT 'pending' COMMENT '处理状态',
  handling_note VARCHAR(255) NULL COMMENT '处理备注',
  handled_by BIGINT NULL COMMENT '处理人用户ID',
  handled_at DATETIME NULL COMMENT '处理时间',
  created_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
  paid_at DATETIME NULL COMMENT '支付时间'
) COMMENT='套餐订单表';

CREATE TABLE billing_order_handling_record (
  id BIGINT PRIMARY KEY AUTO_INCREMENT COMMENT '处理记录ID',
  tenant_id BIGINT NOT NULL COMMENT '租户ID',
  order_no VARCHAR(64) NOT NULL COMMENT '订单号',
  handling_status VARCHAR(32) NOT NULL COMMENT '处理结果：resolved已处理，ignored忽略',
  handling_note VARCHAR(255) NOT NULL COMMENT '处理说明',
  operator_user_id BIGINT NOT NULL COMMENT '操作人用户ID',
  created_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
  INDEX idx_order_handling_order_no (order_no, created_at),
  INDEX idx_order_handling_tenant_created (tenant_id, created_at)
) COMMENT='订单处理历史表';

CREATE TABLE billing_payment_callback (
  id BIGINT PRIMARY KEY AUTO_INCREMENT COMMENT '回调记录ID',
  tenant_id BIGINT NOT NULL COMMENT '租户ID',
  order_no VARCHAR(64) NOT NULL COMMENT '订单号',
  channel VARCHAR(32) NOT NULL COMMENT '支付渠道',
  callback_status VARCHAR(32) NOT NULL COMMENT '回调状态',
  provider_trade_no VARCHAR(128) NULL COMMENT '支付平台流水号',
  failure_reason VARCHAR(255) NULL COMMENT '失败原因摘要',
  raw_source VARCHAR(64) NOT NULL COMMENT '回调来源',
  handled_result VARCHAR(64) NOT NULL COMMENT '处理结果',
  callback_key VARCHAR(255) NOT NULL COMMENT '回调唯一键',
  reconciliation_status VARCHAR(32) NOT NULL DEFAULT 'pending' COMMENT '对账状态：matched匹配，duplicate重复，conflict冲突，pending待核对',
  created_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
  INDEX idx_order_status (order_no, callback_status),
  UNIQUE KEY uk_callback_key (callback_key),
  UNIQUE KEY uk_payment_provider_trade (channel, provider_trade_no),
  INDEX idx_reconciliation_status (reconciliation_status, created_at)
) COMMENT='支付回调记录表';

CREATE TABLE billing_refund_record (
  id BIGINT PRIMARY KEY AUTO_INCREMENT COMMENT '退款记录ID',
  tenant_id BIGINT NOT NULL COMMENT '租户ID',
  order_no VARCHAR(64) NOT NULL COMMENT '订单号',
  refund_amount_cent INT NOT NULL COMMENT '退款金额分',
  refund_status VARCHAR(32) NOT NULL COMMENT '退款状态：succeeded成功，failed失败',
  reason VARCHAR(255) NOT NULL COMMENT '退款原因',
  operator_user_id BIGINT NOT NULL COMMENT '操作人用户ID',
  created_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
  INDEX idx_refund_order_no (order_no),
  INDEX idx_refund_tenant_created (tenant_id, created_at)
) COMMENT='订单退款记录表';

CREATE TABLE audit_log (
  id BIGINT PRIMARY KEY AUTO_INCREMENT COMMENT '日志ID',
  tenant_id BIGINT NULL COMMENT '租户ID',
  actor_user_id BIGINT NULL COMMENT '操作者用户ID',
  action VARCHAR(64) NOT NULL COMMENT '动作',
  object_type VARCHAR(32) NULL COMMENT '审计对象类型',
  object_id BIGINT NULL COMMENT '审计对象ID',
  risk_level VARCHAR(16) NOT NULL DEFAULT 'normal' COMMENT '风险等级：normal普通，high高风险',
  detail VARCHAR(255) NOT NULL COMMENT '详情',
  created_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
  INDEX idx_tenant_action (tenant_id, action),
  INDEX idx_audit_object (tenant_id, object_type, object_id, created_at),
  INDEX idx_audit_actor_time (tenant_id, actor_user_id, created_at)
) COMMENT='审计日志表';

CREATE TABLE auth_login_log (
  id BIGINT PRIMARY KEY AUTO_INCREMENT COMMENT '日志ID',
  tenant_id BIGINT NULL COMMENT '租户ID',
  actor_user_id BIGINT NULL COMMENT '用户ID',
  login_account VARCHAR(128) NOT NULL COMMENT '脱敏登录账号',
  user_type VARCHAR(32) NOT NULL DEFAULT 'unknown' COMMENT '用户类型',
  login_result VARCHAR(32) NOT NULL COMMENT '登录结果',
  failure_reason VARCHAR(128) NULL COMMENT '失败原因',
  ip_address VARCHAR(64) NULL COMMENT '请求IP',
  user_agent VARCHAR(255) NULL COMMENT '请求UA',
  device_fingerprint VARCHAR(32) NULL COMMENT '设备指纹',
  login_region VARCHAR(32) NULL COMMENT '登录地区',
  created_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
  INDEX idx_login_result_time (login_result, created_at),
  INDEX idx_login_tenant_time (tenant_id, created_at),
  INDEX idx_login_actor_time (actor_user_id, created_at)
) COMMENT='登录日志表';

CREATE TABLE security_rate_limit_counter (
  counter_key VARCHAR(64) PRIMARY KEY COMMENT '限流维度SHA-256摘要',
  counter_value INT NOT NULL DEFAULT 0 COMMENT '当前窗口计数',
  window_started_at DATETIME NOT NULL COMMENT '窗口开始时间',
  expires_at DATETIME NOT NULL COMMENT '窗口过期时间',
  updated_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
  INDEX idx_rate_limit_expires (expires_at)
) COMMENT='多副本集中限流计数表';
