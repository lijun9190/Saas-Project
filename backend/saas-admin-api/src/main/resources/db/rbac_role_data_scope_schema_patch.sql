ALTER TABLE sys_role
  ADD COLUMN data_scope VARCHAR(32) NOT NULL DEFAULT 'self'
  COMMENT '数据范围：self本人，department本部门，department_and_children部门及下级，all全租户'
  AFTER built_in;

UPDATE sys_role
SET data_scope = 'all'
WHERE role_scope = 'tenant'
  AND role_code IN ('owner', 'admin', 'tenant_admin');

UPDATE sys_role
SET data_scope = 'department_and_children'
WHERE role_scope = 'tenant'
  AND role_code = 'department_manager';
