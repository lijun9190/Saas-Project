-- M1 真实测试库只读验收脚本
-- 使用范围：仅用于测试库或受控内测库，执行前由人工在当前会话准备 @tenant_id。
-- 输出口径：所有检查只读取当前租户及核心 CRM 数据，不包含任何数据改写语句。

SELECT
  'tenant_snapshot' AS check_code,
  t.id AS tenant_id,
  t.name AS tenant_name,
  t.status AS tenant_status,
  t.created_at AS tenant_created_at
FROM tenant t
WHERE t.id = @tenant_id;

SELECT
  'member_role_summary' AS check_code,
  tm.tenant_id,
  tm.role_code,
  tm.status,
  COUNT(*) AS member_count
FROM tenant_member tm
WHERE tm.tenant_id = @tenant_id
GROUP BY tm.tenant_id, tm.role_code, tm.status
ORDER BY tm.role_code, tm.status;

SELECT
  'crm_customer_summary' AS check_code,
  c.tenant_id,
  COUNT(*) AS customer_count,
  COUNT(DISTINCT c.owner_user_id) AS owner_count,
  SUM(CASE WHEN c.priority = 'vip' THEN 1 ELSE 0 END) AS vip_customer_count
FROM crm_customer c
WHERE c.tenant_id = @tenant_id
GROUP BY c.tenant_id;

SELECT
  'crm_contact_summary' AS check_code,
  c.tenant_id,
  COUNT(*) AS contact_count,
  COUNT(DISTINCT c.customer_id) AS customer_with_contact_count
FROM crm_contact c
WHERE c.tenant_id = @tenant_id
GROUP BY c.tenant_id;

SELECT
  'crm_follow_task_summary' AS check_code,
  ft.tenant_id,
  ft.status,
  COUNT(*) AS task_count,
  SUM(CASE WHEN ft.due_at < NOW() AND ft.status = 'pending' THEN 1 ELSE 0 END) AS overdue_pending_count
FROM crm_follow_task ft
WHERE ft.tenant_id = @tenant_id
GROUP BY ft.tenant_id, ft.status
ORDER BY ft.status;

SELECT
  'crm_opportunity_summary' AS check_code,
  o.tenant_id,
  o.status,
  COUNT(*) AS opportunity_count,
  COALESCE(SUM(o.amount_cent), 0) AS amount_cent
FROM crm_opportunity o
WHERE o.tenant_id = @tenant_id
GROUP BY o.tenant_id, o.status
ORDER BY o.status;

SELECT
  'billing_subscription_snapshot' AS check_code,
  bs.tenant_id,
  bs.plan_code,
  bs.status,
  bs.source,
  bs.started_at,
  bs.expires_at
FROM billing_subscription bs
WHERE bs.tenant_id = @tenant_id
ORDER BY bs.started_at DESC;

SELECT
  'crm_cross_tenant_orphan_contact' AS check_code,
  COUNT(*) AS suspicious_count
FROM crm_contact cc
LEFT JOIN crm_customer cu ON cu.id = cc.customer_id AND cu.tenant_id = cc.tenant_id
WHERE cc.tenant_id = @tenant_id
  AND cu.id IS NULL;

SELECT
  'crm_cross_tenant_orphan_task' AS check_code,
  COUNT(*) AS suspicious_count
FROM crm_follow_task ft
LEFT JOIN crm_customer cu ON cu.id = ft.source_id
  AND cu.tenant_id = ft.tenant_id
  AND ft.source_type = 'customer'
WHERE ft.tenant_id = @tenant_id
  AND ft.source_type = 'customer'
  AND cu.id IS NULL;

SELECT
  'crm_cross_tenant_orphan_opportunity' AS check_code,
  COUNT(*) AS suspicious_count
FROM crm_opportunity o
LEFT JOIN crm_customer cu ON cu.id = o.customer_id AND cu.tenant_id = o.tenant_id
WHERE o.tenant_id = @tenant_id
  AND cu.id IS NULL;
