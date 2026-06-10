# 当前安全整改执行单

## 状态

- 来源：`review.md`、`modify-procedure.md`。
- 当前阶段：R7 浏览器会话与 CSP 加固。
- 执行规则：本文件仅保留下一轮待领取任务，已完成记录统一维护在 `modify-procedure.md`。
- 下一步待领取：R7.2 审计前端 XSS 与依赖入口。
- 当前目标：持续禁止不可信 `v-html`、动态脚本和未审查第三方资源，补充依赖与页面行为测试。
- 暂缓范围：HttpOnly Cookie 会话设计、认证存储迁移和会话安全回归分别在 R7.3-R7.5 推进。
- 明确忽略：不得修改 `application.yml` 中默认激活 `dev` 的配置。

## 后续待领取步骤

范围：

- 扫描 `web-admin/src`、`web-admin/public` 和构建配置中是否存在不可信 `v-html`、动态脚本注入、远程脚本样式、内联 HTML 拼接等 XSS 高风险入口。
- 核对第三方依赖来源、锁文件和既有前端测试，明确 Vue 2、Element UI、axios 等依赖的审计入口和升级边界。
- 对发现的风险入口做最小修复或明确受控原因，不能依赖“页面不可见”作为安全边界。
- 补充可自动验证的前端安全检查或页面行为测试，覆盖 XSS 高风险模式和依赖审计入口。
- 本步骤完成后，只在 `modify-procedure.md` 勾选 R7.2 并保留一行高信号摘要；再将 `modify-plan.md` 更新为 R7.3。

建议文件：

- `web-admin/`
- `web-admin/src/`
- `web-admin/tests/`
- `docs/`

验证：

- 运行前端产品行为测试和生产构建。
- 运行新增前端安全检查。
- `git diff --check`
- 确认未修改 `backend/saas-admin-api/src/main/resources/application.yml` 中默认激活 `dev` 的配置。
