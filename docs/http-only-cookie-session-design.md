# R7.3 HttpOnly Cookie 会话方案

## 当前链路盘点

- 登录和注册由后端校验账号密码后签发 JWT；迁移前前端把令牌保存到 `localStorage` 并放入 Authorization Bearer。
- 后端已在 JWT 中包含 `sessionVersion`，认证过滤器会对比数据库账号状态和版本，密码变更、成员停用、角色变更或账号停用后旧会话会失效。
- 登出已登记令牌不可逆摘要，避免退出后的 access token 在过期前继续使用。

## Cookie 设计

- `SAAS_ACCESS_TOKEN`：HttpOnly Cookie，Path 为 `/`，承载 access JWT，默认 4 小时内有效；生产必须开启 Secure。
- `SAAS_REFRESH_TOKEN`：HttpOnly Cookie，Path 为 `/api/auth/refresh`，承载 refresh JWT，默认 7 天内有效；刷新时轮换并失效旧 refresh。
- `SAAS_CSRF_TOKEN`：非 HttpOnly Cookie，Path 为 `/`，仅保存随机 CSRF Token，前端读取后放入 `X-CSRF-Token`。
- SameSite 默认 `Lax`，同站部署优先使用；跨域部署时必须使用 `SameSite=None; Secure`，并把 CORS allowed origin 收紧到真实前端域名。
- 本地开发允许非 Secure Cookie，生产配置必须通过外部配置开启 Secure，不能写入源码密钥或真实域名凭据。

## CSRF 策略

- `GET`、`HEAD`、`OPTIONS` 视为安全方法，不要求 CSRF 头。
- `POST`、`PUT`、`PATCH`、`DELETE` 在 Cookie 会话下必须提交 `X-CSRF-Token`，且值必须与 `SAAS_CSRF_TOKEN` Cookie 完全一致。
- 登录、注册、找回密码和重置密码不依赖已有 Cookie，会继续受登录/认证动作限流保护。
- Bearer 兼容窗口内，显式 Authorization 请求不走 Cookie CSRF 校验；兼容窗口关闭后仅保留 Cookie 会话。

## 刷新、退出和失效

- `/api/auth/refresh` 使用 `SAAS_REFRESH_TOKEN` 轮换 access、refresh 和 CSRF Cookie。
- 退出登录会失效当前 access 和 refresh JWT 摘要，并清理 `SAAS_ACCESS_TOKEN`、`SAAS_REFRESH_TOKEN`、`SAAS_CSRF_TOKEN`。
- 密码变更、平台重置、成员停用、角色变更、账号停用和多端失效继续依赖 `sessionVersion` 递增；access 与 refresh 都会在下次请求或刷新时被拒绝。
- 多端失效的最终口径是按用户递增 `sessionVersion`，不是只删除某个浏览器 Cookie。

## 前端迁移

- axios 开启 `withCredentials: true`，让浏览器自动携带 HttpOnly Cookie。
- 前端不再读取或写入 `saas_token`，只缓存 `saas_user`、权限摘要和商业权益摘要。
- 请求拦截器从 `SAAS_CSRF_TOKEN` 读取 CSRF Token，并对非安全方法写入 `X-CSRF-Token`。
- 受保护路由在本地用户摘要缺失时调用 `/api/auth/me`，由 Cookie 会话恢复身份；失败则跳回登录页。

## 验收口径

- 页面脚本不能读取 access 或 refresh 凭据。
- Cookie 会话的状态变更请求缺少或伪造 CSRF Token 时必须返回 403。
- 退出、密码变更、成员停用、角色变更和多端失效后旧 Cookie 会话不能继续访问。
- 跨域部署必须同时满足 `SameSite=None`、Secure Cookie、精准 CORS origin 和 `withCredentials`。
