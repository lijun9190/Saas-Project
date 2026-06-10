# 当前任务执行单

## 状态

- 来源：`outline.md`、`procedure.md`。
- 当前阶段：P1.2 区域、队列与分配规则。
- 执行规则：本文件仅保留下一轮待领取任务，已完成记录统一维护在 `procedure.md`。
- 当前状态：等待领取 P1.2.5。
- 下一步待领取：P1.2.5 增强客户公海规则。
- 当前目标：将客户公海从简单清空/领取负责人，增强为具备回收原因、保留规则、领取限制、到期提醒、经理复核和历史负责人保护的站内受控流程。
- 暂缓范围：外部审批、外部 OA、外部消息触达、生产调度、真实通知或前端配置页面。
- 明确忽略：不得修改 `application.yml` 中默认激活 `dev` 的配置；不得主动读取 `.env`、凭据、密钥、Token 或证书文件。

## 后续待领取步骤

范围：

- 增强客户公海服务，进入公海、领取和待回收标记需记录结构化回收原因、保留规则和复核状态。
- 领取客户时校验领取限制，超限时拒绝，并保留清晰错误。
- 增加历史负责人保护：近期历史负责人在保护期内不能直接重新领取，或必须进入经理复核状态。
- 增加到期提醒或待回收标记的站内结构字段/状态基础，但本轮不接真实消息触达。
- 补充后端窄测，覆盖租户隔离、回收原因、领取限制、历史负责人保护、经理复核占位、负责人历史和审计。

验证：

- 后端窄测：`mvn -f pom.xml -pl backend/saas-admin-api "-Dtest=TenantCustomerPoolServiceTest" test`
- 如涉及 SQL 或模型结构变化，同步运行：`mvn -f pom.xml -pl backend/saas-admin-api "-Dtest=DatabaseSchemaTest" test`
- 差异检查：`git diff --check`
- 配置检查：确认未修改 `backend/saas-admin-api/src/main/resources/application.yml` 中默认激活 `dev` 的配置。
