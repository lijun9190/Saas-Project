# 当前 Review 整改执行单

## 状态

- 来源：`review/review.md`、`modify-procedure.md`。
- 当前阶段：M6 低优先级维护。
- 执行规则：本文件仅保留下一轮待领取任务，已完成记录统一维护在 `modify-procedure.md`。
- 下一步待领取：M6.1 清理订单查询构造参数。
- 当前目标：移除平台订单查询服务未使用的 `tenantMapperProvider`，保持展示名称解析、平台跨租户查询和现有构造器测试语义稳定。
- 暂缓范围：M6.2-M6.7、产品 P2.3 迭代、生产部署执行和外部基础设施接入。
- 明确忽略：CommonJS/ESM 统一只记录迁移任务；不得修改 `application.yml` 默认激活的 `dev` 配置。

## 下一步待领取步骤

范围：

- 定位平台订单查询服务中未使用的 `tenantMapperProvider` 字段、构造参数和调用方。
- 确认租户名称继续由 `ConsoleDisplayNameResolver` 负责，不能重复引入 Mapper 查询。
- 调整 Spring 构造器、兼容构造器及对应单元测试。
- 保持订单列表、详情、导出、退款记录和审计行为不变。
- 完成后将 `modify-procedure.md` 中 M6.1 更新为一行完成摘要，并将本文件推进到 M6.2。

实现约束：

- 新增或修改的方法和关键逻辑必须保留简洁中文注释。
- 不顺带重构其他平台查询服务或改变订单授权边界。
- 不修改产品迭代 `procedure.md`、`plan.md`。

建议文件：

- `backend/saas-admin-api/src/main/java/com/aicode/saas/service/PlatformOrderQueryService.java`
- `backend/saas-admin-api/src/test/java/com/aicode/saas/PlatformOrderQueryServiceTest.java`
- 相关 Spring 装配和控制器测试。

验证：

- 运行平台订单查询、控制器和展示名称解析窄测。
- `git diff --check`
- 确认未修改 `backend/saas-admin-api/src/main/resources/application.yml`。
- 确认差异中不包含密码、密钥、Token、证书或其他敏感信息。
