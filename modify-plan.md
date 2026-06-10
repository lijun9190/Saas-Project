# 当前安全整改执行单

## 状态

- 来源：`review.md`、`modify-procedure.md`。
- 当前阶段：R7 浏览器会话与 CSP 加固。
- 执行规则：本文件仅保留下一轮待领取任务，已完成记录统一维护在 `modify-procedure.md`。
- 下一步待领取：暂无 R7 剩余整改任务。
- 当前目标：R1-R7 安全整改已完成，等待后续生产环境专项验证或新的复核清单。
- 暂缓范围：生产支付渠道接入、生产域名 CORS/Cookie Secure 配置和部署环境 CSP 验证需在真实环境专项执行。
- 明确忽略：不得修改 `application.yml` 中默认激活 `dev` 的配置。

## 后续待领取步骤

范围：

- 生产环境按真实域名复核 Cookie `Secure`、`SameSite=None`、精准 CORS origin 和 HTTPS 终止配置。
- 使用生产静态资源承载层复核 CSP、点击劫持、MIME 嗅探和 Referrer Policy 响应头。
- 接入真实支付渠道前另行建立签名、金额、币种、商户订单号和幂等回调专项验收清单。

建议文件：

- `docs/`
- `deploy/`
- `backend/saas-admin-api/src/main/resources/`

验证：

- 基于生产等价环境执行安全响应头、Cookie、CORS、CSRF 和会话失效专项验证。
- `git diff --check`
- 确认未修改 `backend/saas-admin-api/src/main/resources/application.yml` 中默认激活 `dev` 的配置。
