# 依赖栈升级与审计方案

> 对应 `review.md` 第 15 条和 `procedure.md` 7.2。本文只规划升级与审计路线，不直接发布或部署，不读取或记录真实凭据、证书、生产配置或敏感请求头。

## 当前栈

| 范围 | 当前版本 | 风险判断 |
| --- | --- | --- |
| 后端运行时 | Java 8 | 无法满足 Spring Boot 3.x 的最低 Java 要求，长期安全基线偏旧 |
| 后端框架 | Spring Boot 2.7.18 | 仍可运行，但应规划到 Spring Boot 3.x，再评估 Spring Boot 4 |
| ORM 与数据库驱动 | MyBatis-Plus 3.5.5、MySQL Connector/J 8.0.33 | 升级 Spring Boot 3.x 时需要复核 Boot 3 适配 starter、Jakarta 兼容和真实 MySQL 回归 |
| JWT 依赖 | JJWT 0.11.5 | 可先做漏洞审计，再决定是否单独升级 |
| 前端框架 | Vue 2.7.16、Element UI 2.15.14 | Vue 2 已 EOL，Element UI 也锁定 Vue 2 生态 |
| 前端构建 | Vue CLI 5、Webpack 5 | Vue CLI 处于维护模式，新项目官方推荐 Vite |
| 前端检查 | ESLint 7、eslint-plugin-vue 8 | ESLint 9 已采用 flat config，升级会影响配置和编辑器集成 |
| Node.js | 当前本机 Node.js LTS 可运行测试 | Vite 当前要求 Node.js 20.19+ 或 22.12+，CI 应固定 Node.js LTS |

## 后端升级路线

1. 基线审计：先保留 Java 8 + Spring Boot 2.7.18，补 `mvn test`、数据库结构测试、真实 MySQL 门禁和 OWASP Dependency-Check 报告入口。
2. Java LTS 预备：先把 CI 增加 Java 17 和 Java 21 试跑，不改源码目标版本；确认反射、编码、日期时间、MyBatis 和 Surefire 行为差异。
3. Spring Boot 3.x 迁移：将源码目标切到 Java 17+，升级 Spring Boot 3.x，处理 `javax.*` 到 Jakarta 命名空间变化，替换 Boot 3 兼容的 MyBatis-Plus starter。
4. 数据库与安全回归：复跑 `DatabaseSchemaTest`、认证鉴权、附件上传下载、SQL patch 幂等化和本地真实 MySQL 门禁。
5. Spring Boot 4 评估：Spring Boot 4 已成为当前官方主线之一，但直接从 2.7 跳到 4 会叠加 Spring 6、Spring 7、Servlet 和 Jakarta 差异；建议先完成 Spring Boot 3.x 稳定期后单独立项。

## 前端升级路线

1. Vue 2 安全补丁期：短期继续锁定 Vue 2.7.16，禁止新增依赖到已知 EOL 或无人维护生态；每轮执行 `npm run test`、`npm run lint`、`npm run build`。
2. 构建工具预备：新增 Vite 原型分支，保持路由、API、权限和测试脚本可并行验证，不在主线一次性替换构建链。
3. Vue 3 迁移：先处理组件 Options API 兼容、过滤器、事件、插槽和全局 API 差异；再迁移 Vue Router 4、状态管理和 Element UI 到 Element Plus 或同等 Vue 3 组件库。
4. Vite 落地：确认 Node.js LTS、环境变量前缀、静态资源路径、代理配置、构建产物路径和生产 base 路径。
5. ESLint 9：在 Vue 3/Vite 稳定后迁移到 ESLint 9 flat config，并同步 eslint-plugin-vue 与编辑器配置，避免在 Vue 2 阶段提前叠加配置风险。

## 依赖审计入口

- 后端：新增受控命令 `mvn -f pom.xml -pl backend/saas-admin-api org.owasp:dependency-check-maven:check`，CI 中先以报告模式运行，再按 CVSS 阈值设门禁。
- 后端：补充 `mvn versions:display-dependency-updates` 作为升级候选清单，不自动改版本。
- 前端：新增 `cd web-admin && npm audit --omit=dev` 作为生产依赖审计入口；完整升级评估时再运行 `npm audit` 和 `npm outdated`。
- 供应链：后续可加入 CycloneDX SBOM 输出，产物只记录组件坐标和版本，不记录本地配置或凭据。
- 流程：审计命令只读依赖清单，不执行 `npm publish`、镜像推送或生产部署。

## 风险拆分

| 风险 | 触发点 | 拆分策略 |
| --- | --- | --- |
| Java 8 到 Java LTS | 编译目标、JDK API、测试运行器变化 | 先双 JDK CI，后切编译目标 |
| Spring Boot 2.7 到 Spring Boot 3.x | Jakarta 包名、Spring Security 配置、Servlet API | 单独分支迁移，先后端测试，再真实 MySQL |
| MyBatis-Plus 适配 | Boot 3 starter、分页和 Mapper 扫描 | 先升级 starter，再跑核心服务测试 |
| Vue 2 到 Vue 3 | 组件库、路由、状态管理和模板语法 | 先低频页面试迁移，再处理 CRM 高频页面 |
| Vue CLI 到 Vite | 环境变量、代理、构建产物和路径 | Vite 原型分支验证构建和路由 |
| ESLint 7 到 ESLint 9 | flat config、规则默认值和插件兼容 | 等 Vite/Vue 3 稳定后迁移 |
| 审计门禁误伤 | 老依赖已知漏洞但暂无可替代升级 | 先报告模式，再按可修复漏洞设门禁 |

## 建议执行顺序

1. 7.2 当前步骤只落文档和测试，不改依赖版本。
2. 新增审计脚本和 CI 报告入口。
3. 建立 Java 17/21 双 JDK 后端测试矩阵。
4. 建立 Vue 3 + Vite 原型分支，不影响当前 Vue 2 管理后台。
5. 后端完成 Spring Boot 3.x 迁移并稳定一轮。
6. 前端完成 Vue 3/Vite 迁移并稳定一轮。
7. 统一评估 Spring Boot 4、Java 25 和 ESLint 9 的正式切换窗口。

## 官方来源

- Spring Support Policy: https://spring.io/support-policy
- Spring Boot System Requirements: https://docs.spring.io/spring-boot/system-requirements.html
- Vue 2 LTS/EOL: https://v2.vuejs.org/lts/
- Vue CLI Maintenance Mode: https://cli.vuejs.org/guide/cli-service.html
- Vite Guide: https://vite.dev/guide/
- Node.js Releases: https://nodejs.org/en/about/releases/
- ESLint v9 Migration Guide: https://eslint.org/docs/latest/use/migrate-to-9.0.0
- OWASP Dependency-Check: https://owasp.org/www-project-dependency-check/

## 验收口径

- 方案覆盖 Java 8、Spring Boot 2.7.18、Vue 2.7、Vue CLI、ESLint 7 的现状和风险。
- 方案明确 Java LTS + Spring Boot 3.x、Vue 3/Vite、ESLint 9 的分阶段路线。
- 方案包含依赖审计入口，且不直接发布或部署。
- 文档不包含真实凭据、证书、生产配置或敏感请求头。
