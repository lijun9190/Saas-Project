# 第三轮内测后端验证记录

验证时间：2026-05-21

验证范围：后端常用测试、真实 MySQL 显式验证可执行性、后端内测剩余风险。

## 读取依据

- 已阅读 `AGENTS.md`。
- 已阅读 `plan.md`，仅作为当前项目事实来源，本次未修改。
- 已阅读 `docs/internal-beta-checklist.md`，本记录聚焦后端验证项。

## 后端常用测试

执行命令：

```powershell
mvn -f backend\pom.xml -pl saas-admin-api test
```

执行结果：通过。

摘要：

- Maven 构建结果：`BUILD SUCCESS`。
- 测试统计：345 个测试，0 失败，0 错误，5 个跳过。
- 跳过项：5 个 `RealMysql*IntegrationTest` 真实 MySQL 集成测试因默认未显式启用而跳过。
- 编译与测试过程中存在既有警告，包括 Java 8 编译目标过时、部分 API 过时、未检查操作和平台编码提示；本轮未发现导致测试失败的问题。

## 真实 MySQL 显式验证状态

状态：未执行。

未执行原因：

- 真实 MySQL 集成测试需要显式 JVM 参数：`saas.mysql.integration.enabled=true`、`saas.mysql.integration.url`、`saas.mysql.integration.user`，以及可选的 `saas.mysql.integration.password`。
- 仓库内仅提供了脱敏示例命令和参数名，未提供可直接使用的非敏感默认测试库连接参数。
- 按内测检查清单，真实 MySQL 测试库名称必须包含 `test` 或 `integration`，且不得连接默认业务库 `saas_project`。
- 本次未读取 `.env`、`credentials`、`secrets` 等敏感配置文件，也未从外部猜测或复用数据库凭据。

可在测试库参数就绪后执行的示例形式：

```powershell
mvn -f backend\pom.xml -pl saas-admin-api -Dtest=RealMysqlTenantIsolationIntegrationTest -Dsaas.mysql.integration.enabled=true "-Dsaas.mysql.integration.url=jdbc:mysql://127.0.0.1:13306/saas_project_integration_test?createDatabaseIfNotExist=true&useUnicode=true&characterEncoding=utf8&serverTimezone=Asia/Shanghai" -Dsaas.mysql.integration.user=测试账号 -Dsaas.mysql.integration.password=*** test
```

## 后端剩余风险

- 真实 MySQL 集成测试本轮未连接测试库显式执行，成员隔离、CRM 导入导出隔离、支付回调幂等、平台跨租户读取审计等真实库边界仍需在固定测试库或 CI 中常态化验证。
- 当前仍未完成真实第三方支付、退款、渠道验签、邮件验证码、JWT 强制失效、全局租户隔离拦截和统一跨租户审计。
- 平台跨租户读取审计仍未完全统一，内测期间应限制平台账号范围并重点抽查高风险读取入口。
- CRM 数据权限已覆盖最小负责人范围，但部门、角色范围和更复杂协作场景仍需后续补齐。
- 订阅到期自动降级已具备调度与观测基础，但升级降级、续费恢复和降级后运营通知仍需继续补齐。

## 服务状态

- 本轮未启动后端服务。
- 本轮未启动前端服务。
- 本轮未执行前端构建；本 agent 任务范围限定为后端验证。
