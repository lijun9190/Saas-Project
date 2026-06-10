# 当前安全整改执行单

## 状态

- 来源：`review.md`、`modify-procedure.md`。
- 当前阶段：R6 租户隔离纵深防御。
- 执行规则：本文件仅保留下一轮待领取任务，已完成记录统一维护在 `modify-procedure.md`。
- 下一步待领取：R6.1 建立租户表与 Mapper 清单。
- 当前目标：盘点租户表、平台表、公共表、跨租户运营查询和定时任务，明确当前租户条件来源与风险。
- 暂缓范围：租户拦截器灰度设计、分模块启用、直接按 ID 访问收敛和真实 MySQL 隔离回归分别在 R6.2-R6.5 推进。
- 明确忽略：不得修改 `application.yml` 中默认激活 `dev` 的配置。

## 后续待领取步骤

范围：

- 盘点所有业务表和 Mapper，区分租户表、平台表、公共表以及需要跨租户运行的运营查询和定时任务。
- 标记各租户路径当前依赖的租户条件来源，包括认证上下文、服务参数、查询条件、数据库约束和受控平台绕过。
- 识别高风险 `selectById`、`updateById`、`deleteById`、批量更新和异步任务路径，形成可追踪清单。
- 明确平台跨租户能力、公共字典和系统任务不能直接套用租户拦截器的原因及后续灰度边界。
- 本步骤完成后，只在 `modify-procedure.md` 勾选 R6.1 并保留一行高信号摘要；再将 `modify-plan.md` 更新为 R6.2。

建议文件：

- `backend/saas-admin-api/src/main/java/com/aicode/saas/module/`
- `backend/saas-admin-api/src/main/java/com/aicode/saas/service/`
- `backend/saas-admin-api/src/main/java/com/aicode/saas/config/MybatisPlusConfig.java`
- `backend/saas-admin-api/src/test/java/com/aicode/saas/MybatisPlusConfigTest.java`
- `docs/`

验证：

- 使用 `rg` 盘点 `@TableName`、Mapper、`selectById`、`updateById`、`deleteById` 和定时任务。
- 核对平台跨租户查询、公共表和异步任务的上下文来源，避免清单遗漏受控绕过。
- 后端全量测试：`mvn -f pom.xml -pl backend/saas-admin-api test`
- `git diff --check`
- 确认未修改 `backend/saas-admin-api/src/main/resources/application.yml` 中默认激活 `dev` 的配置。
