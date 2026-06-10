-- 新增产品目录、商机产品明细、报价单和合同记录表，用于成交链路最小闭环。

CREATE TABLE IF NOT EXISTS crm_product (
  id BIGINT PRIMARY KEY AUTO_INCREMENT COMMENT '产品ID',
  tenant_id BIGINT NOT NULL COMMENT '租户ID',
  name VARCHAR(128) NOT NULL COMMENT '产品名称',
  product_code VARCHAR(64) NOT NULL COMMENT '产品编码',
  product_type VARCHAR(32) NOT NULL COMMENT '产品类型：service服务，goods商品',
  standard_price_cent BIGINT NOT NULL DEFAULT 0 COMMENT '标准价分',
  unit VARCHAR(32) NULL COMMENT '计价单位',
  status VARCHAR(32) NOT NULL DEFAULT 'active' COMMENT '状态：active启用，inactive停用',
  description VARCHAR(500) NULL COMMENT '说明',
  created_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
  updated_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
  UNIQUE KEY uk_tenant_product_code (tenant_id, product_code),
  INDEX idx_tenant_product_status (tenant_id, status)
) COMMENT='CRM产品服务目录表';

CREATE TABLE IF NOT EXISTS crm_product_price_version (
  id BIGINT PRIMARY KEY AUTO_INCREMENT COMMENT '价格版本ID',
  tenant_id BIGINT NOT NULL COMMENT '租户ID',
  product_id BIGINT NOT NULL COMMENT '产品ID',
  version_no INT NOT NULL COMMENT '价格版本号',
  price_cent BIGINT NOT NULL DEFAULT 0 COMMENT '价格分',
  effective_date DATE NULL COMMENT '生效日期',
  expire_date DATE NULL COMMENT '失效日期',
  change_reason VARCHAR(500) NULL COMMENT '价格变更原因',
  created_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
  UNIQUE KEY uk_tenant_product_version (tenant_id, product_id, version_no),
  INDEX idx_tenant_product_price_version (tenant_id, product_id, created_at)
) COMMENT='CRM产品价格版本表';

CREATE TABLE IF NOT EXISTS crm_product_bundle_item (
  id BIGINT PRIMARY KEY AUTO_INCREMENT COMMENT '组合明细ID',
  tenant_id BIGINT NOT NULL COMMENT '租户ID',
  bundle_product_id BIGINT NOT NULL COMMENT '组合产品ID',
  component_product_id BIGINT NOT NULL COMMENT '组合成员产品ID',
  component_product_name VARCHAR(128) NOT NULL COMMENT '组合成员产品名称快照',
  quantity INT NOT NULL DEFAULT 1 COMMENT '成员数量',
  created_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
  INDEX idx_tenant_bundle_product (tenant_id, bundle_product_id),
  INDEX idx_tenant_bundle_component (tenant_id, component_product_id)
) COMMENT='CRM产品组合明细表';

CREATE TABLE IF NOT EXISTS crm_product_status_history (
  id BIGINT PRIMARY KEY AUTO_INCREMENT COMMENT '启停历史ID',
  tenant_id BIGINT NOT NULL COMMENT '租户ID',
  product_id BIGINT NOT NULL COMMENT '产品ID',
  from_status VARCHAR(32) NULL COMMENT '变更前状态',
  to_status VARCHAR(32) NOT NULL COMMENT '变更后状态',
  changed_by_user_id BIGINT NOT NULL COMMENT '操作人用户ID',
  change_reason VARCHAR(500) NULL COMMENT '状态变更原因',
  created_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
  INDEX idx_tenant_product_status_history (tenant_id, product_id, created_at)
) COMMENT='CRM产品启停历史表';

CREATE TABLE IF NOT EXISTS crm_opportunity_line_item (
  id BIGINT PRIMARY KEY AUTO_INCREMENT COMMENT '明细ID',
  tenant_id BIGINT NOT NULL COMMENT '租户ID',
  opportunity_id BIGINT NOT NULL COMMENT '商机ID',
  product_id BIGINT NOT NULL COMMENT '产品ID',
  product_name VARCHAR(128) NOT NULL COMMENT '产品名称快照',
  quantity INT NOT NULL DEFAULT 1 COMMENT '数量',
  unit_price_cent BIGINT NOT NULL DEFAULT 0 COMMENT '单价分',
  discount_rate INT NOT NULL DEFAULT 100 COMMENT '折扣百分比',
  amount_cent BIGINT NOT NULL DEFAULT 0 COMMENT '明细金额分',
  created_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
  INDEX idx_tenant_opportunity (tenant_id, opportunity_id),
  INDEX idx_tenant_product (tenant_id, product_id)
) COMMENT='商机产品明细表';

CREATE TABLE IF NOT EXISTS crm_quote (
  id BIGINT PRIMARY KEY AUTO_INCREMENT COMMENT '报价单ID',
  tenant_id BIGINT NOT NULL COMMENT '租户ID',
  opportunity_id BIGINT NOT NULL COMMENT '商机ID',
  quote_no VARCHAR(64) NOT NULL COMMENT '报价单编号',
  quote_name VARCHAR(128) NOT NULL COMMENT '报价单名称',
  quote_status VARCHAR(32) NOT NULL COMMENT '报价状态',
  total_amount_cent BIGINT NOT NULL DEFAULT 0 COMMENT '报价总金额分',
  version_no INT NOT NULL DEFAULT 1 COMMENT '报价版本号',
  source_quote_id BIGINT NULL COMMENT '来源报价ID',
  valid_until DATE NULL COMMENT '报价有效期',
  discount_reason VARCHAR(500) NULL COMMENT '折扣原因',
  created_by_user_id BIGINT NOT NULL COMMENT '创建人用户ID',
  created_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
  updated_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
  UNIQUE KEY uk_tenant_quote_no (tenant_id, quote_no),
  INDEX idx_tenant_opportunity_quote (tenant_id, opportunity_id, created_at),
  INDEX idx_tenant_quote_version (tenant_id, opportunity_id, version_no)
) COMMENT='CRM报价单表';

CREATE TABLE IF NOT EXISTS crm_quote_line_item (
  id BIGINT PRIMARY KEY AUTO_INCREMENT COMMENT '报价明细ID',
  tenant_id BIGINT NOT NULL COMMENT '租户ID',
  quote_id BIGINT NOT NULL COMMENT '报价单ID',
  source_line_item_id BIGINT NULL COMMENT '来源报价明细ID',
  product_id BIGINT NOT NULL COMMENT '产品ID',
  product_name VARCHAR(128) NOT NULL COMMENT '产品名称快照',
  quantity INT NOT NULL DEFAULT 1 COMMENT '数量',
  unit_price_cent BIGINT NOT NULL DEFAULT 0 COMMENT '单价分',
  discount_rate INT NOT NULL DEFAULT 100 COMMENT '折扣百分比',
  amount_cent BIGINT NOT NULL DEFAULT 0 COMMENT '明细金额分',
  created_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
  INDEX idx_tenant_quote (tenant_id, quote_id)
) COMMENT='报价单明细表';

CREATE TABLE IF NOT EXISTS crm_quote_status_history (
  id BIGINT PRIMARY KEY AUTO_INCREMENT COMMENT '报价状态历史ID',
  tenant_id BIGINT NOT NULL COMMENT '租户ID',
  quote_id BIGINT NOT NULL COMMENT '报价单ID',
  from_status VARCHAR(32) NULL COMMENT '变更前状态',
  to_status VARCHAR(32) NOT NULL COMMENT '变更后状态',
  changed_by_user_id BIGINT NOT NULL COMMENT '操作人用户ID',
  change_reason VARCHAR(500) NULL COMMENT '状态变更原因',
  created_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
  INDEX idx_tenant_quote_status_history (tenant_id, quote_id, created_at)
) COMMENT='CRM报价状态历史表';

CREATE TABLE IF NOT EXISTS crm_contract (
  id BIGINT PRIMARY KEY AUTO_INCREMENT COMMENT '合同ID',
  tenant_id BIGINT NOT NULL COMMENT '租户ID',
  customer_id BIGINT NOT NULL COMMENT '客户ID',
  opportunity_id BIGINT NOT NULL COMMENT '商机ID',
  quote_id BIGINT NULL COMMENT '报价单ID',
  contract_no VARCHAR(64) NOT NULL COMMENT '合同编号',
  contract_name VARCHAR(128) NOT NULL COMMENT '合同名称',
  amount_cent BIGINT NOT NULL DEFAULT 0 COMMENT '合同金额分',
  signed_date DATE NULL COMMENT '签约日期',
  effective_date DATE NULL COMMENT '生效日期',
  expire_date DATE NULL COMMENT '到期日期',
  contract_status VARCHAR(32) NOT NULL COMMENT '合同状态',
  version_no INT NOT NULL DEFAULT 1 COMMENT '合同版本号',
  source_contract_id BIGINT NULL COMMENT '来源合同ID',
  change_type VARCHAR(32) NULL COMMENT '合同版本类型：new新签，change变更，renewal续签',
  change_reason VARCHAR(500) NULL COMMENT '合同变更或续签原因',
  terminate_reason VARCHAR(500) NULL COMMENT '合同终止原因',
  void_reason VARCHAR(500) NULL COMMENT '合同作废原因',
  approval_status VARCHAR(32) NULL COMMENT '合同审批状态',
  attachment_template_code VARCHAR(64) NULL COMMENT '合同附件模板编码',
  created_by_user_id BIGINT NOT NULL COMMENT '创建人用户ID',
  created_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
  updated_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
  UNIQUE KEY uk_tenant_contract_no (tenant_id, contract_no),
  INDEX idx_tenant_customer_contract (tenant_id, customer_id, created_at),
  INDEX idx_tenant_opportunity_contract (tenant_id, opportunity_id),
  INDEX idx_tenant_source_contract (tenant_id, source_contract_id, version_no)
) COMMENT='CRM合同记录表';

CREATE TABLE IF NOT EXISTS crm_contract_status_history (
  id BIGINT PRIMARY KEY AUTO_INCREMENT COMMENT '合同状态历史ID',
  tenant_id BIGINT NOT NULL COMMENT '租户ID',
  contract_id BIGINT NOT NULL COMMENT '合同ID',
  from_status VARCHAR(32) NULL COMMENT '变更前状态',
  to_status VARCHAR(32) NOT NULL COMMENT '变更后状态',
  changed_by_user_id BIGINT NOT NULL COMMENT '操作人用户ID',
  change_reason VARCHAR(500) NULL COMMENT '状态变更原因',
  created_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
  INDEX idx_tenant_contract_status_history (tenant_id, contract_id, created_at)
) COMMENT='CRM合同状态历史表';
