# 当前任务执行单

## 状态

- 来源：`review-codex.md`
- 当前阶段：评审问题修复目标三。
- 当前领取步骤：`procedure.md` 目标三 3.1「TenantConsoleController 路由分组盘点」。
- 暂缓范围：Redis 缓存、真实支付、外部审批、外部 IM、邮件、电话、短信、日历、外部 HR 系统、外部组织架构同步、生产部署。

## 本轮目标

按客户、线索、商机、审批、附件、报表、配置等领域梳理 `TenantConsoleController` 的接口分布和测试覆盖，明确第一批可迁移接口清单，并保证后续拆分不改变路由路径和响应结构。

## 建议执行

1. 阅读 `backend/saas-admin-api/src/main/java/com/aicode/saas/api/TenantConsoleController.java` 的路由注解和私有编排方法。
2. 检索租户控制台相关测试和 `web-admin/src/api/tenant.js` 调用，整理接口覆盖现状。
3. 形成第一批可迁移接口清单，优先选择客户与协作相关接口，为 3.2 做最小迁移边界。
4. 完成后更新 `procedure.md` 中 3.1 为 `[x]`，并将 `plan.md` 更新为 3.2。
