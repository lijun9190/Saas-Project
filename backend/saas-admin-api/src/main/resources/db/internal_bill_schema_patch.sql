-- 内部账单模型补丁，只创建内部应收口径表，不接真实收款、发票或外部财务系统。
CREATE TABLE IF NOT EXISTS billing_internal_bill (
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
