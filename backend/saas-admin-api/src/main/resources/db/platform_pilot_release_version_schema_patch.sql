CREATE TABLE IF NOT EXISTS platform_pilot_release_version (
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

CREATE TABLE IF NOT EXISTS platform_pilot_tenant_version_state (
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

CREATE TABLE IF NOT EXISTS platform_pilot_tenant_version_history (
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
