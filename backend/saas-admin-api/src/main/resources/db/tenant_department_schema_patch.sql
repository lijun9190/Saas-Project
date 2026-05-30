-- 新增租户部门结构，并为成员补充所属部门字段。
CREATE TABLE IF NOT EXISTS tenant_department (
  id BIGINT PRIMARY KEY AUTO_INCREMENT COMMENT '部门ID',
  tenant_id BIGINT NOT NULL COMMENT '租户ID',
  parent_id BIGINT NULL COMMENT '上级部门ID',
  department_name VARCHAR(128) NOT NULL COMMENT '部门名称',
  status VARCHAR(32) NOT NULL DEFAULT 'active' COMMENT '状态',
  created_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
  INDEX idx_tenant_parent (tenant_id, parent_id)
) COMMENT='租户部门表';

ALTER TABLE tenant_member
  ADD COLUMN department_id BIGINT NULL COMMENT '所属部门ID' AFTER role_code,
  ADD INDEX idx_tenant_department (tenant_id, department_id);
