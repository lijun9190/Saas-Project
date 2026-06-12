# 当前 Review 整改执行单

## 状态

- 来源：2026-06-13 Codex 与 Claude 最终复核共识、`modify-procedure.md`。
- 已完成范围：M1 平台细粒度 RBAC、M2 停用租户外部入口、M3 生产安全门禁、M4 租户隔离扩面、M5 并发与限流、M6 低优先级维护、M7 匿名入口租户作用域修复、M8 真实模式演示回落清理。
- 当前阶段：M9 默认测试门禁补强。
- 当前判定：`No-Go`，匿名入口真实拦截链、移动草稿存储行为和关键 CRM 浏览器链路尚未全部纳入默认门禁。
- 下一步待领取：连续执行 M9.1 至 M9.5，完成并验证后统一提交一次代码。
- 独立边界：产品迭代继续由 `procedure.md` 和 `plan.md` 管理；真实数据库、恢复、迁移和并发演练在 M13 统一执行。

## 本轮范围

- 建立不依赖人工长期维护数据库的 MyBatis 租户拦截器默认测试方案。
- 将匿名 bootstrap 和真实模式空结果回归纳入默认后端门禁，关键链路不得只靠 Mock Mapper。
- 为移动草稿补充可执行存储行为测试，覆盖身份切换、退出清理、TTL、容量和损坏数据恢复。
- 增加关键 CRM 浏览器或组件挂载测试，覆盖真实路由生命周期、Cookie 会话和草稿恢复交互。
- 更新 CI 门禁与测试说明，区分默认测试和需用户确认的真实 MySQL 隔离演练。

## 建议文件

- `backend/saas-admin-api/src/test/java/com/aicode/saas/AnonymousEntryTenantInterceptorIntegrationTest.java`
- `backend/saas-admin-api/src/test/java/com/aicode/saas/RuntimeModeIsolationTest.java`
- `web-admin/tests/mobileDrafts.test.js`
- `web-admin/tests/`
- `.github/workflows/` 或仓库现有 CI 配置
- `docs/` 下相关测试与门禁说明

## 验证命令

- `mvn -f pom.xml -pl backend/saas-admin-api test`
- `cd web-admin && npm run test`
- `cd web-admin && npm run build`
- `node web-admin/tests/mobileDrafts.test.js`
- `git diff --check`

## 安全门禁

- 默认门禁不得依赖开发机现有数据库、真实凭据或人工预置状态。
- 真实 MySQL、恢复和迁移演练仍需用户明确确认并使用一次性隔离目标。
- 不读取或输出密码、Token、连接串、证书及其他敏感配置。
- 不修改 `application.yml` 中默认激活 `dev` 的配置。
- 提交前检查 `git status`，提交信息必须使用中文。
