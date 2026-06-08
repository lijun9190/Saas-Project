# Claude Review 意见整改闭环执行步骤

> 本文件根据 `review.md` 覆写，用于推进 Claude Review 采纳项的安全、稳定性和工程化整改。`application.yml` 中默认激活 `dev` 的配置按用户要求忽略，本轮不得删除或修改 `spring.profiles.active: dev`。

## 执行原则

- 每个步骤都必须产出可运行、可测试、可回退的增量能力。
- 后端能力必须优先补测试，先看到失败测试，再实现生产代码。
- 新增或修改的类、方法和关键业务逻辑必须添加简洁中文注释，说明业务意图或实现原因。
- 公开接口、认证、限流、附件、数据库迁移和本地缓存解析属于本轮重点，必须优先保证安全边界和失败可恢复。
- 前端不能作为安全边界；鉴权、权限、限流、文件类型判定和数据一致性必须由后端兜底。
- 本轮不接入真实支付、发票、税务、外部财务、外部合同、邮件、短信、企微、钉钉、飞书或生产部署。
- 本轮不主动读取 `.env`、凭据、密钥、Token 或证书文件；如发现硬编码凭据，只做脱敏提示并建议迁移到安全配置。
- 数据库结构改动必须同步更新 `backend/saas-admin-api/src/main/resources/db/schema.sql`，必要时新增受控补丁脚本；只要 MySQL 脚本有变动，任务完成前必须将对应变更同步应用到本地 `application-dev.yml` 指向的开发数据库，并验证本地库表、字段和关键索引与脚本一致。
- SQL patch 整改不得直接清空、删除或截断数据库对象；涉及高风险数据库操作必须先说明风险并取得明确确认。
- 已完成任务必须整体精简为一行高信号结果，可简要保留关键验收状态；不继续保留范围、建议文件、详细验证命令等执行展开内容。
- `plan.md` 只记录下一轮待执行任务，不记录已完成任务，不写本轮执行过程、验证结果或完成总结。
- 连续执行多轮任务时，必须在本次连续执行范围全部完成并验证后统一提交一次代码；不允许每完成一轮就提交一次。
- 如只执行单轮任务，则该轮完成并验证后再提交；提交前必须确认 `git status`，提交信息必须使用中文。

## 本轮边界

- 忽略项：`review.md` 第 1 条默认激活 `dev` profile，不进入本轮修复排序。
- 采纳项：`review.md` 第 2、3、4、5、6、7、8、9、10、13、15 条。
- 部分采纳项：`review.md` 第 11、12、14 条，按真实影响降级后处理。
- 公开线索短期限流优先做进程内安全收敛；多实例 Redis、网关或 WAF 限流作为后续架构升级议题，不阻塞本轮缺陷修复。
- JWT 存储方案和依赖栈升级属于路线规划任务，不与本轮高优先级缺陷混在一个提交中大改。

## 通用验证命令

- 公开线索后端窄范围测试：`mvn -f pom.xml -pl backend/saas-admin-api "-Dtest=PublicLeadCaptureServiceTest" test`
- 前端认证与请求处理测试：`node web-admin/tests/requestLoginRedirect.test.js`
- 租户成员前端行为测试：`node web-admin/tests/tenantMembers.test.js`
- 附件后端窄范围测试：`mvn -f pom.xml -pl backend/saas-admin-api "-Dtest=TenantAttachmentServiceTest,TenantFileStorageServiceTest,TenantCustomerAttachmentServiceTest,TenantContractAttachmentServiceTest,TenantTicketAttachmentServiceTest,TenantVisitAttachmentServiceTest,TenantApprovalAttachmentControllerTest" test`
- 数据库结构测试：`mvn -f pom.xml -pl backend/saas-admin-api "-Dtest=DatabaseSchemaTest" test`
- 前端统一测试入口：`cd web-admin && npm run test`
- 前端构建：`cd web-admin && npm run build`
- 后端全量测试：`mvn -f pom.xml -pl backend/saas-admin-api test`

---

## 已完成任务

- 上一轮正式商用套餐、订阅权益与内部账单闭环已完成并验证收口；本文件切换为 Claude Review 整改清单，`review.md` 第 1 条按用户要求忽略。

---

## 目标一：公开线索限流与真实来源识别

目标：修复公开线索接口对可伪造代理头的信任，并控制进程内限流状态的长期增长风险。

### 1.1 `[x]` 公开线索真实 IP 获取

已完成公开线索入口默认使用 Servlet 远端地址并忽略未受信任 `X-Forwarded-For`，新增伪造代理头回归测试，`PublicLeadCaptureServiceTest` 4 项通过。

### 1.2 `[x]` 公开线索限流窗口清理

已完成公开线索限流过期窗口主动清理和 10000 个来源窗口上限，超限返回可解释错误，`PublicLeadCaptureServiceTest` 6 项通过。

---

## 目标二：前端认证错误与本地缓存稳定性

目标：避免认证失败导致页面 Promise 永久挂起，并让本地缓存损坏时前端可恢复。

### 2.1 `[x]` 前端 401 请求必须 settle

已完成前端 401 分支从永久挂起改为 reject，登录接口 401 保留账号密码错误传播，认证过期错误增加 `isAuthExpired` 标识，`requestLoginRedirect.test.js` 5 项通过。

### 2.2 `[x]` localStorage JSON 安全解析

已完成 `safeParseLocalStorage`、用户/权限/按钮权限/商业权益最小 shape 校验，Vuex 与路由守卫坏缓存可清理回退，`localStorageSafety`、商业权益、路由完整性和 401 测试通过。

---

## 目标三：前端 API 默认地址与本地敏感配置保护

目标：消除生产漏配时向访问者本机端口发送认证头的风险，并补齐常见本地敏感配置忽略规则。

### 3.1 `[x]` API 默认地址安全回退

已完成 axios 默认 `baseURL` 从本机端口改为同源相对请求，保留 `VUE_APP_API_BASE` 显式配置，`requestLoginRedirect.test.js` 6 项通过。

### 3.2 `[x]` 本地敏感配置忽略规则

已完成 `.env`、本地 Spring 配置、凭据目录和常见证书/私钥扩展名忽略规则，`git check-ignore` 样例验证通过，未读取或输出敏感文件内容。

---

## 目标四：前端测试入口与角色展示行为

目标：让已有前端测试有统一入口，并把源码字符串断言升级为关键行为断言。

### 4.1 `[x]` 前端统一 test 脚本

已完成跨平台 `npm run test` 入口并顺序执行 `web-admin/tests/*.test.js`，同步修正历史结构断言，前端 Node 测试全集通过。

### 4.2 `[x]` 成员角色展示行为测试

已完成成员角色展示可执行行为测试，覆盖 `owner`、`admin`、`member`、未知角色和空值 fallback，`tenantMembers.test.js` 3 项通过。

---

## 目标五：附件类型识别与流式传输

目标：提升附件上传下载安全性和并发稳定性，避免只相信扩展名、声明 MIME 和 JSON 中的完整字节数组。

### 5.1 `[ ]` 附件真实类型识别

范围：

- 对应 `review.md` 第 8 条。
- 调整 `backend/saas-admin-api/src/main/java/com/aicode/saas/service/LocalFileStorageService.java` 和附件上传链路。
- 服务端读取文件头部字节识别真实类型，保存服务端判定后的安全 MIME。
- 扩展名、声明 MIME 和真实类型冲突时，以服务端识别为准；无法识别时使用 `application/octet-stream` 并强制附件下载。
- 文档类附件的异步安全扫描仅做后续规划，不阻塞本步骤。

验收：

- 伪造扩展名或声明 MIME 的上传不能绕过服务端类型校验。
- 附件元数据中的 `contentType` 来自服务端安全判定。
- 附件相关后端窄范围测试通过。

### 5.2 `[ ]` 附件上传下载流式改造

范围：

- 对应 `review.md` 第 9 条。
- 上传从 JSON 中的完整字节数组改为 multipart 或等价的流式写入。
- 下载从 JSON bytes 改为 `ResponseEntity<Resource>` 或 `StreamingResponseBody`。
- 保留租户隔离、对象权限、容量限额、附件审计和删除逻辑。
- 前端附件 API 和对应页面上传下载调用同步调整。

验收：

- 上传和下载不再把二进制内容全量嵌入 JSON。
- 10MB 单文件限制保留，并补充并发压力下的内存风险说明或测试。
- 附件后端窄测、相关前端测试和前端构建通过。

---

## 目标六：SQL Patch 幂等性治理

目标：降低补丁重复执行导致重复列、重复索引或重复建表失败的风险，并为后续迁移工具治理铺路。

### 6.1 `[ ]` SQL patch 幂等性清单

范围：

- 对应 `review.md` 第 14 条。
- 扫描 `backend/saas-admin-api/src/main/resources/db/` 下补丁脚本。
- 区分已具备幂等保护的脚本和存在重复执行风险的脚本。
- 输出到项目文档或补丁注释时不得包含任何真实数据库连接信息。

验收：

- 高风险 `ALTER TABLE ADD COLUMN`、`ADD INDEX`、未带存在性检查的 `CREATE TABLE` 均有清单。
- 明确哪些脚本本轮修复，哪些留到迁移工具规划。

### 6.2 `[ ]` 高风险 patch 幂等化

范围：

- 优先处理重复执行会阻断部署的高风险 patch。
- 为新增列、索引、建表补齐存在性检查，保持 MySQL 兼容。
- 同步更新 `schema.sql` 中的最终结构。
- 如引入 Flyway 或 Liquibase，只做独立规划，不在本步骤混入大规模迁移体系切换。

验收：

- 重复执行已整改 patch 不会因重复列、重复索引或重复建表失败。
- `mvn -f pom.xml -pl backend/saas-admin-api "-Dtest=DatabaseSchemaTest" test` 通过。
- 本地开发库结构与脚本一致。

---

## 目标七：会话安全与依赖升级路线规划

目标：把 JWT 存储和偏旧依赖栈纳入独立路线，避免和本轮缺陷修复互相放大风险。

### 7.1 `[ ]` JWT 存储与会话保护方案

范围：

- 对应 `review.md` 第 6 条。
- 评估 HttpOnly、Secure、SameSite Cookie 会话方案，以及继续使用 Bearer Token 时的补偿措施。
- 明确 access token 有效期、刷新、吊销、平台管理员强化保护和 CSP 策略。
- 输出独立方案或后续执行清单，不在本步骤直接大改认证架构。

验收：

- 形成可评审的会话安全方案，明确短期补丁和中长期改造边界。
- 不输出任何真实 Token 或密钥。

### 7.2 `[ ]` 依赖栈升级与审计方案

范围：

- 对应 `review.md` 第 15 条。
- 梳理 Java 8 + Spring Boot 2.7、Vue 2.7、Vue CLI 5、ESLint 7 的升级风险和顺序。
- 规划 Java LTS + Spring Boot 3.x、Vue 3/Vite 或阶段性安全补丁策略。
- 增加依赖审计入口的建议，不直接发布或部署。

验收：

- 形成可执行的依赖升级路线和风险拆分。
- 不阻塞目标一到目标六的缺陷修复。
