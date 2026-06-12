# 当前 Review 整改执行单

## 状态

- 来源：2026-06-13 Codex 与 Claude 最终复核共识、`modify-procedure.md`。
- 已完成范围：M1-M11，包含平台权限、外部入口、生产门禁、租户隔离、并发维护、匿名入口、真实模式、默认门禁、移动草稿和集中限流。
- 当前阶段：M12 租户控制器渐进拆分。
- 当前判定：`No-Go`，`TenantConsoleController` 仍集中承载大量领域端点和可选依赖，装配与维护边界尚未完成收敛。
- 下一步待领取：连续执行 M12.1 至 M12.5，完成并验证后统一提交一次代码。
- 独立边界：产品迭代继续由 `procedure.md` 和 `plan.md` 管理；真实数据库、恢复、迁移和并发演练在 M13 统一执行。

## 下一轮范围

- 盘点 `TenantConsoleController` 的领域路由、权限、数据范围、权益校验和依赖。
- 优先收敛生产必需的可选依赖，建立启动时可验证的构造注入边界。
- 按领域小批迁移端点，保持现有路径、参数、状态码和响应结构兼容。
- 复用统一租户状态、权限和数据范围守卫，避免拆分后复制不同校验组合。
- 每批执行控制器契约、权限矩阵和关键业务回归，不一次性重写全部控制器。

## 建议文件

- `backend/saas-admin-api/src/main/java/com/aicode/saas/api/TenantConsoleController.java`
- `backend/saas-admin-api/src/main/java/com/aicode/saas/api/Tenant*Controller.java`
- `backend/saas-admin-api/src/main/java/com/aicode/saas/security/Tenant*Guard.java`
- `backend/saas-admin-api/src/test/java/com/aicode/saas/SaasApiSecurityTest.java`
- `backend/saas-admin-api/src/test/java/com/aicode/saas/Tenant*ControllerTest.java`

## 验证命令

- `mvn -f pom.xml -pl backend/saas-admin-api "-Dtest=<本批控制器与服务测试>" test`
- `mvn -f pom.xml -pl backend/saas-admin-api test`
- `git diff --check`

## 安全门禁

- 不允许通过一次性重写拆分 6600 余行控制器。
- 不允许改变既有 API 路径、权限、状态码和响应契约。
- 生产必需依赖不得因拆分继续静默缺失，确属可选能力必须保留明确失败或降级边界。
- 不读取或输出真实凭据，不修改 `application.yml` 默认激活的 `dev` profile。
- 提交前检查 `git status`，提交信息必须使用中文。
