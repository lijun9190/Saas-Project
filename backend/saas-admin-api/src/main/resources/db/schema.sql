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
  created_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间'
) COMMENT='系统用户表';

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

CREATE TABLE tenant_member (
  id BIGINT PRIMARY KEY AUTO_INCREMENT COMMENT '成员ID',
  tenant_id BIGINT NOT NULL COMMENT '租户ID',
  user_id BIGINT NOT NULL COMMENT '用户ID',
  role_code VARCHAR(32) NOT NULL COMMENT '角色编码',
  status VARCHAR(32) NOT NULL DEFAULT 'active' COMMENT '状态',
  joined_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '加入时间',
  UNIQUE KEY uk_tenant_user (tenant_id, user_id)
) COMMENT='企业成员表';

CREATE TABLE sys_role (
  id BIGINT PRIMARY KEY AUTO_INCREMENT COMMENT '角色ID',
  role_code VARCHAR(64) NOT NULL COMMENT '角色编码',
  role_name VARCHAR(64) NOT NULL COMMENT '角色名称',
  role_scope VARCHAR(32) NOT NULL COMMENT '角色范围：tenant租户，platform平台',
  built_in TINYINT NOT NULL DEFAULT 1 COMMENT '是否内置角色',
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

CREATE TABLE crm_lead (
  id BIGINT PRIMARY KEY AUTO_INCREMENT COMMENT '线索ID',
  tenant_id BIGINT NOT NULL COMMENT '租户ID',
  name VARCHAR(128) NOT NULL COMMENT '线索名称',
  source VARCHAR(64) NOT NULL COMMENT '来源',
  phone VARCHAR(32) NULL COMMENT '联系电话',
  email VARCHAR(128) NULL COMMENT '联系邮箱',
  owner_user_id BIGINT NOT NULL COMMENT '负责人用户ID',
  status VARCHAR(32) NOT NULL DEFAULT 'new' COMMENT '状态',
  converted_customer_id BIGINT NULL COMMENT '转化客户ID',
  created_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
  INDEX idx_tenant_owner (tenant_id, owner_user_id),
  INDEX idx_tenant_phone (tenant_id, phone),
  INDEX idx_tenant_email (tenant_id, email)
) COMMENT='CRM线索表';

CREATE TABLE crm_customer (
  id BIGINT PRIMARY KEY AUTO_INCREMENT COMMENT '客户ID',
  tenant_id BIGINT NOT NULL COMMENT '租户ID',
  name VARCHAR(128) NOT NULL COMMENT '客户名称',
  owner_user_id BIGINT NOT NULL COMMENT '负责人用户ID',
  source_lead_id BIGINT NULL COMMENT '来源线索ID',
  contact_name VARCHAR(64) NULL COMMENT '联系人姓名',
  priority VARCHAR(32) NOT NULL DEFAULT 'normal' COMMENT '客户优先级：normal普通，high高，vip重点',
  created_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
  INDEX idx_tenant_owner (tenant_id, owner_user_id),
  INDEX idx_tenant_priority (tenant_id, priority)
) COMMENT='CRM客户表';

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

CREATE TABLE crm_member_sales_target (
  id BIGINT PRIMARY KEY AUTO_INCREMENT COMMENT '目标ID',
  tenant_id BIGINT NOT NULL COMMENT '租户ID',
  owner_user_id BIGINT NOT NULL COMMENT '目标成员用户ID',
  target_month CHAR(7) NOT NULL COMMENT '目标月份yyyy-MM',
  target_amount_cent BIGINT NOT NULL DEFAULT 0 COMMENT '目标成交金额分',
  updated_by BIGINT NULL COMMENT '最后更新人用户ID',
  updated_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
  UNIQUE KEY uk_tenant_owner_month (tenant_id, owner_user_id, target_month),
  INDEX idx_tenant_month (tenant_id, target_month)
) COMMENT='成员销售目标表';

CREATE TABLE crm_customer_owner_history (
  id BIGINT PRIMARY KEY AUTO_INCREMENT COMMENT '历史ID',
  tenant_id BIGINT NOT NULL COMMENT '租户ID',
  customer_id BIGINT NOT NULL COMMENT '客户ID',
  from_owner_user_id BIGINT NULL COMMENT '原负责人用户ID',
  to_owner_user_id BIGINT NOT NULL COMMENT '新负责人用户ID',
  actor_user_id BIGINT NOT NULL COMMENT '操作人用户ID',
  changed_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '变更时间',
  INDEX idx_tenant_customer_changed (tenant_id, customer_id, changed_at),
  INDEX idx_tenant_to_owner (tenant_id, to_owner_user_id)
) COMMENT='客户负责人变更历史表';

CREATE TABLE crm_customer_note (
  id BIGINT PRIMARY KEY AUTO_INCREMENT COMMENT '备注ID',
  tenant_id BIGINT NOT NULL COMMENT '租户ID',
  customer_id BIGINT NOT NULL COMMENT '客户ID',
  actor_user_id BIGINT NOT NULL COMMENT '操作人用户ID',
  content VARCHAR(1000) NOT NULL COMMENT '备注内容',
  created_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
  INDEX idx_tenant_customer_created (tenant_id, customer_id, created_at)
) COMMENT='客户内部备注表';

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
  is_primary TINYINT(1) NOT NULL DEFAULT 0 COMMENT '是否主要联系人',
  primary_customer_id BIGINT GENERATED ALWAYS AS (CASE WHEN is_primary = 1 THEN customer_id ELSE NULL END) STORED COMMENT '主联系人客户ID',
  created_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
  INDEX idx_tenant_customer (tenant_id, customer_id),
  UNIQUE KEY uk_tenant_primary_contact (tenant_id, primary_customer_id)
) COMMENT='CRM联系人表';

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
  to_owner_user_id BIGINT NOT NULL COMMENT '新负责人用户ID',
  actor_user_id BIGINT NOT NULL COMMENT '操作人用户ID',
  assigned_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '分配时间',
  INDEX idx_tenant_lead_assigned (tenant_id, lead_id, assigned_at),
  INDEX idx_tenant_to_owner (tenant_id, to_owner_user_id)
) COMMENT='线索负责人变更历史表';

CREATE TABLE crm_opportunity (
  id BIGINT PRIMARY KEY AUTO_INCREMENT COMMENT '商机ID',
  tenant_id BIGINT NOT NULL COMMENT '租户ID',
  customer_id BIGINT NOT NULL COMMENT '客户ID',
  name VARCHAR(128) NOT NULL COMMENT '商机名称',
  owner_user_id BIGINT NOT NULL COMMENT '负责人用户ID',
  amount_cent INT NOT NULL DEFAULT 0 COMMENT '预计成交金额分',
  stage VARCHAR(32) NOT NULL DEFAULT 'qualified' COMMENT '阶段：qualified需求确认，proposal报价，negotiation谈判，won赢单，lost输单',
  status VARCHAR(32) NOT NULL DEFAULT 'open' COMMENT '状态：open推进中，won赢单，lost输单',
  loss_reason VARCHAR(255) NULL COMMENT '输单原因',
  expected_close_date DATE NULL COMMENT '预计成交日期',
  next_follow_at DATETIME NULL COMMENT '下次跟进时间',
  created_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
  updated_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
  INDEX idx_tenant_owner_stage (tenant_id, owner_user_id, stage),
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
  changed_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '变更时间',
  INDEX idx_tenant_customer_changed (tenant_id, customer_id, changed_at),
  INDEX idx_tenant_opportunity_changed (tenant_id, opportunity_id, changed_at)
) COMMENT='商机阶段变更历史表';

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

CREATE TABLE crm_automation_rule (
  id BIGINT PRIMARY KEY AUTO_INCREMENT COMMENT '规则ID',
  tenant_id BIGINT NOT NULL COMMENT '租户ID',
  name VARCHAR(128) NOT NULL COMMENT '规则名称',
  trigger_type VARCHAR(64) NOT NULL COMMENT '触发类型',
  action_type VARCHAR(64) NOT NULL COMMENT '动作类型',
  status VARCHAR(32) NOT NULL DEFAULT 'active' COMMENT '状态',
  created_by BIGINT NOT NULL COMMENT '创建人用户ID',
  created_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
  INDEX idx_tenant_status (tenant_id, status)
) COMMENT='租户自定义自动化规则表';

CREATE TABLE crm_automation_execution_log (
  id BIGINT PRIMARY KEY AUTO_INCREMENT COMMENT '执行日志ID',
  tenant_id BIGINT NOT NULL COMMENT '租户ID',
  rule_code VARCHAR(64) NOT NULL COMMENT '规则编码',
  rule_name VARCHAR(128) NOT NULL COMMENT '规则名称',
  trigger_type VARCHAR(64) NOT NULL COMMENT '触发类型',
  status VARCHAR(32) NOT NULL COMMENT '执行状态：success成功，failed失败',
  created_count INT NOT NULL DEFAULT 0 COMMENT '创建数量',
  skipped_count INT NOT NULL DEFAULT 0 COMMENT '跳过数量',
  detail VARCHAR(500) NULL COMMENT '执行说明',
  executed_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '执行时间',
  INDEX idx_tenant_executed_at (tenant_id, executed_at),
  INDEX idx_tenant_rule (tenant_id, rule_code)
) COMMENT='CRM自动化执行日志表';

CREATE TABLE billing_plan (
  code VARCHAR(32) PRIMARY KEY COMMENT '套餐编码',
  name VARCHAR(64) NOT NULL COMMENT '套餐名称',
  price_cent INT NOT NULL COMMENT '价格分',
  member_limit INT NOT NULL COMMENT '成员上限',
  customer_limit INT NOT NULL COMMENT '客户上限',
  lead_limit INT NOT NULL DEFAULT 50 COMMENT '线索上限',
  export_enabled TINYINT(1) NOT NULL DEFAULT 0 COMMENT '是否允许导出',
  analytics_enabled TINYINT(1) NOT NULL DEFAULT 0 COMMENT '是否允许看板',
  monthly_export_limit INT NOT NULL DEFAULT 0 COMMENT '每月导出次数上限',
  automation_rule_limit INT NOT NULL DEFAULT 0 COMMENT '可配置自动化规则上限',
  report_level VARCHAR(32) NOT NULL DEFAULT 'none' COMMENT '报表访问等级：none无，basic基础，advanced高级'
) COMMENT='套餐定义表';

CREATE TABLE billing_subscription (
  id BIGINT PRIMARY KEY AUTO_INCREMENT COMMENT '订阅ID',
  tenant_id BIGINT NOT NULL UNIQUE COMMENT '租户ID',
  plan_code VARCHAR(32) NOT NULL COMMENT '套餐编码',
  status VARCHAR(32) NOT NULL DEFAULT 'active' COMMENT '状态',
  source VARCHAR(32) NOT NULL COMMENT '开通来源',
  started_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '开始时间',
  expires_at DATETIME NULL COMMENT '正式到期时间，历史数据为空时由服务端按 started_at 加 30 天过渡判断'
) COMMENT='企业订阅表';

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
  INDEX idx_callback_key (callback_key),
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
  detail VARCHAR(255) NOT NULL COMMENT '详情',
  created_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
  INDEX idx_tenant_action (tenant_id, action)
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
