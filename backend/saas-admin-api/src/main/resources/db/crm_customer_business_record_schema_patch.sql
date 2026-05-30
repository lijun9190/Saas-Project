-- 新增客户业务记录表，用于保存客户合同、服务周期和关联商机。
CREATE TABLE IF NOT EXISTS crm_customer_business_record (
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
