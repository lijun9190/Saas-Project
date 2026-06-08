CREATE TABLE IF NOT EXISTS platform_pilot_release_gate (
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
