# 当前任务执行单

## 状态

- 来源：`outline.md`、`procedure.md`。
- 当前阶段：P0.3 商机管道与销售预测。
- 执行规则：本文件仅保留下一轮待领取任务，已完成记录统一维护在 `procedure.md`。
- 下一步待领取：P0.3.5 增加预测提交页面和接口。
- 当前目标：在 P0.3.4 的预测提交与快照模型基础上，新增租户侧 forecast commit 接口和前端预测提交页面，支持按周期、负责人、部门和管道提交预测，普通成员只能提交本人范围。
- 暂缓范围：统一预测口径重构、真实收款、外部审批、外部 BI、生产部署。
- 明确忽略：不得修改 `application.yml` 中默认激活 `dev` 的配置。

## 后续待领取步骤

范围：

- 后端新增租户预测提交接口，路径应位于租户 CRM 命名空间；接口必须从登录态获取 `tenantId`、`userId` 和角色，不接受前端提交租户编号扩大范围。
- 接口请求只允许提交周期类型、周期键、范围类型、负责人、部门、管道、提交金额、最佳/保守金额和备注；服务端继续复用 P0.3.4 的范围收敛和快照生成逻辑。
- 前端新增预测提交入口或页面，支持月/季/年周期、负责人/部门/管道筛选、承诺/最佳/保守金额、备注和提交结果展示；负责人和部门优先复用现有选择器，普通成员界面不得暗示可提交团队全量。
- 前端 API wrapper 不提交 `tenantId`，并对金额、周期和范围字段做基础表单校验；后端仍作为最终安全边界。
- 本步骤只做提交页面和接口，不做统一预测口径、真实收款、外部审批、外部 BI 或生产部署。
- 本步骤完成后，只在 `procedure.md` 勾选 P0.3.5 并保留一行高信号摘要；再将 `plan.md` 更新为 P0.3.6。

验证：

- 后端接口和服务窄范围测试：覆盖普通成员、部门主管、租户管理员提交预测，以及伪造 `tenantId`、owner、department、pipeline、周期字段时不能越权。
- SQL 结构测试：`mvn -f pom.xml -pl backend/saas-admin-api "-Dtest=DatabaseSchemaTest" test`
- 前端预测提交页面行为测试：新增或更新 `web-admin/tests/*.test.js`，覆盖 API wrapper、页面入口、表单字段和不提交租户编号。
- 后端模块测试：`mvn -f pom.xml -pl backend/saas-admin-api test`
- 前端测试：`cd web-admin && npm run test`
- 前端构建：`cd web-admin && npm run build`
- `git diff --check`
- 确认未修改 `backend/saas-admin-api/src/main/resources/application.yml` 中默认激活 `dev` 的配置。
