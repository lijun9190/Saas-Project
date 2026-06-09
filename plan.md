# 当前任务执行单

## 状态

- 来源：`outline.md`、`procedure.md`。
- 当前阶段：P0.3 商机管道与销售预测。
- 执行规则：本文件仅保留下一轮待领取任务，已完成记录统一维护在 `procedure.md`。
- 下一步待领取：P0.3.4 建立预测提交与快照模型。
- 当前目标：新增销售预测提交和快照的后端数据模型，支持负责人或主管按周期提交 forecast commit，记录提交金额、预测区间、备注、快照时间和后续修正，为后续预测提交页面与统一预测口径打基础。
- 暂缓范围：预测提交、预测快照、真实收款、外部审批、外部 BI、生产部署。
- 明确忽略：不得修改 `application.yml` 中默认激活 `dev` 的配置。

## 后续待领取步骤

范围：

- 盘点现有销售预测、经营目标、销售工作台、老板看板、报表中心和商机阶段赢率相关模型与服务，明确 forecast commit 的最小落表范围。
- 后端新增预测提交和预测快照模型、Mapper、建表 SQL 和幂等补丁脚本；所有写入必须绑定登录态租户和操作者，不接受前端提交 `tenantId`、负责人范围或快照归属扩大数据范围。
- 预测提交应记录周期类型、周期键、负责人或部门范围、管道、提交金额、最佳/保守金额、备注、提交人、提交时间和修正状态；快照应固化提交时的商机阶段、金额、赢率和预测金额摘要。
- 普通成员只能提交本人范围；部门主管按服务端部门负责人范围提交；租户管理员按服务端授权范围提交，伪造 owner、department、pipeline 或周期不能越权。
- 本步骤只建模型和后端基础服务，不做前端预测提交页面、外部 BI、真实收款或生产部署。
- 本步骤完成后，只在 `procedure.md` 勾选 P0.3.4 并保留一行高信号摘要；再将 `plan.md` 更新为 P0.3.5。

验证：

- 后端预测提交、快照模型和服务窄范围测试：按新增或受影响测试类运行 Maven `-Dtest=...`。
- 后端安全接口或服务回归：覆盖普通成员、部门主管、租户管理员的 forecast commit 数据范围和伪造字段防护。
- SQL 结构测试：`mvn -f pom.xml -pl backend/saas-admin-api "-Dtest=DatabaseSchemaTest" test`
- 前端本步骤如未改页面，可不新增前端行为测试；若新增 API wrapper 或占位入口，运行对应 `web-admin/tests/*.test.js`。
- 后端模块测试：`mvn -f pom.xml -pl backend/saas-admin-api test`
- 必要时运行前端构建或 lint。
- `git diff --check`
- 确认未修改 `backend/saas-admin-api/src/main/resources/application.yml` 中默认激活 `dev` 的配置。
