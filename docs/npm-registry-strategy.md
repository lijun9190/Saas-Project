# npm registry 策略

> 对应 `review.md` 第 11 条和 `procedure.md` 4.2。本文只记录公开依赖下载策略，不记录私有 registry 凭据、账号材料或发布配置。

## 团队正式 registry 策略

- `web-admin` 前端依赖安装固定使用 `registry.npmmirror.com`，并通过 `web-admin/.npmrc` 明确写入 `registry=https://registry.npmmirror.com/`。
- 当前 `web-admin/package-lock.json` 中的 `resolved` 字段来自同一镜像源，属于已确认的团队正式 registry 策略，不在本轮重新生成 lockfile。
- 如团队后续切换到 npm 官方源或私有代理源，必须统一更新 `.npmrc`、`package-lock.json` 和 CI 依赖安装说明，避免本地与流水线下载来源不一致。

## CI 执行口径

- CI 在 `web-admin` 目录执行 `npm ci`，确保严格按 `package-lock.json` 安装依赖。
- CI 不应临时覆盖 registry；如需使用缓存或代理，应先更新本策略和 `.npmrc`，再重新生成 lockfile。
- 依赖审计入口保留 `npm audit`；当镜像源审计数据不可用时，可单独指定公开审计源运行审计，但不得改变安装用 lockfile。

## 供应链控制

- 新增依赖前先确认包名、维护状态、许可和下载来源；不得把临时镜像、个人代理或带认证材料的 registry 写入仓库。
- lockfile 变更必须和 `package.json` 依赖变更一起评审，重点核对 `resolved` 来源、版本漂移和异常新增包。
- 本策略只允许公开 registry URL 进入文档；任何私有下载凭据必须由 CI 或密钥管理系统注入，不能写入 `.npmrc`、lockfile、日志或文档。
