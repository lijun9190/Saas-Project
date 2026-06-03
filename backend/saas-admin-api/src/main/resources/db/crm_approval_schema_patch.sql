CREATE TABLE IF NOT EXISTS crm_approval_definition (
  id BIGINT PRIMARY KEY AUTO_INCREMENT COMMENT '审批定义ID',
  tenant_id BIGINT NOT NULL COMMENT '租户ID',
  object_type VARCHAR(32) NOT NULL COMMENT '审批对象类型：quote报价，contract合同，contract_void合同作废，customer_transfer客户转移，handover_review交接复核，quote_discount折扣，bulk_operation批量操作',
  definition_name VARCHAR(128) NOT NULL COMMENT '审批定义名称',
  approver_role_code VARCHAR(64) NOT NULL COMMENT '审批角色编码',
  active TINYINT(1) NOT NULL DEFAULT 1 COMMENT '是否启用',
  created_by_user_id BIGINT NOT NULL COMMENT '创建人用户ID',
  created_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
  updated_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
  UNIQUE KEY uk_tenant_object_definition (tenant_id, object_type, definition_name),
  INDEX idx_tenant_object_active (tenant_id, object_type, active)
) COMMENT='CRM审批定义表';

CREATE TABLE IF NOT EXISTS crm_approval_instance (
  id BIGINT PRIMARY KEY AUTO_INCREMENT COMMENT '审批实例ID',
  tenant_id BIGINT NOT NULL COMMENT '租户ID',
  definition_id BIGINT NOT NULL COMMENT '审批定义ID',
  object_type VARCHAR(32) NOT NULL COMMENT '审批对象类型',
  object_id BIGINT NOT NULL COMMENT '审批对象ID',
  initiator_user_id BIGINT NOT NULL COMMENT '发起人用户ID',
  instance_status VARCHAR(32) NOT NULL COMMENT '审批实例状态',
  current_approver_role_code VARCHAR(64) NOT NULL COMMENT '当前审批角色编码',
  created_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
  updated_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
  INDEX idx_tenant_object_approval (tenant_id, object_type, object_id, instance_status),
  INDEX idx_tenant_status_created (tenant_id, instance_status, created_at)
) COMMENT='CRM审批实例表';

CREATE TABLE IF NOT EXISTS crm_approval_node (
  id BIGINT PRIMARY KEY AUTO_INCREMENT COMMENT '审批节点ID',
  tenant_id BIGINT NOT NULL COMMENT '租户ID',
  instance_id BIGINT NOT NULL COMMENT '审批实例ID',
  node_order INT NOT NULL DEFAULT 1 COMMENT '节点顺序',
  approver_role_code VARCHAR(64) NOT NULL COMMENT '审批角色编码',
  node_status VARCHAR(32) NOT NULL COMMENT '节点状态',
  created_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
  updated_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
  INDEX idx_tenant_instance_node (tenant_id, instance_id, node_order)
) COMMENT='CRM审批节点表';

CREATE TABLE IF NOT EXISTS crm_approval_action_record (
  id BIGINT PRIMARY KEY AUTO_INCREMENT COMMENT '审批操作记录ID',
  tenant_id BIGINT NOT NULL COMMENT '租户ID',
  instance_id BIGINT NOT NULL COMMENT '审批实例ID',
  actor_user_id BIGINT NOT NULL COMMENT '操作人用户ID',
  action_type VARCHAR(32) NOT NULL COMMENT '操作类型：submit提交，approve通过，reject拒绝',
  action_comment VARCHAR(500) NULL COMMENT '操作备注',
  from_status VARCHAR(32) NULL COMMENT '操作前状态',
  to_status VARCHAR(32) NOT NULL COMMENT '操作后状态',
  created_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
  INDEX idx_tenant_instance_action (tenant_id, instance_id, created_at)
) COMMENT='CRM审批操作记录表';

CREATE TABLE IF NOT EXISTS crm_approval_rule (
  id BIGINT PRIMARY KEY AUTO_INCREMENT COMMENT '审批规则ID',
  tenant_id BIGINT NOT NULL COMMENT '租户ID',
  quote_discount_threshold_rate INT NOT NULL DEFAULT 80 COMMENT '报价折扣审批阈值百分比',
  contract_amount_threshold_cent BIGINT NOT NULL DEFAULT 0 COMMENT '合同金额审批阈值分',
  approver_role_code VARCHAR(64) NOT NULL COMMENT '审批角色编码',
  updated_by BIGINT NULL COMMENT '最后更新人用户ID',
  updated_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
  UNIQUE KEY uk_tenant_approval_rule (tenant_id)
) COMMENT='CRM审批阈值规则表';
