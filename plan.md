# 当前任务执行单

## 状态

- 来源：`outline.md`、`procedure.md`。
- 当前阶段：P0.3 商机管道与销售预测。
- 执行规则：本文件仅保留下一轮待领取任务，已完成记录统一维护在 `procedure.md`。
- 下一步待领取：P0.3.7 完成商机看板、阶段、预测和权限验证。
- 当前目标：补齐商机看板、阶段推进、预测提交和预测口径的数据范围回归验证，确保普通成员不能查看团队全量预测，主管和管理员按服务端数据范围查看。
- 暂缓范围：真实收款、外部审批、外部 BI、生产部署。
- 明确忽略：不得修改 `application.yml` 中默认激活 `dev` 的配置。

## 后续待领取步骤

范围：

- 盘点商机看板、批量阶段推进、关闭无效、输赢单复盘、收入预测、forecast commit、销售工作台、老板看板和报表中心现有测试覆盖。
- 补齐普通成员、部门主管、租户管理员/owner 在商机看板、阶段变更、预测提交、收入预测和看板/报表预测字段上的服务端数据范围验证。
- 验证普通成员伪造 `ownerUserId`、`scopeType`、`departmentId`、`pipelineCode` 或前端预测金额字段时，后端仍按登录态和服务端阶段赢率收敛。
- 验证主管只看本人及可读部门成员，管理员/owner 可看全租户；预测提交快照与老板看板/报表中心不能因字段改动扩大数据范围。
- 本步骤只补验证和必要的小修，不新增真实收款、外部审批、外部 BI 或生产部署。
- 本步骤完成后，只在 `procedure.md` 勾选 P0.3.7 并保留一行高信号摘要；再将 `plan.md` 更新为 P0.4.1。

验证：

- 后端权限与预测窄范围测试：覆盖 `TenantOpportunityBoardServiceTest`、阶段推进/关闭相关测试、`TenantRevenueForecastServiceTest`、`TenantOpportunityForecastCommitServiceTest`、`TenantBossDashboardQueryServiceTest`、`TenantReportCenterServiceTest` 和必要控制器测试。
- 如发现范围或口径缺口，先写失败测试再做最小修复。
- SQL 结构测试如未改结构可不新增补丁脚本；如触碰 SQL，运行 `DatabaseSchemaTest`。
- 后端模块测试：`mvn -f pom.xml -pl backend/saas-admin-api test`
- 前端如只消费既有字段可不新增页面测试；若字段名或展示变更，运行对应 `web-admin/tests/*.test.js`。
- 前端测试：`cd web-admin && npm run test`
- 前端构建：`cd web-admin && npm run build`
- `git diff --check`
- 确认未修改 `backend/saas-admin-api/src/main/resources/application.yml` 中默认激活 `dev` 的配置。
