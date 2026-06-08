CREATE TABLE IF NOT EXISTS platform_pilot_release_readiness_snapshot (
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
