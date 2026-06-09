# 当前任务执行单

## 状态

- 来源：`outline.md`、`procedure.md`。
- 当前阶段：P0.4 导入执行与回滚闭环。
- 执行规则：本文件仅保留下一轮待领取任务，已完成记录统一维护在 `procedure.md`。
- 下一步待领取：P0.4.2 增加正式导入执行入口。
- 当前目标：在 P0.4.1 导入状态机基础上，新增正式导入执行入口，按模板白名单将预检通过的客户、联系人、线索、商机、合同、工单、拜访和跟进记录写入业务表；预检失败或状态不合法不得写业务表。
- 暂缓范围：真实收款、外部审批、外部 BI、生产部署。
- 明确忽略：不得修改 `application.yml` 中默认激活 `dev` 的配置。

## 后续待领取步骤

范围：

- 盘点现有导入预检结果、字段映射模板、客户/联系人/线索/商机/合同/工单/拜访/跟进记录服务或 Mapper 写入入口。
- 设计正式导入请求入口和状态前置条件，只允许 `preview_passed` 或明确可执行状态进入导入执行。
- 为每类对象建立字段白名单、必填校验、租户绑定、负责人/关联对象校验和失败行汇总。
- 正式导入需复用 P0.4.1 状态机，执行中、成功、部分成功和失败状态由后端统一写入任务与批次。
- 导入结果摘要需记录创建/跳过/失败计数和可供后续回滚预览读取的新建记录标识。
- 本步骤不实现批次详情页面、受控回滚审批、可视化字段映射或数据质量治理入口。
- 本步骤完成后，只在 `procedure.md` 勾选 P0.4.2 并保留一行高信号摘要；再将 `plan.md` 更新为 P0.4.3。

验证：

- 先补正式导入执行入口失败测试，覆盖预检失败不得写业务表、状态机非法流转拒绝、字段白名单和租户隔离。
- 后端窄范围测试覆盖导入任务、正式导入执行、相关 CRM 对象写入和必要控制器测试。
- 如触碰 SQL，运行 `mvn -f pom.xml -pl backend/saas-admin-api "-Dtest=DatabaseSchemaTest" test`。
- 后端模块测试：`mvn -f pom.xml -pl backend/saas-admin-api test`
- 前端若新增执行按钮或状态展示，运行 `node web-admin/tests/tenantImportCenter.test.js && node web-admin/tests/tenantImportGovernance.test.js`。
- 前端测试：`cd web-admin && npm run test`
- 前端构建：`cd web-admin && npm run build`
- `git diff --check`
- 确认未修改 `backend/saas-admin-api/src/main/resources/application.yml` 中默认激活 `dev` 的配置。
