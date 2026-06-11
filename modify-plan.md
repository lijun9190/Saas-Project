# 当前 Review 整改执行单

## 状态

- 来源：`review/review.md`、`modify-procedure.md`。
- 当前阶段：M4 租户隔离扩面。
- 执行规则：本文件仅保留下一轮待领取任务，已完成记录统一维护在 `modify-procedure.md`。
- 下一步待领取：M4.1 更新租户表与访问路径清单。
- 当前目标：分类盘点租户业务表、全局表以及平台、公开入口、开放 API、调度任务的跨租户访问路径，为默认保护和显式 bypass 建立可靠边界。
- 暂缓范围：M4.2-M6、产品 P2.3 迭代、生产部署执行和外部基础设施接入。
- 明确忽略：不得修改 `application.yml` 中默认激活 `dev` 的配置；不得读取或输出凭据、密钥、Token、证书等敏感信息。

## 下一步待领取步骤

范围：

- 从数据库 schema、实体、Mapper 和 MyBatis-Plus 配置生成租户表与全局表清单。
- 盘点平台聚合、公开表单、Open CRM API、调度任务和直接按 ID 读写中的合法跨租户路径。
- 标记当前已受租户拦截器保护的表、遗漏表以及依赖 `TenantSqlScopeExecutor` 的显式上下文路径。
- 输出默认保护候选清单和最小化 bypass 清单，每个 bypass 必须注明中文业务原因。
- 本步骤只完成盘点和测试基线，不一次性开启全部租户表拦截。
- 完成后将 `modify-procedure.md` 中 M4.1 更新为一行完成摘要，并将本文件推进到 M4.2。

实现约束：

- 租户表分类以 schema 和实体字段为准，不凭表名猜测。
- 平台、系统任务和匿名入口的跨租户访问必须显式、可搜索且范围最小。
- 不修改产品迭代 `procedure.md`、`plan.md`，不提前实施 M4.2 及后续整改。

建议文件：

- `backend/saas-admin-api/src/main/resources/db/schema.sql`
- `backend/saas-admin-api/src/main/java/com/aicode/saas/config/MybatisPlusConfig.java`
- `backend/saas-admin-api/src/main/java/com/aicode/saas/common/tenant/`
- `backend/saas-admin-api/src/main/java/com/aicode/saas/module/`
- `backend/saas-admin-api/src/main/java/com/aicode/saas/service/`

验证：

- 运行 `DatabaseSchemaTest`、MyBatis-Plus 租户拦截测试及受影响路径窄测。
- `git diff --check`
- 确认未修改 `backend/saas-admin-api/src/main/resources/application.yml` 中默认激活 `dev` 的配置。
- 确认清单和差异中不包含密码、密钥、Token、证书或其他敏感信息。
