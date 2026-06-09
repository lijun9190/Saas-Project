# 当前任务执行单

## 状态

- 来源：`outline.md`、`procedure.md`。
- 当前阶段：P0.4 导入执行与回滚闭环。
- 执行规则：本文件仅保留下一轮待领取任务，已完成记录统一维护在 `procedure.md`。
- 下一步待领取：P0.4.3 增加导入批次详情和影响范围。
- 当前目标：在 P0.4.2 正式导入执行入口基础上，新增导入批次详情与影响范围展示，清晰呈现创建、更新、跳过、失败、引用对象、错误摘要和操作者。
- 暂缓范围：真实收款、外部审批、外部 BI、生产部署。
- 明确忽略：不得修改 `application.yml` 中默认激活 `dev` 的配置。

## 后续待领取步骤

范围：

- 盘点 `crm_import_job`、`crm_import_batch`、正式导入 `summary/objectResults/createdRecords` 和错误报告服务可复用的数据。
- 新增后端导入任务/批次详情读取入口，按登录态租户校验任务归属，返回任务状态、批次摘要、操作者、对象类型、创建记录、跳过/失败计数、行级错误和引用对象摘要。
- 前端导入中心或批次详情入口展示创建、更新、跳过、失败、引用对象、错误摘要和操作者，不新增正式回滚执行能力。
- 保持敏感信息脱敏，不展示本地路径、storageKey、凭据、堆栈或租户存储路径。
- 本步骤不实现受控回滚审批、回滚执行、可视化字段映射或数据质量治理入口。
- 本步骤完成后，只在 `procedure.md` 勾选 P0.4.3 并保留一行高信号摘要；再将 `plan.md` 更新为 P0.4.4。

验证：

- 后端窄范围测试覆盖任务详情租户隔离、状态/计数/createdRecords 解析、错误摘要脱敏和控制器权限。
- 前端若新增详情展示，运行 `node web-admin/tests/tenantImportCenter.test.js && node web-admin/tests/tenantImportGovernance.test.js`。
- 后端模块测试：`mvn -f pom.xml -pl backend/saas-admin-api test`
- 前端测试：`cd web-admin && npm run test`
- 前端构建：`cd web-admin && npm run build`
- `git diff --check`
- 确认未修改 `backend/saas-admin-api/src/main/resources/application.yml` 中默认激活 `dev` 的配置。
