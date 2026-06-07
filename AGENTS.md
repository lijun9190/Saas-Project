# Repository Guidelines

## 项目结构与模块组织

本仓库包含 Spring Boot 后端和 Vue 2 管理后台前端。

- `backend/saas-admin-api/`：后端 API 模块，使用 Spring Boot 2.7、MyBatis-Plus、MySQL、JWT 与 Spring Security。
- `backend/saas-admin-api/src/main/java/com/aicode/saas/`：Java 源码，按 `api`、`service`、`security`、`common`、`module/*/{model,mapper}` 组织。
- `backend/saas-admin-api/src/test/java/com/aicode/saas/`：后端单元测试和集成测试。
- `backend/saas-admin-api/src/main/resources/db/`：数据库建表、种子数据和补丁脚本。
- `web-admin/`：Vue 2 + Element UI 前端工程。
- `web-admin/src/`：前端源码，包含 `api`、`router`、`store`、`views`、`utils` 和样式。
- `web-admin/tests/`：前端行为与接口相关的 Node 测试脚本。
- `docs/`：设计记录、验收清单、发布记录和用户手册素材。

## 构建、测试与本地开发命令

- `mvn -f pom.xml test`：在仓库根目录运行后端测试。
- `cd web-admin && npm install`：安装前端依赖。
- `cd web-admin && npm run serve`：启动 Vue 本地开发服务。
- `cd web-admin && npm run build`：生成前端生产构建。
- `cd web-admin && npm run lint`：运行 Vue/ESLint 检查。
- `node web-admin/tests/<name>.test.js`：运行单个前端行为测试。
- 项目默认激活的 Spring 配置文件就是 `application-dev.yml`，不得删除或修改 `application.yml` 中的 `spring.profiles.active: dev` 配置；如测试与该规则冲突，应调整测试或验证方式，而不是改动该默认配置。

## 编码风格与命名约定

所有文件使用 UTF-8。Java 目标版本为 Java 8，包名保持在 `com.aicode.saas` 下。类名按职责使用 `*Controller`、`*Service`、`*Mapper`、`*Test` 后缀。Vue 页面文件使用 PascalCase，例如 `PlatformDashboard.vue`；工具和 API 模块使用 lower camelCase。新增类、方法以及关键业务逻辑必须添加简洁中文注释，说明业务意图或实现原因。

## 测试规范

后端测试通过 Maven Surefire 运行，新增或修改服务、权限、多租户隔离、订阅计费、审计等核心逻辑时，应补充对应测试。前端测试位于 `web-admin/tests`，文件命名为 `*.test.js`。优先运行与改动直接相关的窄范围测试；跨模块行为变化再运行更广范围测试或构建。

## 提交与 Pull Request 规范

Git 提交信息必须使用中文，沿用历史中的中文前缀风格，例如 `优化：拆分平台用户管理服务`、`修复：解决订单重复提交问题`、`文档：补充项目启动说明`。合并提交也必须使用中文信息。PR 应包含改动摘要、影响范围、验证命令、关联任务或 issue；涉及界面变化时附截图。

## 迭代执行规范

`procedure.md` 是长期执行清单和完成记录。执行任务时应按其中的任务编号、范围和建议执行顺序推进；已完成任务必须勾选为 `[x]`，并只保留一行高信号完成摘要，可简要包含关键验证结果。已完成任务不继续保留范围、建议文件、详细验证命令等执行展开内容。连续执行多轮后，必须在“已完成任务”区域注明本次连续执行完成了哪些步骤，例如 `本次连续执行四轮已完成：8.1、8.2、8.3、8.4。`

`plan.md` 只记录下一轮待执行任务，不记录已完成任务，不写本轮执行过程、验证结果或完成总结。每轮结束后，应将 `plan.md` 更新为下一步待领取步骤。

执行顺序优先遵循 `procedure.md` 中的“建议执行顺序”。若 `plan.md` 已注明当前领取步骤，则以 `plan.md` 为当前执行入口；完成 `plan.md` 当前步骤后，再按 `procedure.md` 推进下一步。

连续执行多轮任务时，必须在本次连续执行范围全部完成并验证后统一提交一次代码；不允许每完成一轮就提交一次。如只执行单轮任务，则该轮完成并验证后再提交。提交前必须确认 `git status`，提交信息必须使用中文。

## 安全与协作注意事项

不要主动读取或输出 `.env`、密钥、Token、证书、凭据等敏感文件或内容。真实数据库密码、API Key 和生产凭证不得写入代码、日志、文档或测试数据。执行批量删除、数据库清空、Git 历史重写、强制推送、发布部署、系统配置修改等高风险操作前，必须先说明风险并获得明确确认。
