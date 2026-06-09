# 当前任务执行单

## 状态

- 来源：`outline.md`、`procedure.md`、`docs/superpowers/specs/2026-06-09-tenant-crm-activity-model-design.md`
- 当前阶段：P0.2 统一活动与日程中枢。
- 执行规则：本文件仅保留下一轮待领取任务，已完成记录统一维护在 `procedure.md`。
- 下一步待领取：P0.2.3 建立活动查询与写入服务。
- 当前目标：新增租户活动查询与写入服务，支持按今日、逾期、本周、负责人、对象类型和状态读取活动，并提供服务端可信的活动创建入口，为后续客户、线索、商机和拜访写入同步打基础。
- 暂缓范围：前端今日行动队列、站内日历视图、活动模板、重复任务、历史数据回填、真实电话、真实邮件、真实短信、外部日历、外部 OA、外部 BI、外部工单和生产部署。
- 明确忽略：不得修改 `application.yml` 中默认激活 `dev` 的配置。

## 后续待领取步骤

范围：

- 新增 `TenantActivityService`，查询始终绑定登录态租户并按 `CrmDataScopeResolver` 收敛负责人范围。
- 支持 `today`、`overdue`、`week`、`pending`、`completed`、`closed`、`cancelled` 范围筛选，以及 `ownerUserId`、`objectType`、`objectId`、`activityType` 过滤。
- 提供手动站内活动创建能力，租户、操作者和普通成员负责人范围由后端决定，不接受前端 `tenantId`。
- 查询对象活动时先校验对象可读，再按 `crm_activity_relation` 聚合对象时间线。
- 增加后端服务测试，覆盖普通成员、部门主管和租户管理员数据范围，以及伪造负责人和跨对象读取防护。
- 本步骤完成后，只在 `procedure.md` 勾选 P0.2.3 并保留一行高信号摘要；再将 `plan.md` 更新为 P0.2.4。

验证：

- 后端活动服务测试：`mvn -f pom.xml -pl backend/saas-admin-api "-Dtest=TenantActivityServiceTest,TenantDataScopeRegressionTest" test`
- 后端模块测试：`mvn -f pom.xml -pl backend/saas-admin-api test`
- `git diff --check`
- 确认未修改 `backend/saas-admin-api/src/main/resources/application.yml` 中默认激活 `dev` 的配置。
