# 当前安全整改执行单

## 状态

- 来源：`review.md`、`modify-procedure.md`。
- 当前阶段：R5 开放 API 权限与限流整改。
- 执行规则：本文件仅保留下一轮待领取任务，已完成记录统一维护在 `modify-procedure.md`。
- 下一步待领取：R5.1 结构化 API Key scope。
- 当前目标：创建和更新 API Key 时按受控白名单解析 scope，规范化保存并拒绝未知权限和非法通配符。
- 暂缓范围：精确鉴权、历史数据迁移、时间窗口限流和完整开放 API 回归分别在 R5.2-R5.5 推进。
- 明确忽略：不得修改 `application.yml` 中默认激活 `dev` 的配置。

## 后续待领取步骤

范围：

- 盘点 API Key 创建、更新、查询和开放 API 鉴权中的 scope 输入、存储和解析路径。
- 建立受控 scope 白名单和规范化解析器，拒绝未知 scope、空白项、相似字符串和非法 `*` 通配符。
- 使用规范化 JSON 数组或关系表保存 scope，接口返回保持最小必要字段且不暴露 Key 明文。
- 为合法最小权限、未知 scope、非法通配符和规范化去重补充失败测试与成功测试。
- 本步骤完成后，只在 `modify-procedure.md` 勾选 R5.1 并保留一行高信号摘要；再将 `modify-plan.md` 更新为 R5.2。

建议文件：

- `backend/saas-admin-api/src/main/java/com/aicode/saas/service/TenantApiKeyService.java`
- `backend/saas-admin-api/src/main/java/com/aicode/saas/service/OpenCrmApiAuthService.java`
- `backend/saas-admin-api/src/test/java/com/aicode/saas/TenantApiKeyServiceTest.java`
- `backend/saas-admin-api/src/test/java/com/aicode/saas/OpenCrmApiSecurityTest.java`

验证：

- 先为未知 scope、非法通配符和规范化保存补充失败测试。
- 开放 API 窄范围测试：`mvn -f pom.xml -pl backend/saas-admin-api "-Dtest=OpenCrmApiSecurityTest,OpenCrmApiControllerTest,TenantApiKeyServiceTest" test`
- 后端全量测试：`mvn -f pom.xml -pl backend/saas-admin-api test`
- 前端产品行为测试：`cd web-admin && npm run test`
- `git diff --check`
- 确认未修改 `backend/saas-admin-api/src/main/resources/application.yml` 中默认激活 `dev` 的配置。
