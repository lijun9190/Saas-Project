# 当前任务执行单

## 状态

- 来源：`outline.md`、`procedure.md`。
- 当前阶段：P0 收尾验证。
- 执行规则：本文件仅保留下一轮待领取任务，已完成记录统一维护在 `procedure.md`。
- 下一步待领取：P0 全量验证与 `outline.md` 状态同步。
- 当前目标：确认 P0.1 至 P0.5 已完成能力通过后端、前端和构建验证，并将 `outline.md` 同步为实际完成状态、剩余缺口和下一阶段迭代方向。
- 暂缓范围：真实收款、发票、税务、外部审批、外部 BI、生产部署。
- 明确忽略：不得修改 `application.yml` 中默认激活 `dev` 的配置。

## 后续待领取步骤

范围：

- 运行 P0 收费型准商业交付放行所需验证。
- 检查 `git diff --check` 和 `application.yml` 默认 dev 配置未被改动。
- 更新 `outline.md`，同步 P0 实际完成状态、剩余缺口和下一阶段迭代方向。
- 验证通过后按连续执行规范统一提交一次代码，提交信息必须使用中文。

验证：

- 后端模块测试：`mvn -f pom.xml -pl backend/saas-admin-api test`
- 前端测试：`cd web-admin && npm run test`
- 前端构建：`cd web-admin && npm run build`
- `git diff --check`
- 确认未修改 `backend/saas-admin-api/src/main/resources/application.yml` 中默认激活 `dev` 的配置。
