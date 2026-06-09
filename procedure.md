# Claude Review 整改执行清单

> 本文件根据 `review.md` 覆写，用于推进当前 Claude Review 采纳项和部分采纳项的整改。`application.yml` 中默认激活 `dev` 的配置按用户要求忽略，本轮不得删除或修改 `spring.profiles.active: dev`。

## 执行原则

- 每个步骤都必须产出可运行、可测试、可回退的增量能力。
- 后端安全、认证、密钥、SQL 和迁移相关改动必须优先补测试，先看到失败测试，再实现生产代码。
- 新增或修改的类、方法和关键业务逻辑必须添加简洁中文注释，说明业务意图或实现原因。
- 前端不能作为安全边界；鉴权、权限、API Key 校验、限流、审计和数据一致性必须由后端兜底。
- 本轮不接入真实支付、发票、税务、外部财务、外部合同、邮件、短信、企微、钉钉、飞书或生产部署。
- 本轮不主动读取 `.env`、凭据、密钥、Token 或证书文件；如发现硬编码凭据，只做脱敏提示并建议迁移到安全配置。
- SQL 整改不得直接清空、删除或截断数据库对象；涉及高风险数据库操作必须先说明风险并取得明确确认。
- 数据库结构改动必须同步更新 `backend/saas-admin-api/src/main/resources/db/schema.sql`，必要时新增受控补丁脚本；只要 MySQL 脚本有变动，任务完成前必须验证本地开发库表、字段和关键索引与脚本一致。
- 已完成任务必须整体精简为一行高信号结果，可简要保留关键验收状态；不继续保留范围、建议文件、详细验证命令等执行展开内容。
- `plan.md` 只记录下一轮待执行任务，不记录已完成任务，不写本轮执行过程、验证结果或完成总结。
- 连续执行多轮任务时，必须在本次连续执行范围全部完成并验证后统一提交一次代码；不允许每完成一轮就提交一次。
- 如只执行单轮任务，则该轮完成并验证后再提交；提交前必须确认 `git status`，提交信息必须使用中文。

## 本轮边界

- 忽略项：`review.md` 第 1 条默认激活 `dev` profile，不进入本轮修复排序。
- 采纳项：`review.md` 第 2、3、4、5、8、9、10、11 条。
- 部分采纳项：`review.md` 第 6、12 条，按安全架构和技术债路线处理，不与本轮 P0/P1 缺陷混在一个大改中。
- 不采纳原描述项：`review.md` 第 7 条公开线索 `X-Forwarded-For` 绕过限流，当前代码已不读取该头；后续只保留集中限流增强议题。
- 优先级：先处理会导致开放 API 不可用或凭证材料泄露的问题，再处理前端会话一致性、URL 编码、SQL 和 CI 治理。

## 通用验证命令

- Open API 安全链窄范围测试：`mvn -f pom.xml -pl backend/saas-admin-api "-Dtest=OpenCrmApiSecurityTest,OpenCrmApiControllerTest" test`
- API Key 服务窄范围测试：`mvn -f pom.xml -pl backend/saas-admin-api "-Dtest=TenantApiKeyServiceTest,TenantApiUsageServiceTest" test`
- 前端认证与缓存测试：`node web-admin/tests/localStorageSafety.test.js && node web-admin/tests/requestLoginRedirect.test.js`
- 前端 API 编码测试：`node web-admin/tests/tenantBillingApi.test.js && node web-admin/tests/pilotAcceptanceDashboard.test.js`
- SQL 结构测试：`mvn -f pom.xml -pl backend/saas-admin-api "-Dtest=DatabaseSchemaTest" test`
- 前端分层测试入口验证：`cd web-admin && npm run test`
- 前端构建：`cd web-admin && npm run build`
- 后端全量测试：`mvn -f pom.xml -pl backend/saas-admin-api test`

---

## 已完成任务

- [x] 1.1 增加 Open CRM API 安全链回归测试：已新增 `OpenCrmApiSecurityTest` 覆盖 API Key-only 开放接口、无效 Key 业务错误和平台/租户接口仍需认证。
- [x] 1.2 修复 `/open-api/crm/**` 安全链配置：已仅放行开放 CRM API 路径，JWT 链路不再提前拦截 API Key 调用。
- [x] 1.3 接入开放 API 调用限流与审计：已在开放 CRM 查询/创建入口记录成功失败日志、脱敏错误并按 API Key 做短期调用限制。
- [x] 1.4 移除 API Key 列表响应中的 `keyHash`：创建响应只保留一次性明文 Key，列表和创建元数据均不返回哈希材料。
- [x] 2.1 修复 token/user 不一致时的路由守卫：受保护路由在用户缓存缺失或无效时先调用 `/api/auth/me` 恢复身份，失败则清理会话并回登录页。
- [x] 2.2 引入前端 API path segment 编码 helper：已新增 `pathSegment` 并覆盖订单号、版本号、对象类型、报表类型、阶段和字典编码等字符串 path 参数。
- [x] 3.1 改造 `data.sql` 为幂等种子脚本：已用 `ON DUPLICATE KEY UPDATE` 保护套餐、角色、权限和角色权限关系重复执行，并新增静态回归测试。
- [x] 3.2 明确 SQL patch 执行器并治理 `DELIMITER` 兼容性：已在清单中明确当前支持 MySQL CLI，Spring JDBC/Flyway/Liquibase 接入前需重写或拆分 CLI 风格脚本。
- [x] 4.1 拆分产品行为测试与文档合规测试：已将默认 `npm run test` 收敛为产品测试，新增 `test:docs` 和 `test:all` 分层入口。
- [x] 4.2 明确 npm registry 策略：已新增 `web-admin/.npmrc` 固定 `registry.npmmirror.com`，并补充 lockfile 来源、CI 安装和审计说明。
- [x] 5.1 更新 JWT 会话安全路线：已补充 HttpOnly/Secure/SameSite Cookie、刷新、吊销、平台管理员强化、CSP 收敛和迁移触发条件。
- [x] 5.2 更新依赖升级与审计路线：已校正本轮引用并保留 Java LTS、Spring Boot 3.x、Vue 3/Vite、ESLint 9 与 Maven/npm 审计路线。
- [x] 6.1 为公开线索保留真实来源回归测试：现有测试已验证伪造 `X-Forwarded-For` 时仍使用 `getRemoteAddr()`。
- [x] 6.2 规划集中限流方案：已新增公开线索集中限流方案，覆盖多实例、重启、网关、Redis、WAF 和受控代理验收口径。

本次连续执行六轮已完成：1.1、1.2、1.3、1.4、2.1、2.2、3.1、3.2、4.1、4.2、5.1、5.2、6.1、6.2。

---

## 后续建议

- 后续如继续执行，应从真实 MySQL 重复执行演练、集中限流落地、Cookie 会话迁移和依赖升级路线中单独领取新任务。
