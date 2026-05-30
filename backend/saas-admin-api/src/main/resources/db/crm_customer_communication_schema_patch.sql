CREATE TABLE IF NOT EXISTS crm_customer_communication (
  id BIGINT PRIMARY KEY AUTO_INCREMENT COMMENT '沟通ID',
  tenant_id BIGINT NOT NULL COMMENT '租户ID',
  customer_id BIGINT NOT NULL COMMENT '客户ID',
  communication_type VARCHAR(32) NOT NULL COMMENT '沟通类型：phone电话，email邮件，meeting会议，im即时消息，other其他',
  content VARCHAR(1000) NOT NULL COMMENT '沟通内容',
  actor_user_id BIGINT NOT NULL COMMENT '记录人用户ID',
  communicated_at DATETIME NOT NULL COMMENT '沟通时间',
  created_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
  INDEX idx_tenant_customer_communicated (tenant_id, customer_id, communicated_at),
  INDEX idx_tenant_actor_created (tenant_id, actor_user_id, created_at)
) COMMENT='客户沟通记录表';
