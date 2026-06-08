-- 商业跟进记录补丁，只创建平台侧商业跟进表，不写入真实收款、税务或外部系统字段。
CREATE TABLE IF NOT EXISTS billing_commercial_followup (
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
