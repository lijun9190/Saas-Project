# 租户隔离资产与风险清单

## 盘点结论

- MyBatis 实体和 Mapper 各 120 个，逐模块一一对应：CRM 76、租户与平台运营 19、计费 12、集成 4、RBAC 3、安全 2，审计、认证、通知、系统各 1。
- 直接 `selectById`、`updateById`、`deleteById` 共 177 处，其中平台管理和公共安全表按主键访问属于受控能力，租户业务对象按主键访问需要逐步收敛。
- 调度入口包括订单过期关闭、订阅到期降级、密码重置令牌清理和演示租户种子重试。
- 当前租户条件主要来自控制器解析的 `TenantContext` 和服务参数；框架层此前没有自动补充租户条件。

## 表分类

| 分类 | 代表表 | 当前边界 | R6 处理 |
| --- | --- | --- | --- |
| 租户 CRM 表 | `crm_customer`、`crm_lead`、`crm_ticket` 及其子资源 | 服务参数中的 `tenant_id`、数据范围服务 | 首批三张主表启用租户拦截器，子资源后续按模块扩展 |
| 租户配置与组织表 | `tenant_member`、`tenant_department`、`crm_tenant_*` | 租户服务显式条件、owner 状态机 | 暂不灰度，避免破坏注册、初始化和平台交付 |
| 租户计费与集成表 | `billing_subscription`、`billing_order`、`integration_*` | 租户条件、可信支付状态机、API Key 推导 | 保留服务层边界，后续独立评估拦截器 |
| 平台表 | `platform_*`、`billing_plan`、`sys_role`、`sys_permission` | 平台角色和平台服务 | 永久忽略租户拦截器 |
| 公共安全表 | `sys_user`、`auth_*` | 用户主键、令牌哈希和会话版本 | 永久忽略租户拦截器 |
| 审计与通知 | `audit_log`、`tenant_notification` | 审计可为空租户，通知显式租户 | 本轮不加入灰度 |

## 首批灰度表

1. `crm_customer`
2. `crm_lead`
3. `crm_ticket`

选择理由：三张表均有稳定非空 `tenant_id`，属于可直接导致客户资料越权的高风险主对象，并已有较完整的服务层租户与数据范围回归。

## 上下文来源与受控绕过

| 路径 | 上下文来源 | 规则 |
| --- | --- | --- |
| `/api/tenant/**` | JWT 中已校验的 `LoginUser.tenantId` | 请求过滤器写入租户 SQL 上下文 |
| `/api/platform/**` | 平台 JWT 身份 | 固定原因 `platform-request` 显式绕过，保留平台跨租户聚合 |
| `/open-api/crm/**` | API Key 记录的 `tenant_id` | API Key 鉴权后按该租户建立作用域 |
| `/api/public/leads/**` | 启用公开表单记录的 `tenant_id` | 表单校验后按该租户建立作用域 |
| 演示种子 | 固定演示租户初始化任务 | 使用 `demo-seed` 显式绕过 |
| 订阅到期调度 | 平台级跨租户批处理 | 使用 `subscription-expiry-scheduler` 显式绕过 |

订单过期和密码重置令牌清理由平台/公共表完成，不访问首批租户表；若后续扩展到灰度表，必须先通过 `TenantSqlScopeExecutor` 建立租户或带原因绕过作用域。

## 高风险直接按 ID 路径

- `TenantBulkOperationService`：客户和线索先 `selectById` 再 `updateById`，存在漏租户条件时的框架前风险，本轮改为租户加对象 ID 条件查询和更新。
- `TenantCustomerHierarchyService`：加载已带租户条件，但更新仍使用 `updateById`，本轮改为租户条件更新。
- `TenantReportViewService`、导入任务、成员治理等路径已有服务层归属校验，但仍列入 R6 后续扩展清单。
- 平台 `Platform*Service` 和认证安全服务中的按主键访问属于平台或公共表能力，不应机械替换为租户条件。

## 灰度约束

- 无租户上下文且未显式绕过时，访问首批灰度表必须失败，禁止静默全局跳过。
- 拦截器只负责跨租户隔离，不替代 owner、部门、共享权限等同租户对象级授权。
- 平台绕过必须有非空原因，业务日志和审计不得记录客户明细、凭据或 SQL 参数。
- 服务任务绕过由 `TenantSqlScopeExecutor` 记录原因；平台请求使用固定 `platform-request`，具体跨租户操作继续由既有平台服务审计记录操作者和业务动作。
- 异步和调度任务不得继承请求线程残留状态，必须自行建立租户或绕过作用域。
