INSERT INTO billing_plan (code, name, price_cent, member_limit, customer_limit, export_enabled, analytics_enabled)
VALUES
  ('free', '免费版', 0, 3, 20, 0, 0),
  ('basic', '基础版', 9900, 20, 500, 1, 0),
  ('professional', '专业版', 29900, 100, 5000, 1, 1);
