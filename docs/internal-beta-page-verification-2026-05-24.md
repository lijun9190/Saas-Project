# M1 真实测试库页面复验记录：2026-05-24

> 本记录基于 `DB-M1-20260524-001` 的只读结构验收结果，整理 M1 首批试用前需要复验的核心 CRM 页面。当前未启动前后端服务，因此页面状态统一记录为“待人工页面复验”，不得填写为已通过。所有测试账号、租户、客户、日志和截图必须脱敏，不得记录真实账号密码、不得记录连接串、不得记录 Token。

## 1. 执行概览

| 字段 | 结果 |
| --- | --- |
| 记录编号 | PAGE-M1-20260524-001 |
| 关联数据库执行记录 | DB-M1-20260524-001 |
| 复验环境 | 本地测试库结构已只读验收，页面待人工打开复验。 |
| 当前状态 | 待人工页面复验 |
| 服务状态 | 未启动前后端服务 |
| 记录边界 | 只记录页面复验范围和通过标准，不记录真实账号密码、连接串或 Token。 |

## 2. 页面复验清单

| 页面 | 路由 | 复验角色 | 依赖表 | 通过标准 | 当前状态 |
| --- | --- | --- | --- | --- | --- |
| 销售工作台 | `/tenant/crm/sales-workbench` | owner/admin/member | tenant、billing_subscription、crm_customer、crm_follow_task、crm_opportunity、crm_tenant_setting | 当前套餐、推进中商机、重点客户摘要、CRM 风险摘要、今日跟进和长期未跟进入口可加载。 | 待人工页面复验 |
| 报表中心 | `/tenant/crm/reports` | owner/admin/member | crm_opportunity、crm_tenant_setting、billing_subscription | 报表入口页可进入经营报表和团队报表，并能返回销售工作台。 | 待人工页面复验 |
| 经营报表 | `/tenant/crm/reports/revenue` | owner/admin/member | crm_opportunity、crm_customer、crm_tenant_setting、crm_follow_task | 销售漏斗、预计收入摘要、目标达成、风险摘要、最近 7 天销售趋势和预计收入趋势可加载。 | 待人工页面复验 |
| 团队报表 | `/tenant/crm/reports/team` | owner/admin | crm_member_sales_target、crm_opportunity、crm_lead、crm_follow_task、billing_subscription | 成员目标、成员排行、老板看板和输单原因按套餐权益展示或降级。 | 待人工页面复验 |
| 商机管理 | `/tenant/crm/opportunities` | owner/admin/member | crm_opportunity、crm_customer、crm_opportunity_stage_history | 商机列表、高级筛选、新增商机、编辑商机和阶段推进入口可用。 | 待人工页面复验 |
| 重点客户 | `/tenant/crm/priority-customers` | owner/admin/member | crm_customer、crm_opportunity、crm_customer_score_history、crm_automation_execution_log | 重点客户视图、客户评分、生成重点客户跟进和自动化执行记录可加载。 | 待人工页面复验 |

## 3. 复验要求

- 页面复验必须使用测试账号和脱敏测试租户，不得在记录中写入真实账号密码、Token、连接串或真实客户信息。
- owner/admin/member 至少覆盖一个租户后台角色；涉及团队报表和权限边界时应补 owner/admin/member 差异记录。
- 若页面加载失败、数据为空但测试库应有数据、套餐权益未按服务端拦截或出现跨租户数据，应登记到首批试用风险处置闭环清单。
- 如果未实际打开页面，只能保留“待人工页面复验”，不得填写为已通过。

## 4. 未完成边界

- 本轮没有启动前端或后端服务，未做浏览器页面复验。
- 本轮没有执行写入链路，不证明新增线索、客户编辑、商机创建、任务生成或 Mock 支付状态流转可用。
- 本轮没有执行跨租户伪造 `tenantId` 测试，不证明多租户隔离已经实际通过。
- 后续需要结合真实测试账号、测试租户和服务运行状态补充实际复验结果。
