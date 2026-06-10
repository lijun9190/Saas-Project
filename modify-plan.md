# 当前安全整改执行单

## 状态

- 来源：`review.md`、`modify-procedure.md`。
- 当前阶段：R7 浏览器会话与 CSP 加固。
- 执行规则：本文件仅保留下一轮待领取任务，已完成记录统一维护在 `modify-procedure.md`。
- 下一步待领取：R7.3 设计 HttpOnly Cookie 会话方案。
- 当前目标：明确 Secure、SameSite、跨域、CSRF Token、刷新、退出、会话版本和多端失效策略，为后续认证存储迁移提供可执行方案。
- 暂缓范围：认证存储迁移和会话安全回归分别在 R7.4-R7.5 推进。
- 明确忽略：不得修改 `application.yml` 中默认激活 `dev` 的配置。

## 后续待领取步骤

范围：

- 盘点当前 Bearer Token 登录、刷新、退出、密码变更、成员停用和角色变更后的会话失效链路。
- 设计 HttpOnly Cookie 会话方案，明确 access/refresh Cookie、Secure、SameSite、Domain、Path、Max-Age 和跨域部署要求。
- 设计 CSRF Token 获取、提交、校验、轮换和退出清理策略，覆盖同源、跨域和本地开发场景。
- 设计会话版本、多端失效、密码变更、成员停用、角色变更后的强制失效策略。
- 本步骤完成后，只在 `modify-procedure.md` 勾选 R7.3 并保留一行高信号摘要；再将 `modify-plan.md` 更新为 R7.4。

建议文件：

- `web-admin/`
- `backend/saas-admin-api/src/main/java/com/aicode/saas/security/`
- `backend/saas-admin-api/src/main/java/com/aicode/saas/api/AuthController.java`
- `web-admin/src/api/`
- `web-admin/src/store/`
- `docs/`

验证：

- 运行会话方案文档检查或相关安全测试。
- 如涉及代码探针，运行相关后端安全测试和前端认证测试。
- `git diff --check`
- 确认未修改 `backend/saas-admin-api/src/main/resources/application.yml` 中默认激活 `dev` 的配置。
