CREATE TABLE IF NOT EXISTS platform_pilot_tenant_acceptance_state (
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

CREATE TABLE IF NOT EXISTS platform_pilot_tenant_acceptance_history (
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
