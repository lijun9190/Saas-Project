# CRM 准商业安全与运维保障闭环并行执行步骤

> 本文件是并行支线计划，不替代当前主线 `procedure.md` / `plan.md`。并行期间不得覆盖主线计划，不抢占租户运营后台与准商业交付闭环的前端页面、平台菜单、租户交付工作台和主线验收文档。

## 执行原则

- 每个步骤都必须产出可运行、可测试、可回退的增量能力。
- 后端能力必须优先补测试，先看到失败测试，再实现生产代码。
- 新增或修改的类、方法和关键业务逻辑必须添加简洁中文注释，说明业务意图或实现原因。
- 并行支线优先实现低冲突后端底座：系统健康检查、异常事件聚合、任务失败记录、容量限额摘要和安全运营摘要。
- 平台侧只读取健康状态、聚合指标、异常摘要和审计摘要，不读取租户敏感业务明细、附件内容、Token、密钥或凭据。
- 并行期间不得修改当前主线 `procedure.md`、`plan.md`、租户交付工作台页面、平台菜单结构、主线风险登记和主线手工验收脚本。
- 只有主线租户运营后台完成后，才允许把本支线结果接入平台前端入口和正式风险验收文档。
- 数据库结构改动必须同步更新 `backend/saas-admin-api/src/main/resources/db/schema.sql`，必要时新增受控补丁脚本；只要 MySQL 脚本有变动，任务完成前必须将对应变更同步应用到本地 `application-dev.yml` 指向的开发数据库，并验证本地库表、字段和关键索引与脚本一致。
- 已完成任务必须整体精简为一行高信号结果，可简要保留关键验收状态；不继续保留范围、建议文件、详细验证命令等执行展开内容。
- 连续执行多轮任务时，必须在本次连续执行范围全部完成并验证后统一提交一次代码；不允许每完成一轮就提交一次。
- 如只执行单轮任务，则该轮完成并验证后再提交；提交前必须确认 `git status`，提交信息必须使用中文。
- 不主动读取 `.env`、凭据、密钥、Token 或证书文件。
- 涉及 Git 提交时，提交信息必须使用中文。
- 本支线不引入 Redis 缓存，不接入外部告警、外部 IM、邮件、短信、企微、钉钉、飞书、外部 APM、外部 BI 或生产部署。

## 并行边界

- 可并行：后端健康检查服务、异常事件模型、任务失败摘要、容量限额聚合、安全运营摘要、平台只读 API。
- 暂缓：平台租户详情页、租户交付工作台页面、平台菜单入口、正式风险登记、正式手工验收脚本。
- 不做：真实自动备份、真实恢复执行、外部监控接入、外部告警推送、生产部署和系统级计划任务。
- 若必须触碰主线正在开发的文件，先暂停本支线并等待主线收口。

## 通用验证命令

- 运维健康后端窄范围测试：`mvn -f pom.xml -pl backend/saas-admin-api "-Dtest=PlatformSystemHealthServiceTest,PlatformOpsEventServiceTest,PlatformOpsTaskFailureServiceTest" test`
- 容量与安全运营后端窄范围测试：`mvn -f pom.xml -pl backend/saas-admin-api "-Dtest=PlatformOpsCapacityServiceTest,PlatformSecurityOpsSummaryServiceTest,PlatformOpsReadApiTest" test`
- 后端全量测试：`mvn -f pom.xml -pl backend/saas-admin-api test`
- 并行计划文档检查：`git diff -- docs/parallel-security-ops-procedure.md docs/parallel-security-ops-plan.md`

---

## 已完成任务

- 1.1 系统健康检查服务基线：新增平台系统健康检查服务，聚合数据库、本地存储、自动化执行、导出失败和租户初始化状态并完成脱敏；`PlatformSystemHealthServiceTest` 通过。

---

## 目标一：系统健康检查与只读 API

目标：建立平台侧只读系统健康底座，让平台运营人员能判断系统是否处于可交付、可试用、可排障状态。

### 1.1 `[x]` 系统健康检查服务基线

已完成：系统健康服务返回正常、关注、异常三级脱敏摘要，覆盖数据库、本地存储、自动化执行、导出失败和租户初始化状态；`PlatformSystemHealthServiceTest` 通过。

### 1.2 `[ ]` 平台只读健康 API

范围：

- 新增平台只读健康摘要接口，仅允许平台有权限用户访问。
- 租户用户访问必须被拒绝。
- API 响应不得包含本地绝对路径、数据库连接信息、配置密钥或异常堆栈。
- 接口路径避免复用租户运营工作台前端入口，降低并行冲突。

建议文件：

- `backend/saas-admin-api/src/main/java/com/aicode/saas/api/PlatformOpsHealthController.java`
- `backend/saas-admin-api/src/test/java/com/aicode/saas/PlatformOpsReadApiTest.java`

验证：

- `mvn -f pom.xml -pl backend/saas-admin-api "-Dtest=PlatformSystemHealthServiceTest,PlatformOpsReadApiTest" test`

### 1.3 `[ ]` 健康检查结果脱敏与审计

范围：

- 平台用户查看健康检查时写入平台审计或访问记录。
- 审计详情只记录检查模块、健康等级和查看人，不记录敏感配置。
- 健康异常摘要统一脱敏，避免输出绝对路径、SQL、堆栈和凭据。

验证：

- `mvn -f pom.xml -pl backend/saas-admin-api "-Dtest=PlatformSystemHealthServiceTest,ConsoleAuditDetailSanitizerTest" test`

---

## 目标二：异常事件聚合与任务失败记录

目标：统一收敛自动化、导出、初始化、文件清理等失败事件，形成可查询、可处理的异常运营底座。

### 2.1 `[ ]` 平台异常事件模型

范围：

- 新增平台异常事件模型，包含租户 ID、模块、事件类型、严重级别、状态、摘要、首次发生时间、最近发生时间和发生次数。
- 事件摘要不得保存完整堆栈、明细原文、文件路径、Token、密钥或外部凭据。
- 同一租户、模块、事件类型和摘要指纹的重复事件应聚合计数。
- 状态支持待处理、处理中、已处理、忽略。

建议文件：

- `backend/saas-admin-api/src/main/resources/db/schema.sql`
- `backend/saas-admin-api/src/main/resources/db/*ops_event*_schema_patch.sql`
- `backend/saas-admin-api/src/main/java/com/aicode/saas/service/PlatformOpsEventService.java`
- `backend/saas-admin-api/src/test/java/com/aicode/saas/PlatformOpsEventServiceTest.java`

验证：

- `mvn -f pom.xml -pl backend/saas-admin-api "-Dtest=DatabaseSchemaTest,PlatformOpsEventServiceTest" test`

### 2.2 `[ ]` 任务失败记录聚合

范围：

- 聚合自动化执行失败、报表导出失败、租户初始化失败和文件清理失败。
- 失败记录按租户、模块、时间窗口和严重级别可查询。
- 失败摘要必须脱敏，不保存租户业务明细或本地路径。
- 第一版只记录和查询，不做自动重试。

建议文件：

- `PlatformOpsTaskFailureService.java`
- `PlatformOpsTaskFailureServiceTest.java`

验证：

- `mvn -f pom.xml -pl backend/saas-admin-api "-Dtest=PlatformOpsTaskFailureServiceTest,PlatformOpsEventServiceTest" test`

### 2.3 `[ ]` 异常事件处理状态

范围：

- 平台运营人员可将异常事件标记为处理中、已处理或忽略。
- 状态变更必须记录处理人、处理时间和备注。
- 备注不得包含密码、Token、密钥、连接串或外部凭据。
- 租户用户不得读取或处理平台异常事件。

验证：

- `mvn -f pom.xml -pl backend/saas-admin-api "-Dtest=PlatformOpsEventServiceTest,PlatformOpsReadApiTest" test`

---

## 目标三：容量限额与安全运营摘要

目标：在不接触租户业务明细的前提下，给平台侧提供容量、限额和高风险操作摘要。

### 3.1 `[ ]` 租户容量和限额摘要

范围：

- 汇总租户附件容量、成员数、客户数、导出次数、自动化执行次数和异常事件数。
- 超过配置阈值时输出关注或异常等级。
- 容量统计优先使用已有元数据，不读取真实文件内容。
- 响应只返回聚合数量和建议动作。

建议文件：

- `PlatformOpsCapacityService.java`
- `PlatformOpsCapacityServiceTest.java`

验证：

- `mvn -f pom.xml -pl backend/saas-admin-api "-Dtest=PlatformOpsCapacityServiceTest,TenantAttachmentQuotaServiceTest" test`

### 3.2 `[ ]` 安全运营摘要

范围：

- 汇总高风险登录、越权访问失败、敏感导出、配置高风险变更和平台管理员操作审计。
- 只输出聚合趋势、严重级别和最近时间，不展示敏感字段原文。
- 支持按租户、模块、风险级别和时间范围筛选。
- 第一版只读，不做外部告警。

建议文件：

- `PlatformSecurityOpsSummaryService.java`
- `PlatformSecurityOpsSummaryServiceTest.java`

验证：

- `mvn -f pom.xml -pl backend/saas-admin-api "-Dtest=PlatformSecurityOpsSummaryServiceTest,ConsoleAuditDetailSanitizerTest" test`

### 3.3 `[ ]` 平台运维只读汇总 API

范围：

- 新增平台只读汇总接口，返回健康摘要、异常事件摘要、容量摘要和安全运营摘要。
- 接口仅允许平台有权限用户访问。
- 不新增平台菜单或前端页面，避免与主线租户运营后台冲突。
- API 响应不得包含租户业务明细、附件路径、凭据或异常堆栈。

验证：

- `mvn -f pom.xml -pl backend/saas-admin-api "-Dtest=PlatformOpsReadApiTest,PlatformOpsCapacityServiceTest,PlatformSecurityOpsSummaryServiceTest" test`

---

## 目标四：主线完成后的前端接入与验收收口

目标：待租户运营后台主线完成后，再将并行支线能力接入平台页面和正式风险验收，避免并行冲突。

### 4.1 `[ ]` 平台安全运维页面接入

范围：

- 在主线租户运营后台完成后，新增或接入平台安全运维页面。
- 展示系统健康、异常事件、任务失败、容量限额和安全运营摘要。
- 页面不得展开租户业务明细。
- 页面入口按平台权限展示。

验证：

- `node web-admin/tests/platformSecurityOps.test.js`
- `cd web-admin && npm run build`

### 4.2 `[ ]` 安全运维风险登记更新

范围：

- 在主线租户运营后台完成后，更新正式风险登记。
- 风险登记新增健康检查泄露敏感配置、异常事件保存堆栈、平台越权查看租户明细、容量误报、风险摘要误判和外部告警暂缓风险。
- 每个风险必须包含影响、触发场景、缓解措施和验收方式。

建议文件：

- `docs/real-crm-risk-register.md`
- `web-admin/tests/realCrmRiskRegister.test.js`

验证：

- `node web-admin/tests/realCrmRiskRegister.test.js`

### 4.3 `[ ]` 安全运维手工验收脚本更新

范围：

- 在主线租户运营后台完成后，更新正式手工验收脚本。
- 验收覆盖系统健康检查、异常事件聚合、任务失败记录、容量限额摘要、安全运营摘要和平台可见范围。
- 明确本支线不承诺外部 APM、外部告警、真实自动备份、生产部署或系统级计划任务。

建议文件：

- `docs/real-crm-manual-acceptance-script.md`
- `web-admin/tests/realCrmManualAcceptanceScript.test.js`

验证：

- `node web-admin/tests/realCrmManualAcceptanceScript.test.js`

### 4.4 `[ ]` 后端全量测试和前端构建收口

范围：

- 跑安全运维相关后端窄测。
- 跑后端全量测试。
- 跑平台安全运维前端测试和前端构建。
- 完成后将本支线完成项精简写入“已完成任务”，并将 `docs/parallel-security-ops-plan.md` 更新到下一步或全部完成状态。

验证：

- `mvn -f pom.xml -pl backend/saas-admin-api "-Dtest=PlatformSystemHealthServiceTest,PlatformOpsEventServiceTest,PlatformOpsTaskFailureServiceTest,PlatformOpsCapacityServiceTest,PlatformSecurityOpsSummaryServiceTest,PlatformOpsReadApiTest" test`
- `mvn -f pom.xml -pl backend/saas-admin-api test`
- `node web-admin/tests/platformSecurityOps.test.js`
- `cd web-admin && npm run build`
