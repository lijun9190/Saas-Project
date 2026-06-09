# 当前任务执行单

## 状态

- 来源：`outline.md`、`procedure.md`。
- 当前阶段：P0.4 导入执行与回滚闭环。
- 执行规则：本文件仅保留下一轮待领取任务，已完成记录统一维护在 `procedure.md`。
- 下一步待领取：P0.4.1 完善导入批次模型和状态机。
- 当前目标：在既有预检能力基础上明确导入批次正式导入、部分成功、失败、重试、回滚预览、已回滚和不可回滚状态，为后续正式导入和受控回滚提供稳定状态流转。
- 暂缓范围：真实收款、外部审批、外部 BI、生产部署。
- 明确忽略：不得修改 `application.yml` 中默认激活 `dev` 的配置。

## 后续待领取步骤

范围：

- 盘点导入中心、导入治理、导入模板、客户/线索/商机/合同/工单/拜访/跟进导入服务和现有导入批次模型的状态字段。
- 明确定义导入批次状态枚举、允许流转、状态展示文案和失败/部分成功/重试/回滚预览/已回滚/不可回滚的判定条件。
- 若现有表结构缺少必要状态或时间字段，补齐 `schema.sql` 与受控补丁脚本；如无需结构变更，保持 SQL 不动。
- 更新后端模型、服务和必要前端枚举/展示，使状态流转由后端可信逻辑控制，不接受前端直接扩大状态。
- 本步骤只建立状态机和验证，不实现正式导入写业务表、真实回滚执行或外部审批。
- 本步骤完成后，只在 `procedure.md` 勾选 P0.4.1 并保留一行高信号摘要；再将 `plan.md` 更新为 P0.4.2。

验证：

- 先补导入批次状态机失败测试，再做最小实现。
- 后端窄范围测试覆盖导入批次/导入中心/导入治理相关服务和必要控制器测试。
- 如触碰 SQL，运行 `mvn -f pom.xml -pl backend/saas-admin-api "-Dtest=DatabaseSchemaTest" test`。
- 后端模块测试：`mvn -f pom.xml -pl backend/saas-admin-api test`
- 前端若状态展示或枚举变更，运行 `node web-admin/tests/tenantImportCenter.test.js && node web-admin/tests/tenantImportGovernance.test.js`。
- 前端测试：`cd web-admin && npm run test`
- 前端构建：`cd web-admin && npm run build`
- `git diff --check`
- 确认未修改 `backend/saas-admin-api/src/main/resources/application.yml` 中默认激活 `dev` 的配置。
