# CRM 准商业试点发布与客户反馈闭环执行步骤

> 本文件覆盖上一轮数据导入、迁移与质量治理闭环目标，用于推进 CRM 从“功能完整且可迁移上线”升级为“可控试点发布、可收集客户反馈、可跟踪问题修复、可决策扩大试点”的准商业发布能力。本轮不接入外部工单、外部 IM、真实支付、应用商店或生产部署。

## 执行原则

- 每个步骤都必须产出可运行、可测试、可回退的增量能力。
- 后端能力必须优先补测试，先看到失败测试，再实现生产代码。
- 新增或修改的类、方法和关键业务逻辑必须添加简洁中文注释，说明业务意图或实现原因。
- 试点发布、反馈、问题、验收和版本记录必须按租户隔离，并受平台/租户角色和动作权限约束。
- 试点反馈可以由平台运营登记或租户管理员站内提交，第一版不接外部工单、邮件、IM 或客服系统。
- 发布门禁只做准商业试点内部准入判断，不自动触发真实生产部署、计费、合同或外部通知。
- 客户反馈和问题记录不得保存密码、Token、密钥、连接串、证书、附件本地路径或其他敏感凭据。
- 数据库结构改动必须同步更新 `backend/saas-admin-api/src/main/resources/db/schema.sql`，必要时新增受控补丁脚本；只要 MySQL 脚本有变动，任务完成前必须将对应变更同步应用到本地 `application-dev.yml` 指向的开发数据库，并验证本地库表、字段和关键索引与脚本一致。
- 已完成任务必须整体精简为一行高信号结果，可简要保留关键验收状态；不继续保留范围、建议文件、详细验证命令等执行展开内容。
- 连续执行多轮任务时，必须在本次连续执行范围全部完成并验证后统一提交一次代码；不允许每完成一轮就提交一次。
- 如只执行单轮任务，则该轮完成并验证后再提交；提交前必须确认 `git status`，提交信息必须使用中文。
- 不主动读取 `.env`、凭据、密钥、Token 或证书文件。
- 涉及 Git 提交时，提交信息必须使用中文。
- 本轮不引入 Redis 缓存，不接入外部工单、外部 IM、邮件、短信、企微、钉钉、飞书、真实支付、应用商店、灰度发布平台或生产部署。

## 业务边界

- 试点发布第一版只管理内部试点批次、租户准入、版本记录和验收状态，不做真实发布流水线。
- 客户反馈第一版只做站内反馈和平台运营登记，不接第三方客服系统。
- 问题登记第一版覆盖 bug、需求、配置问题、培训问题和数据问题，不替代研发项目管理系统。
- 试点验收看板只聚合试点租户使用状态、阻塞问题和验收结果，不展示租户敏感业务明细。
- 回归清单第一版以人工勾选和测试记录为主，不自动执行生产发布。

## 通用验证命令

- 试点发布后端窄范围测试：`mvn -f pom.xml -pl backend/saas-admin-api "-Dtest=PilotReleaseGateServiceTest,PilotReleaseVersionServiceTest,PilotTenantAcceptanceServiceTest" test`
- 反馈问题后端窄范围测试：`mvn -f pom.xml -pl backend/saas-admin-api "-Dtest=PilotFeedbackServiceTest,PilotIssueServiceTest,PilotRegressionChecklistServiceTest" test`
- 后端全量测试：`mvn -f pom.xml -pl backend/saas-admin-api test`
- 前端构建：`cd web-admin && npm run build`

---

## 已完成任务

- 自动化真实动作执行器：已完成动作契约、站内真实动作、触发接入、幂等保护、日志解释和风险验收更新，覆盖自动化 1.1-4.3。
- 文件资料与本地存储闭环：已完成 local provider、真实附件上传下载、鉴权审计、清理限额、客户/合同/工单/拜访资料入口和验收收口，覆盖文件资料 1.1-4.4。
- 客户成功与续约经营闭环：已完成客户健康度、续约风险预警、客户成功工作台、客户交接、经营指标、风险验收和全量收口，覆盖客户成功 1.1-4.4。
- 组织权限与协作升级：已完成部门团队、成员归属、数据范围、动作权限、对象协作、站内审批、客户转移、公海领取回收和全量收口，覆盖组织协作 1.1-4.4。
- 评审问题修复：已完成前端大组件拆分、路由懒加载、JWT 会话版本、后端入口拆分、客户备注软删除、动态查询安全复查、风险登记和全量测试收口，覆盖评审修复 1.1-5.3。
- 报表导出与经营分析闭环：已完成统一报表中心、指标口径、安全导出、导出审计、保存视图、经营目标、风险验收和全量收口，覆盖报表经营 1.1-4.3。
- 租户业务配置中心与自助初始化闭环：已完成字典阶段配置、字段显示、业务规则、自动编号、初始化模板、恢复默认值、配置风险验收和全量收口，覆盖租户配置 1.1-4.3。
- 租户运营后台与准商业交付闭环：已完成租户交付状态、初始化完成度、使用健康度、运维检查、生命周期、运营备注、跟进待办、风险验收和全量收口，覆盖租户运营 1.1-4.3。
- 准商业安全与运维保障闭环：已完成系统健康检查、异常事件聚合、任务失败记录、容量限额摘要、安全运营摘要、平台安全运维页面、风险验收和全量收口，覆盖安全运维 1.1-4.4。
- 数据导入、迁移与质量治理闭环：已完成导入任务、模板预检、客户/联系人/线索/商机/合同/工单/活动导入、错误报告、重复治理、批次回滚、风险验收和全量收口，覆盖数据导入 1.1-4.4。

---

## 目标一：试点发布门禁与版本记录

目标：建立试点租户进入准商业试用前的发布门禁和版本记录，确保试点可控、可追踪、可回退说明清晰。

### 1.1 `[x]` 试点发布门禁模型

完成：已新增试点发布门禁表、补丁、模型、Mapper 和服务，覆盖八类门禁项、状态流转、豁免强校验、租户隔离、平台权限和审计；`mvn -f pom.xml -pl backend/saas-admin-api "-Dtest=DatabaseSchemaTest,PilotReleaseGateServiceTest" test` 通过，并已同步验证本地开发库表结构。

### 1.2 `[ ]` 发布前检查聚合

范围：

- 聚合租户交付状态、初始化结果、配置完成度、导入结果、健康检查、异常事件、容量限额和关键权限状态。
- 输出租户是否可进入试点、阻塞项、警告项和建议处理动作。
- 聚合只展示平台可见摘要，不展示租户敏感业务明细。
- 检查结果支持手动刷新和记录快照。

验证：

- `mvn -f pom.xml -pl backend/saas-admin-api "-Dtest=PilotReleaseGateServiceTest,PlatformTenantDeliveryServiceTest,PlatformSystemHealthServiceTest" test`

### 1.3 `[ ]` 版本发布记录

范围：

- 新增版本发布记录，包含版本号、发布日期、变更摘要、影响模块、回滚说明、发布人和适用租户。
- 记录每个试点租户当前版本和最近升级记录。
- 版本记录不得包含敏感配置、数据库连接信息或内部堆栈。
- 版本号格式由后端校验，避免任意字符串污染。

建议文件：

- `PilotReleaseVersionService.java`
- `PilotReleaseVersionServiceTest.java`

验证：

- `mvn -f pom.xml -pl backend/saas-admin-api "-Dtest=PilotReleaseVersionServiceTest" test`

### 1.4 `[ ]` 试点发布工作台页面

范围：

- 新增平台试点发布工作台，展示试点租户、发布门禁、当前版本、阻塞项和最近升级记录。
- 支持按门禁状态、版本、运营负责人和试点状态筛选。
- 页面入口按平台权限展示。
- 不展示租户客户、合同、附件、备注等敏感业务明细。

验证：

- `node web-admin/tests/pilotReleaseWorkbench.test.js`
- `cd web-admin && npm run build`

---

## 目标二：客户反馈与问题登记

目标：让平台方能系统化记录试点客户反馈和问题，并区分 bug、需求、配置、培训和数据问题。

### 2.1 `[ ]` 反馈与问题模型

范围：

- 新增试点反馈和问题模型，记录租户、提交人、来源、分类、优先级、严重级别、状态、标题、描述、关联模块和创建时间。
- 分类支持 bug、需求、配置问题、培训问题、数据问题和其他。
- 状态支持新建、已确认、处理中、待客户确认、已解决、已关闭、暂不处理。
- 内容必须拒绝或脱敏明显密码、Token、密钥和连接串。

建议文件：

- `PilotFeedbackService.java`
- `PilotIssueService.java`
- `PilotFeedbackServiceTest.java`
- `PilotIssueServiceTest.java`

验证：

- `mvn -f pom.xml -pl backend/saas-admin-api "-Dtest=PilotFeedbackServiceTest,PilotIssueServiceTest,ConsoleAuditDetailSanitizerTest" test`

### 2.2 `[ ]` 反馈提交与平台登记入口

范围：

- 支持租户管理员站内提交反馈。
- 支持平台运营人员代租户登记反馈和问题。
- 租户用户只能查看自己租户的反馈；平台用户按权限查看试点范围内反馈。
- 提交反馈写入审计，不接外部工单或外部 IM。

验证：

- `mvn -f pom.xml -pl backend/saas-admin-api "-Dtest=PilotFeedbackServiceTest,PilotIssueServiceTest" test`
- `node web-admin/tests/pilotFeedback.test.js`

### 2.3 `[ ]` 问题处理流程

范围：

- 支持问题优先级、负责人、处理状态、处理备注和关闭原因。
- 阻塞试点的问题必须能标记为阻塞项并出现在试点验收看板。
- 状态变更写入审计或处理历史。
- 重复问题支持关联原问题，不自动合并。

验证：

- `mvn -f pom.xml -pl backend/saas-admin-api "-Dtest=PilotIssueServiceTest,PilotTenantAcceptanceServiceTest" test`

### 2.4 `[ ]` 反馈与问题前端页面

范围：

- 新增平台试点反馈页面，展示反馈列表、问题列表、筛选、详情、处理状态和备注。
- 租户侧提供简洁反馈入口，仅提交和查看本租户反馈。
- 页面显示敏感信息提示，提交时阻止明显凭据内容。
- 移动端下反馈详情、状态按钮和备注输入不得遮挡。

验证：

- `node web-admin/tests/pilotFeedback.test.js`
- `cd web-admin && npm run build`

---

## 目标三：试点验收看板与回归清单

目标：让平台方可判断试点租户是否达到可扩大试用或正式使用条件，并固化发布前后回归清单。

### 3.1 `[ ]` 试点验收指标

范围：

- 聚合试点租户活跃度、关键流程使用情况、导入完成情况、报表使用、反馈数量、阻塞问题数量和健康状态。
- 验收指标只展示聚合摘要，不展示租户敏感业务明细。
- 输出验收建议：继续试点、待修复后复验、可转正式、暂停试点。
- 指标口径必须可测试，避免前后端解释不一致。

建议文件：

- `PilotTenantAcceptanceService.java`
- `PilotTenantAcceptanceServiceTest.java`

验证：

- `mvn -f pom.xml -pl backend/saas-admin-api "-Dtest=PilotTenantAcceptanceServiceTest,PlatformTenantUsageHealthServiceTest,PilotIssueServiceTest" test`

### 3.2 `[ ]` 试点验收状态管理

范围：

- 支持租户试点验收状态：未开始、试点中、阻塞中、待复验、已通过、已退出。
- 记录验收负责人、验收时间、结论和备注。
- 状态变更必须写入审计。
- 已退出试点不删除租户数据。

验证：

- `mvn -f pom.xml -pl backend/saas-admin-api "-Dtest=PilotTenantAcceptanceServiceTest" test`

### 3.3 `[ ]` 发布回归清单

范围：

- 新增发布回归清单，覆盖登录、权限、客户、线索、商机、合同、工单、附件、自动化、报表导出、导入回滚和平台运营。
- 清单项支持待检查、通过、失败、跳过和备注。
- 失败项必须能关联问题记录。
- 清单记录按版本和租户保存。

建议文件：

- `PilotRegressionChecklistService.java`
- `PilotRegressionChecklistServiceTest.java`

验证：

- `mvn -f pom.xml -pl backend/saas-admin-api "-Dtest=PilotRegressionChecklistServiceTest,PilotIssueServiceTest" test`

### 3.4 `[ ]` 试点验收看板前端

范围：

- 新增试点验收看板，展示试点租户状态、验收指标、阻塞问题、回归清单和验收结论。
- 支持按租户、版本、验收状态和负责人筛选。
- 支持进入反馈问题详情和发布门禁详情。
- 不展示租户敏感业务明细。

验证：

- `node web-admin/tests/pilotAcceptanceDashboard.test.js`
- `cd web-admin && npm run build`

---

## 目标四：试点风险、发布验收和收口

目标：把试点发布、客户反馈、问题处理和验收决策纳入准商业风险门禁，为扩大试点提供可追踪依据。

### 4.1 `[ ]` 试点风险登记更新

范围：

- 风险登记新增门禁误放行、客户反馈泄露敏感信息、问题优先级误判、阻塞问题未纳入验收、版本记录不完整、回归清单走过场和试点结论失真风险。
- 每个风险必须包含影响、触发场景、缓解措施和验收方式。
- 明确发布门禁、问题审计、敏感信息脱敏、回归清单和验收看板是本轮关键门禁。

建议文件：

- `docs/real-crm-risk-register.md`
- `web-admin/tests/realCrmRiskRegister.test.js`

验证：

- `node web-admin/tests/realCrmRiskRegister.test.js`

### 4.2 `[ ]` 试点手工验收脚本更新

范围：

- 手工验收脚本覆盖发布门禁、版本记录、反馈提交、问题处理、阻塞问题、试点验收看板、回归清单和试点结论。
- 明确本轮不承诺外部工单、外部 IM、真实支付、灰度平台、生产部署或应用商店发布。
- 增加“是否可扩大试点”的人工验收结论模板。

建议文件：

- `docs/real-crm-manual-acceptance-script.md`
- `web-admin/tests/realCrmManualAcceptanceScript.test.js`

验证：

- `node web-admin/tests/realCrmManualAcceptanceScript.test.js`

### 4.3 `[ ]` 后端全量测试和前端构建收口

范围：

- 跑发布门禁、版本记录、反馈问题、验收看板和回归清单相关后端窄测。
- 跑后端全量测试。
- 跑试点发布、反馈、验收看板相关 Node 行为测试和前端构建。
- 完成后将本轮完成项精简写入“已完成任务”，并将 `plan.md` 更新到下一轮待领取步骤或全部完成状态。

验证：

- `mvn -f pom.xml -pl backend/saas-admin-api "-Dtest=PilotReleaseGateServiceTest,PilotReleaseVersionServiceTest,PilotFeedbackServiceTest,PilotIssueServiceTest,PilotTenantAcceptanceServiceTest,PilotRegressionChecklistServiceTest" test`
- `mvn -f pom.xml -pl backend/saas-admin-api test`
- `node web-admin/tests/pilotReleaseWorkbench.test.js`
- `node web-admin/tests/pilotFeedback.test.js`
- `node web-admin/tests/pilotAcceptanceDashboard.test.js`
- `node web-admin/tests/realCrmRiskRegister.test.js`
- `node web-admin/tests/realCrmManualAcceptanceScript.test.js`
- `cd web-admin && npm run build`
