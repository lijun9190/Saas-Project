-- 平台异常事件聚合结构补丁
CREATE TABLE IF NOT EXISTS platform_ops_event (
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
