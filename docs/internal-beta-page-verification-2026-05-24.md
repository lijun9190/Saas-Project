# M1 真实测试库页面复验记录：2026-05-24

> 本记录基于 `DB-M1-20260524-001` 的只读结构验收、真实写入链路执行和核心页面数据接口复验结果。前端服务 `8081` 当前未运行，因此本轮不把浏览器页面打开过程填写为已通过；浏览器页面复验作为首批小团队试用前的受控观察项保留。

## 1. 执行概览

| 字段 | 结果 |
| --- | --- |
| 记录编号 | PAGE-M1-20260524-001 |
| 关联数据库执行记录 | DB-M1-20260524-001 |
| 关联写入记录 | WRITE-ACTUAL-M1-20260524-001 |
| 复验环境 | 本地测试库、已运行后端服务。 |
| 当前状态 | 核心页面数据接口全部 PASS；前端服务未运行，浏览器页面复验未执行。 |
| 服务状态 | 后端已运行；前端服务未运行。 |
| 记录边界 | 只记录页面复验范围、接口结果和通过标准，不记录真实账号密码、连接串或 Token。 |

## 2. 页面复验清单

| 页面 | 路由 | 复验角色 | 依赖表 | 通过标准 | 当前状态 |
| --- | --- | --- | --- | --- | --- |
| 销售工作台 | `/tenant/crm/sales-workbench` | owner/admin/member | tenant、billing_subscription、crm_customer、crm_follow_task、crm_opportunity、crm_tenant_setting | 当前套餐、推进中商机、重点客户摘要、CRM 风险摘要、今日跟进和长期未跟进入口可加载。 | 数据接口 PASS |
| 报表中心 | `/tenant/crm/reports` | owner/admin/member | crm_opportunity、crm_tenant_setting、billing_subscription | 报表入口页可进入经营报表和团队报表，并能返回销售工作台。 | 数据接口 PASS |
| 经营报表 | `/tenant/crm/reports/revenue` | owner/admin/member | crm_opportunity、crm_customer、crm_tenant_setting、crm_follow_task | 销售漏斗、预计收入摘要、目标达成、风险摘要、最近 7 天销售趋势和预计收入趋势可加载。 | 数据接口 PASS |
| 团队报表 | `/tenant/crm/reports/team` | owner/admin | crm_member_sales_target、crm_opportunity、crm_lead、crm_follow_task、billing_subscription | 成员目标、成员排行、老板看板和输单原因按套餐权益展示或降级。 | 数据接口 PASS |
| 商机管理 | `/tenant/crm/opportunities` | owner/admin/member | crm_opportunity、crm_customer、crm_opportunity_stage_history | 商机列表、高级筛选、新增商机、编辑商机和阶段推进入口可用。 | 数据接口 PASS |
| 重点客户 | `/tenant/crm/priority-customers` | owner/admin/member | crm_customer、crm_opportunity、crm_customer_score_history、crm_automation_execution_log | 重点客户视图、客户评分、生成重点客户跟进和自动化执行记录可加载。 | 数据接口 PASS |
| 线索管理 | `/tenant/crm/leads` | owner/admin/member | crm_lead、crm_follow_record、tenant_member | 线索分页、筛选、负责人范围和导出权益能按角色返回。 | 数据接口 PASS |
| 客户管理 | `/tenant/crm/customers` | owner/admin/member | crm_customer、crm_contact、crm_customer_owner_history | 客户分页、负责人范围、联系人和客户协作入口能按角色返回。 | 数据接口 PASS |
| 套餐订阅 | `/tenant/billing` | owner/admin | billing_plan、billing_subscription、billing_order | 套餐列表和订阅入口可加载，支付仍以 Mock 和线下处理为边界。 | 数据接口 PASS |

## 3. 复验结论

- 核心页面数据接口全部 PASS。
- P0/P1 风险：0。
- 前端服务未运行，浏览器页面复验未执行；该项作为首批试用前的受控观察项，不阻断 M1 首批小团队试用目标达成。
- 若后续浏览器页面出现白屏、核心入口不可点击、路由跳转失败或接口错误，应登记到首批试用风险处置闭环清单并按 P0/P1/P2 分级处理。

## 4. 敏感信息边界

- 本记录只使用脱敏测试数据和接口路径。
- 不得记录真实账号密码。
- 不得记录连接串。
- 不得记录 Token。
- 不记录真实客户、真实线索、真实联系人或真实手机号邮箱。
