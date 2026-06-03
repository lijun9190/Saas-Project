# 当前任务执行单

## 状态

- 来源：`review-codex.md`
- 当前阶段：评审问题修复目标三。
- 当前领取步骤：`procedure.md` 目标三 3.2「拆分客户与协作相关 Controller」。
- 暂缓范围：Redis 缓存、真实支付、外部审批、外部 IM、邮件、电话、短信、日历、外部 HR 系统、外部组织架构同步、生产部署。

## 本轮目标

新增聚焦的租户客户 Controller，迁移客户列表/详情/协作人/归属动作相关接口，保留 `/api/tenant` 下原 URL、鉴权语义和 `ApiResponse` 响应结构。

## 建议执行

1. 基于 `docs/tenant-console-route-inventory.md` 的第一批迁移清单，确定 `TenantCustomerController` 的方法范围。
2. 先补 Controller 路由测试，覆盖客户列表、详情、协作新增/删除、转移、公海领取和删除路径。
3. 新增 `TenantCustomerController`，将对应薄入口从 `TenantConsoleController` 迁出，业务逻辑继续调用现有 `TenantCustomer*Service`、`TenantObjectSharingService`、`TenantCustomerPoolService`。
4. 运行客户相关后端测试和前端 `node web-admin/tests/tenantCustomers.test.js`，确认路径和响应结构不变。
5. 完成后更新 `procedure.md` 中 3.2 为 `[x]`，并将 `plan.md` 更新为 3.3。
