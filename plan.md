# 当前任务执行单

## 状态

- 来源：`outline.md`、`procedure.md`。
- 当前阶段：P0.3 商机管道与销售预测。
- 执行规则：本文件仅保留下一轮待领取任务，已完成记录统一维护在 `procedure.md`。
- 下一步待领取：P0.3.6 统一预测口径。
- 当前目标：让销售工作台、老板看板、报表中心、经营目标和预测提交共用同一阶段赢率与预测金额计算服务，避免各页面各自计算开放商机预测。
- 暂缓范围：真实收款、外部审批、外部 BI、生产部署。
- 明确忽略：不得修改 `application.yml` 中默认激活 `dev` 的配置。

## 后续待领取步骤

范围：

- 盘点当前 `TenantRevenueForecastService`、`TenantSalesWorkbenchQueryService`、`TenantBossDashboardQueryService`、`TenantGoalVarianceReportService`、报表中心和 P0.3.4/P0.3.5 forecast commit 服务中的预测金额计算点。
- 后端抽取或强化统一预测金额服务，统一输入为租户、管道、阶段、金额、预计成交日期和可见范围，输出开放金额、阶段赢率、预测金额、逾期/周期归属等可复用摘要。
- 销售工作台、收入预测、目标偏差、老板看板和报表中心应优先复用统一服务；任何前端或历史字段伪造的预测金额不得成为口径来源。
- 保留 forecast commit 快照的提交时固化语义，提交页面生成快照时也应使用同一阶段赢率和预测金额计算逻辑。
- 本步骤只统一预测计算口径，不新增真实收款、外部审批、外部 BI 或生产部署。
- 本步骤完成后，只在 `procedure.md` 勾选 P0.3.6 并保留一行高信号摘要；再将 `plan.md` 更新为 P0.3.7。

验证：

- 后端预测口径窄范围测试：覆盖收入预测、销售工作台、目标偏差和 forecast commit 快照使用同一阶段赢率。
- 老板看板/报表中心受影响测试：确保成员范围和专业版看板统计不被预测口径改动扩大数据范围。
- SQL 结构测试如未改结构可运行 `DatabaseSchemaTest` 作为回归；若无 SQL 变更不新增补丁脚本。
- 后端模块测试：`mvn -f pom.xml -pl backend/saas-admin-api test`
- 前端如只消费既有字段可不新增页面测试；若字段名或展示变更，运行对应 `web-admin/tests/*.test.js`。
- 前端测试：`cd web-admin && npm run test`
- 前端构建：`cd web-admin && npm run build`
- `git diff --check`
- 确认未修改 `backend/saas-admin-api/src/main/resources/application.yml` 中默认激活 `dev` 的配置。
