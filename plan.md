# 当前任务执行单

## 状态

- 来源：`outline.md`、`procedure.md`。
- 当前阶段：P1.2 区域、队列与分配规则。
- 执行规则：本文件仅保留下一轮待领取任务，已完成记录统一维护在 `procedure.md`。
- 当前状态：等待领取 P1.2.4。
- 下一步待领取：P1.2.4 增强线索分配和领取流程。
- 当前目标：将线索分配与领取从单纯手工选择负责人，增强为可进入队列、可基于候选规则自动选择负责人、受领取上限和容量约束保护，并为经理复核留下后端结构基础。
- 暂缓范围：外部审批、外部 OA、外部消息触达、生产调度、真实通知或前端配置页面。
- 明确忽略：不得修改 `application.yml` 中默认激活 `dev` 的配置；不得主动读取 `.env`、凭据、密钥、Token 或证书文件。

## 后续待领取步骤

范围：

- 在线索分配服务中接入 P1.2.3 的候选计算结果，支持自动选择可用候选负责人。
- 手动领取和自动分配需校验队列成员容量、当前负载和领取上限，超容量或超上限时拒绝并返回清晰错误。
- 为线索进入队列预留必要字段或后端参数，确保所有写入继续绑定登录态租户并写入负责人历史。
- 增加经理复核的结构化占位或状态流转基础，但本轮不接外部审批系统。
- 补充后端窄测，覆盖租户隔离、队列候选命中、超容量拒绝、领取上限拒绝、负责人历史和审计/任务不回退。

验证：

- 后端窄测：`mvn -f pom.xml -pl backend/saas-admin-api "-Dtest=TenantLeadAssignmentServiceTest,TenantAssignmentRuleServiceTest" test`
- 如涉及 SQL 或模型结构变化，同步运行：`mvn -f pom.xml -pl backend/saas-admin-api "-Dtest=DatabaseSchemaTest" test`
- 差异检查：`git diff --check`
- 配置检查：确认未修改 `backend/saas-admin-api/src/main/resources/application.yml` 中默认激活 `dev` 的配置。
