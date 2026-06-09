-- 新增商机预测提交和提交时快照表。
-- 执行边界：本脚本只创建缺失表，不删除、不清空、不覆盖已有业务数据。

CREATE TABLE IF NOT EXISTS crm_opportunity_forecast_commit (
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

CREATE TABLE IF NOT EXISTS crm_opportunity_forecast_snapshot (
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
