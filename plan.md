# SaasConsoleQueryService 拆分优化计划

## 总体优化标准

- 生产代码逐步移除对 `SaasConsoleQueryService` 的直接依赖，控制器、定时任务和领域服务不再通过巨型门面转发业务。
- 租户后台、平台后台、CRM 业务领域、计费领域、审计/导出等共享能力保持清晰边界。
- 每个已拆分领域必须有对应单元测试或控制器协作测试，关键入口补充源码级防回退断言。
- `SaasConsoleQueryService` 最终应可删除，或降为无核心业务逻辑的极薄兼容层。
- 每轮遵循测试先行：先补能暴露遗留 fallback 的失败测试，再改生产代码，最后记录验证结果。

## 14 轮总体节奏

1. [已完成] 租户资料、租户成员、CRM 设置入口去 fallback。
2. [已完成] 租户计费入口去 fallback。
3. [已完成] 线索基础查询和分页入口去 fallback。
4. [已完成] 线索导入导出、质量摘要、重复检测、负责人负载入口去 fallback。
5. [已完成] 线索命令、跟进、分配、合并、转化入口去 fallback。
6. [已完成] 客户基础命令和客户查询入口去 fallback。
7. [已完成] 客户详情、时间线、优先客户、导入导出入口去 fallback。
8. [已完成] 客户联系人与客户备注入口去 fallback。
9. [已完成] 商机查询和命令入口去 fallback。
10. [已完成] 跟进任务命令、批量生成、销售目标、自动化日志入口去 fallback。
11. [已完成] `BillingOrderExpiryScheduler` 改为依赖专用计费/订单服务。
12. [已完成] 移除 `TenantConsoleController` 构造器和测试脚手架中的旧门面依赖。
13. [已完成] 迁移旧门面测试引用到拆分后的平台、租户和共享能力服务。
14. [已完成] 删除 `SaasConsoleQueryService`，补最终防回退测试并跑全量验证。

## 已完成轮次摘要

- 第 1 轮：已移除租户资料、成员、CRM 设置 10 个入口的旧门面 fallback；定向测试 83 tests，0 failures；验收搜索无匹配；`TenantConsoleController` 剩余 56 个 `queryService.*` fallback。
- 第 2 轮：已移除租户计费 6 个入口的旧门面 fallback，控制器直接调用 `PlatformPlanQueryService` 和 `TenantBillingService`。
- 第 3 轮：已移除线索基础查询和分页 2 个入口的旧门面 fallback，控制器直接调用 `TenantLeadService`。
- 第 4 轮：已移除线索质量、重复检测、负责人负载、导入导出 6 个入口的旧门面 fallback。
- 第 5 轮：已移除线索命令、跟进、分配、合并、转化 11 个入口的旧门面 fallback。
- 第 6 轮：已移除客户基础命令和客户查询 5 个入口的旧门面 fallback。
- 第 2-6 轮连续验证：新增 5 个源码级防回退测试先 RED 后 GREEN；定向测试 118 tests，0 failures；后端全量测试 822 tests，0 failures，6 skipped；第 2-6 轮目标方法精确搜索无匹配；`TenantConsoleController` 剩余 26 个 `queryService.*` fallback。
- 第 7 轮：已移除客户详情、客户时间线、重点客户、客户导入导出 5 个入口的旧门面 fallback。
- 第 8 轮：已移除客户联系人命令/查询/导入导出和客户备注 7 个入口的旧门面 fallback。
- 第 9 轮：已移除商机查询和命令 4 个入口的旧门面 fallback。
- 第 10 轮：已移除跟进任务命令、任务生成、销售目标、自动化日志 10 个入口的旧门面 fallback。
- 第 7-10 轮连续验证：新增 4 个源码级防回退测试先 RED 后 GREEN；定向测试 119 tests，0 failures；后端全量测试 826 tests，0 failures，6 skipped；`TenantConsoleController` 中 `queryService.*` 调用已清零。
- 第 11 轮：`BillingOrderExpiryScheduler` 已改为直接依赖 `TenantBillingService`；新增调度器防回退测试先 RED 后 GREEN；定向测试 6 tests，0 failures；调度器旧门面搜索无匹配。
- 第 12 轮：`TenantConsoleController` 已移除旧门面 import、字段、构造参数和测试脚手架 mock；新增控制器依赖防回退测试先 RED 后 GREEN；控制器定向测试 85 tests，0 failures。
- 第 13 轮：真实 MySQL 跨租户审计测试改为直接使用 `PlatformTenantQueryService`、`PlatformOrderQueryService`、`PlatformOrderCommandService`；平台/租户防回退反射测试改为字符串级断言；旧门面巨型测试由已拆分服务测试承接后删除。
- 第 14 轮：已删除 `SaasConsoleQueryService` 生产源码并新增最终移除测试；最终定向测试 130 tests，0 failures，1 skipped；后端全量测试 578 tests，0 failures，6 skipped；生产代码 `SaasConsoleQueryService` 与 `queryService.*` 搜索无匹配。

## 当前轮优化事项

- 14 轮拆分优化基准已完成；当前没有未完成轮次。
- 最终验收命令：
  - `mvn -f pom.xml -pl backend/saas-admin-api test`
  - `rg -n "SaasConsoleQueryService|queryService\\." backend/saas-admin-api/src/main/java`
  - `rg -n "new SaasConsoleQueryService|import com\\.aicode\\.saas\\.service\\.SaasConsoleQueryService" backend/saas-admin-api/src/test/java`

## 下一轮优化事项

- 暂无下一轮；如继续演进，可转入清理测试命名、压缩控制器测试辅助构造器、补充架构 ADR 和启动装配级 smoke test。
