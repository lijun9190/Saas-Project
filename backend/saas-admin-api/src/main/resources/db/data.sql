INSERT INTO billing_plan (code, name, price_cent, member_limit, customer_limit, lead_limit,
                          export_enabled, analytics_enabled, monthly_export_limit, automation_rule_limit, report_level)
VALUES
  ('free', '免费版', 0, 3, 20, 50, 0, 0, 0, 0, 'none'),
  ('basic', '基础版', 9900, 20, 500, 2000, 1, 0, 20, 3, 'basic'),
  ('professional', '专业版', 29900, 100, 5000, 20000, 1, 1, 200, 20, 'advanced');

INSERT INTO sys_role (role_code, role_name, role_scope, built_in, data_scope, status)
VALUES
  ('owner', '企业所有者', 'tenant', 1, 'all', 'active'),
  ('admin', '企业管理员', 'tenant', 1, 'all', 'active'),
  ('department_manager', '部门主管', 'tenant', 1, 'department_and_children', 'active'),
  ('member', '企业成员', 'tenant', 1, 'self', 'active'),
  ('platform_admin', '平台管理员', 'platform', 1, 'all', 'active'),
  ('platform_operator', '平台运营', 'platform', 1, 'all', 'active');

INSERT INTO sys_permission (permission_code, permission_name, permission_group, status)
VALUES
  ('tenant.profile.manage', '企业资料管理', 'tenant', 'active'),
  ('member.manage', '成员管理', 'member', 'active'),
  ('crm.manage', 'CRM 管理', 'crm', 'active'),
  ('crm.lead.manage', '线索管理', 'crm', 'active'),
  ('crm.customer.manage', '客户管理', 'crm', 'active'),
  ('crm.follow.manage', '跟进记录管理', 'crm', 'active'),
  ('crm.assignment.manage', '线索分配管理', 'crm', 'active'),
  ('crm.opportunity.manage', '商机管理', 'crm', 'active'),
  ('billing.manage', '订阅账单管理', 'billing', 'active'),
  ('customer.export', '客户导出', 'crm', 'active'),
  ('dashboard.view', '经营看板查看', 'dashboard', 'active'),
  ('platform.tenant.manage', '平台租户管理', 'platform', 'active'),
  ('platform.user.manage', '平台用户管理', 'platform', 'active'),
  ('platform.order.manage', '平台订单管理', 'platform', 'active'),
  ('platform.plan.manage', '平台套餐管理', 'platform', 'active'),
  ('platform.audit.view', '平台审计查看', 'platform', 'active');

INSERT INTO sys_role_permission (role_scope, role_code, permission_code)
VALUES
  ('tenant', 'owner', 'tenant.profile.manage'),
  ('tenant', 'owner', 'member.manage'),
  ('tenant', 'owner', 'crm.manage'),
  ('tenant', 'owner', 'crm.lead.manage'),
  ('tenant', 'owner', 'crm.customer.manage'),
  ('tenant', 'owner', 'crm.follow.manage'),
  ('tenant', 'owner', 'crm.assignment.manage'),
  ('tenant', 'owner', 'crm.opportunity.manage'),
  ('tenant', 'owner', 'billing.manage'),
  ('tenant', 'owner', 'customer.export'),
  ('tenant', 'owner', 'dashboard.view'),
  ('tenant', 'admin', 'tenant.profile.manage'),
  ('tenant', 'admin', 'member.manage'),
  ('tenant', 'admin', 'crm.manage'),
  ('tenant', 'admin', 'crm.lead.manage'),
  ('tenant', 'admin', 'crm.customer.manage'),
  ('tenant', 'admin', 'crm.follow.manage'),
  ('tenant', 'admin', 'crm.assignment.manage'),
  ('tenant', 'admin', 'crm.opportunity.manage'),
  ('tenant', 'admin', 'customer.export'),
  ('tenant', 'admin', 'dashboard.view'),
  ('tenant', 'member', 'crm.lead.manage'),
  ('tenant', 'member', 'crm.customer.manage'),
  ('tenant', 'member', 'crm.follow.manage'),
  ('tenant', 'member', 'crm.opportunity.manage'),
  ('tenant', 'member', 'dashboard.view'),
  ('platform', 'platform_admin', 'platform.tenant.manage'),
  ('platform', 'platform_admin', 'platform.user.manage'),
  ('platform', 'platform_admin', 'platform.order.manage'),
  ('platform', 'platform_admin', 'platform.plan.manage'),
  ('platform', 'platform_admin', 'platform.audit.view'),
  ('platform', 'platform_operator', 'platform.tenant.manage'),
  ('platform', 'platform_operator', 'platform.order.manage'),
  ('platform', 'platform_operator', 'platform.audit.view');
