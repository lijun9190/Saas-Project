# 当前安全整改执行单

## 状态

- 来源：`review.md`、`modify-procedure.md`。
- 当前阶段：R7 浏览器会话与 CSP 加固。
- 执行规则：本文件仅保留下一轮待领取任务，已完成记录统一维护在 `modify-procedure.md`。
- 下一步待领取：R7.1 明确前端静态资源安全头。
- 当前目标：确认 Vue 页面和静态资源的真实承载层，在页面响应上落地 CSP、点击劫持、MIME 嗅探和 Referrer Policy。
- 暂缓范围：前端 XSS 与依赖审计、HttpOnly Cookie 会话设计、认证存储迁移和会话安全回归分别在 R7.2-R7.5 推进。
- 明确忽略：不得修改 `application.yml` 中默认激活 `dev` 的配置。

## 后续待领取步骤

范围：

- 盘点开发、测试和生产环境中 Vue 页面及静态资源由 Nginx、网关、Spring Boot 或其他服务承载的真实路径。
- 将 CSP、`X-Frame-Options` 或 `frame-ancestors`、`X-Content-Type-Options` 和必要的 `Referrer-Policy` 配置在实际 HTML/静态资源响应层。
- 核对当前前端脚本、样式、图片、字体、接口和开发热更新来源，形成开发与生产分离的最小 CSP。
- 补充可自动验证页面响应安全头的测试或配置检查，不能只验证后端 JSON API 响应。
- 本步骤完成后，只在 `modify-procedure.md` 勾选 R7.1 并保留一行高信号摘要；再将 `modify-plan.md` 更新为 R7.2。

建议文件：

- `web-admin/`
- `backend/saas-admin-api/src/main/java/com/aicode/saas/security/SecurityConfig.java`
- 部署或反向代理配置
- `docs/`

验证：

- 检查实际页面响应和静态资源响应的安全头。
- 运行前端产品行为测试和生产构建。
- 运行相关后端安全测试。
- `git diff --check`
- 确认未修改 `backend/saas-admin-api/src/main/resources/application.yml` 中默认激活 `dev` 的配置。
