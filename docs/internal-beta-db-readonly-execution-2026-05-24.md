# M1 真实测试库只读执行记录：2026-05-24

> 本记录来自本地 `saas_project` 测试库的只读结构验收。执行过程只查询数据库元信息和 `information_schema`，未读取业务数据内容，未执行写入、改表、删表、截断表或清库操作。记录已脱敏，未记录数据库密码、未记录连接串、未记录 Token。

## 1. 执行概览

| 字段 | 结果 |
| --- | --- |
| 记录编号 | DB-M1-20260524-001 |
| 执行环境 | 本地测试库 |
| 数据库 | saas_project |
| 数据库版本 | MySQL 8.0.12 |
| 执行方式 | 只读 SQL |
| 查询范围 | `DATABASE()`、`VERSION()`、`information_schema.TABLES`、`information_schema.COLUMNS` |
| 核心表总数 | 30 |
| 执行结果 | 通过 |
| 敏感信息边界 | 未记录数据库密码，未记录连接串，未读取业务数据内容。 |

## 2. 核心表存在情况

| 模块 | 核心表 | 结果 |
| --- | --- | --- |
| 租户与账号 | tenant | OK |
| 租户与账号 | tenant_member | OK |
| 租户与账号 | sys_user | OK |
| 权限 | sys_role | OK |
| 权限 | sys_permission | OK |
| 审计 | audit_log | OK |
| 审计 | auth_login_log | OK |
| CRM 线索 | crm_lead | OK |
| CRM 客户 | crm_customer | OK |
| CRM 客户 | crm_contact | OK |
| CRM 任务 | crm_follow_task | OK |
| CRM 商机 | crm_opportunity | OK |
| CRM 目标 | crm_member_sales_target | OK |
| CRM 历史 | crm_opportunity_stage_history | OK |
| CRM 历史 | crm_customer_score_history | OK |
| CRM 设置 | crm_tenant_setting | OK |
| CRM 自动化 | crm_automation_execution_log | OK |
| 套餐订单 | billing_plan | OK |
| 套餐订单 | billing_order | OK |
| 套餐订单 | billing_subscription | OK |
| 套餐订单 | billing_payment_callback | OK |
| 套餐订单 | billing_refund_record | OK |

结论：本轮列出的 M1 核心表全部存在。

## 3. 销售工作台近期依赖字段

| 表 | 字段 | 结果 |
| --- | --- | --- |
| crm_customer | priority | OK |
| crm_opportunity | loss_reason | OK |
| crm_opportunity | next_follow_at | OK |
| crm_opportunity | updated_at | OK |
| crm_tenant_setting | due_soon_task_hours | OK |
| crm_tenant_setting | opportunity_close_reminder_days | OK |
| crm_tenant_setting | customer_priority_score_weight | OK |
| crm_tenant_setting | customer_unfollowed_score_weight | OK |
| crm_tenant_setting | customer_opportunity_score_weight | OK |

结论：销售工作台、重点客户、商机管理和报表中心近期依赖的结构字段全部存在。

## 4. 未覆盖范围

- 本轮没有执行页面复验，无法证明销售工作台、报表中心、商机管理和重点客户页面在当前服务进程中已刷新到最新代码。
- 本轮没有读取业务数据内容，不判断测试租户数据是否充足。
- 本轮没有执行写入链路，不判断线索新增、客户编辑、商机创建、任务生成和 Mock 支付状态流转是否可写入。
- 本轮没有执行后端测试或前端构建；本轮只覆盖真实测试库只读结构验收。

## 5. 下一步建议

- 基于本记录补充页面复验记录，覆盖销售工作台、报表中心、经营报表、团队报表、商机管理和重点客户。
- 后续执行写入链路前，应明确测试租户和测试账号，继续避免记录真实密码、连接串、Token 或真实客户信息。
- 如页面复验或写入链路发现缺字段、权限异常或套餐拦截异常，应登记到首批试用风险处置闭环清单。
