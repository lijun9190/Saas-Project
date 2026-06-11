-- 为既有环境补齐平台 RBAC 管理权限，只有平台管理员默认获得该权限。
INSERT INTO sys_permission (permission_code, permission_name, permission_group, status)
VALUES ('platform.rbac.manage', '平台权限管理', 'platform', 'active')
ON DUPLICATE KEY UPDATE
  permission_name = VALUES(permission_name),
  permission_group = VALUES(permission_group),
  status = VALUES(status);

INSERT INTO sys_role_permission (role_scope, role_code, permission_code)
VALUES ('platform', 'platform_admin', 'platform.rbac.manage')
ON DUPLICATE KEY UPDATE
  permission_code = VALUES(permission_code);
