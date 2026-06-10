# 当前任务执行单

## 状态

- 来源：`outline.md`、`procedure.md`。
- 当前阶段：P1.2 区域、队列与分配规则。
- 执行规则：本文件仅保留下一轮待领取任务，已完成记录统一维护在 `procedure.md`。
- 当前状态：等待领取 P1.2.3。
- 下一步待领取：P1.2.3 建立分配规则服务。
- 当前目标：基于销售区域、线索队列和队列成员容量模型，提供站内候选负责人计算能力，为后续线索进入队列、自动分配、手动领取和审计解释提供后端规则基础。
- 暂缓范围：真实自动分配执行、客户公海回收执行、外部审批、外部 OA、外部消息触达、生产调度或真实通知。
- 明确忽略：不得修改 `application.yml` 中默认激活 `dev` 的配置；不得主动读取 `.env`、凭据、密钥、Token 或证书文件。

## 后续待领取步骤

范围：

- 新增分配规则服务，支持按租户、区域、队列和成员启停状态筛选候选负责人。
- 候选计算需考虑成员容量、当前负载、轮询权重、队列优先级和对象适用范围。
- 预留来源、行业、客户等级和线索状态等条件入口，但本轮不执行真实自动分配。
- 输出可解释的候选结果，包含队列、区域、成员容量、当前负载、优先级和排除原因等必要字段。
- 补充必要 DTO/service 测试，验证租户隔离、停用区域/队列/成员过滤、超容量过滤和排序逻辑。

验证：

- 后端窄测：`mvn -f pom.xml -pl backend/saas-admin-api "-Dtest=TenantAssignmentRuleServiceTest" test`
- 如涉及 SQL 或模型结构变化，同步运行：`mvn -f pom.xml -pl backend/saas-admin-api "-Dtest=DatabaseSchemaTest" test`
- 差异检查：`git diff --check`
- 配置检查：确认未修改 `backend/saas-admin-api/src/main/resources/application.yml` 中默认激活 `dev` 的配置。
