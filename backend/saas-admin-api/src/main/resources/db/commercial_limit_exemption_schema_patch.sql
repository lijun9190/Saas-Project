-- 正式商用限额豁免补丁，只创建平台短期豁免表，不接真实支付、发票或外部财务系统。
CREATE TABLE IF NOT EXISTS billing_commercial_limit_exemption (
  id BIGINT PRIMARY KEY AUTO_INCREMENT COMMENT '限额豁免ID',
  tenant_id BIGINT NOT NULL COMMENT '租户ID',
  action_code VARCHAR(64) NOT NULL COMMENT '豁免动作编码',
  entitlement_code VARCHAR(64) NOT NULL COMMENT '权益编码',
  module_name VARCHAR(128) NOT NULL COMMENT '模块名称',
  reason VARCHAR(500) NOT NULL COMMENT '豁免原因',
  valid_until DATETIME NOT NULL COMMENT '豁免有效期',
  active TINYINT(1) NOT NULL DEFAULT 1 COMMENT '是否有效',
  created_by_user_id BIGINT NOT NULL COMMENT '创建人用户ID',
  created_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
  updated_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
  INDEX idx_commercial_limit_exemption_active (tenant_id, action_code, active, valid_until),
  INDEX idx_commercial_limit_exemption_entitlement (tenant_id, entitlement_code, active, valid_until)
) COMMENT='商业限额豁免表';
