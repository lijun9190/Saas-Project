# CRM 数据导入、迁移与质量治理闭环执行步骤

> 本文件覆盖上一轮租户运营后台与准商业交付闭环，以及已完成的准商业安全与运维保障并行支线目标，用于推进 CRM 从“功能可用、运营可管”升级为“真实租户历史数据可迁入、可预检、可纠错、可回滚、可治理”的准商业上线能力。本轮不接入外部 ETL、外部数据仓库、外部 BI、真实支付或生产部署。

## 执行原则

- 每个步骤都必须产出可运行、可测试、可回退的增量能力。
- 后端能力必须优先补测试，先看到失败测试，再实现生产代码。
- 新增或修改的类、方法和关键业务逻辑必须添加简洁中文注释，说明业务意图或实现原因。
- 导入能力必须在后端执行租户隔离、动作权限、字段白名单、数据范围和敏感字段校验，前端不能作为安全边界。
- 导入文件第一版只支持受控 CSV 或 Excel 模板，不支持任意 SQL、脚本、外部 ETL、外部数据库直连或第三方同步。
- 导入必须先预检再执行，预检不写业务表；正式导入必须记录批次、行级结果、操作者和审计。
- 导入错误信息不得输出本机绝对路径、数据库连接信息、Token、密钥、堆栈或租户敏感明细。
- 数据库结构改动必须同步更新 `backend/saas-admin-api/src/main/resources/db/schema.sql`，必要时新增受控补丁脚本；只要 MySQL 脚本有变动，任务完成前必须将对应变更同步应用到本地 `application-dev.yml` 指向的开发数据库，并验证本地库表、字段和关键索引与脚本一致。
- 已完成任务必须整体精简为一行高信号结果，可简要保留关键验收状态；不继续保留范围、建议文件、详细验证命令等执行展开内容。
- 连续执行多轮任务时，必须在本次连续执行范围全部完成并验证后统一提交一次代码；不允许每完成一轮就提交一次。
- 如只执行单轮任务，则该轮完成并验证后再提交；提交前必须确认 `git status`，提交信息必须使用中文。
- 不主动读取 `.env`、凭据、密钥、Token 或证书文件。
- 涉及 Git 提交时，提交信息必须使用中文。
- 本轮不引入 Redis 缓存，不接入外部 ETL、外部数据库、外部对象存储、外部 BI、真实支付、邮件、短信、企微、钉钉、飞书或生产部署。

## 业务边界

- 第一版导入用于平台辅助租户上线和租户管理员自助导入，不做全自动跨系统同步。
- 导入对象优先覆盖客户、联系人、线索、商机、合同、工单、拜访和跟进记录。
- 附件文件本轮不做批量导入，只允许迁移附件元数据引用和后续手工上传。
- 导入模板必须受控，字段必须来自后端白名单；租户配置中心可影响字典、阶段和必填规则校验。
- 回滚第一版只支持按导入批次撤销本批次新建数据；对导入时更新的存量数据先记录差异，不做自动全量回滚。

## 通用验证命令

- 导入底座后端窄范围测试：`mvn -f pom.xml -pl backend/saas-admin-api "-Dtest=TenantImportJobServiceTest,TenantImportTemplateServiceTest,TenantImportPreviewServiceTest" test`
- 业务对象导入后端窄范围测试：`mvn -f pom.xml -pl backend/saas-admin-api "-Dtest=TenantCustomerImportServiceTest,TenantLeadImportServiceTest,TenantOpportunityImportServiceTest,TenantContractImportServiceTest,TenantTicketImportServiceTest" test`
- 导入治理后端窄范围测试：`mvn -f pom.xml -pl backend/saas-admin-api "-Dtest=TenantImportRollbackServiceTest,TenantDataQualityServiceTest,TenantImportAuditServiceTest" test`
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

---

## 目标一：导入任务底座与模板预检

目标：先建立可审计、可预检、可重复查看结果的导入任务底座，避免直接把文件写入业务表。

### 1.1 `[x]` 导入任务与批次模型

已完成：新增导入任务/批次模型、Mapper、服务、schema/patch 与导入动作权限；`DatabaseSchemaTest,TenantImportJobServiceTest` 89 测通过，开发库表/字段/索引已同步验证。

### 1.2 `[ ]` 导入模板与字段映射

范围：

- 为客户、联系人、线索、商机、合同、工单、拜访和跟进记录定义受控模板。
- 模板字段包含字段编码、显示名称、是否必填、数据类型、字典来源、示例值和说明。
- 字段映射只允许映射到后端白名单字段，不接受任意字段名。
- 模板规则应读取租户业务配置中心的字典、阶段和必填规则。

建议文件：

- `TenantImportTemplateService.java`
- `TenantImportTemplateServiceTest.java`

验证：

- `mvn -f pom.xml -pl backend/saas-admin-api "-Dtest=TenantImportTemplateServiceTest,TenantDictionaryConfigServiceTest,TenantFieldConfigServiceTest" test`

### 1.3 `[ ]` 文件解析与预检服务

范围：

- 支持受控 CSV 或 Excel 文件解析，第一版可优先实现 CSV。
- 预检覆盖表头识别、必填校验、类型校验、字典校验、阶段校验、日期格式、手机号和邮箱格式。
- 预检只生成行级错误和统计摘要，不写业务表。
- 文件解析异常必须脱敏，不输出本地路径、堆栈或文件内容原文。

建议文件：

- `TenantImportPreviewService.java`
- `TenantImportPreviewServiceTest.java`

验证：

- `mvn -f pom.xml -pl backend/saas-admin-api "-Dtest=TenantImportPreviewServiceTest,TenantImportTemplateServiceTest" test`

### 1.4 `[ ]` 导入中心前端基线

范围：

- 新增租户导入中心页面，支持选择对象类型、下载模板、上传文件、查看预检结果和行级错误摘要。
- 导入入口按动作权限展示。
- 前端不得展示本地绝对路径、`storageKey` 或后端异常堆栈。
- 移动端下文件名、错误摘要和操作按钮不得遮挡。

验证：

- `node web-admin/tests/tenantImportCenter.test.js`
- `cd web-admin && npm run build`

---

## 目标二：客户、联系人和线索导入

目标：先覆盖 CRM 上线最常见的基础数据迁入，并建立去重、关联和分配规则。

### 2.1 `[ ]` 客户导入预检与去重

范围：

- 支持客户名称、等级、来源、负责人、生命周期、手机号、邮箱、地址和备注等字段导入。
- 去重规则第一版按客户名称、手机号、邮箱和租户范围判断。
- 支持预检重复提示，正式导入默认跳过重复，后续可扩展更新策略。
- 客户导入必须沿用租户字典、字段必填和负责人有效性校验。

验证：

- `mvn -f pom.xml -pl backend/saas-admin-api "-Dtest=TenantCustomerImportServiceTest,TenantCustomerQueryServiceTest" test`

### 2.2 `[ ]` 联系人导入与客户关联

范围：

- 支持按客户名称或客户编号关联联系人。
- 客户不存在时预检报错，不自动创建客户。
- 同一客户下联系人按姓名、手机号、邮箱去重。
- 联系人导入必须受当前租户数据范围和动作权限控制。

验证：

- `mvn -f pom.xml -pl backend/saas-admin-api "-Dtest=TenantContactImportServiceTest,TenantCustomerImportServiceTest" test`

### 2.3 `[ ]` 线索导入与分配规则兼容

范围：

- 支持线索姓名、公司、来源、手机号、邮箱、负责人和备注导入。
- 负责人为空时可按租户线索分配规则处理，或预检提示需要选择分配策略。
- 导入线索不得绕过重复线索校验和租户数据范围。
- 导入触发自动化时必须保留幂等保护。

验证：

- `mvn -f pom.xml -pl backend/saas-admin-api "-Dtest=TenantLeadImportServiceTest,TenantLeadAssignmentServiceTest,TenantAutomationExecutionServiceTest" test`

### 2.4 `[ ]` 导入错误报告与重试

范围：

- 支持下载导入错误报告，包含行号、字段、错误原因和建议修正方式。
- 错误报告不得包含敏感配置、堆栈、本地路径或隐藏字段原文。
- 支持基于失败批次重新上传修正文件并保留关联关系。
- 错误报告下载写入审计。

验证：

- `mvn -f pom.xml -pl backend/saas-admin-api "-Dtest=TenantImportErrorReportServiceTest,TenantImportAuditServiceTest" test`
- `node web-admin/tests/tenantImportCenter.test.js`

---

## 目标三：商机、合同、工单和活动迁移

目标：覆盖租户历史业务过程迁移，保证对象依赖、阶段字典和权限边界一致。

### 3.1 `[ ]` 商机导入

范围：

- 支持商机名称、客户、负责人、阶段、金额、预计成交日期、来源和备注导入。
- 客户必须能通过客户编号或名称唯一关联。
- 阶段必须来自租户阶段配置，金额字段受权限和格式校验。
- 导入商机不得绕过销售管道和负责人有效性校验。

验证：

- `mvn -f pom.xml -pl backend/saas-admin-api "-Dtest=TenantOpportunityImportServiceTest,TenantOpportunityServiceTest" test`

### 3.2 `[ ]` 合同导入

范围：

- 支持合同编号、客户、合同类型、金额、开始日期、结束日期、状态和负责人导入。
- 合同编号必须按租户唯一，若为空可按租户自动编号规则生成。
- 合同金额字段按动作权限脱敏展示，但导入校验必须在后端执行。
- 合同附件本轮不做批量文件导入。

验证：

- `mvn -f pom.xml -pl backend/saas-admin-api "-Dtest=TenantContractImportServiceTest,TenantContractServiceTest,TenantNumberingRuleServiceTest" test`

### 3.3 `[ ]` 工单、拜访和跟进记录导入

范围：

- 支持工单标题、客户、类型、状态、负责人、创建时间和处理结果导入。
- 支持拜访计划、拜访结果和跟进记录导入，需关联客户或联系人。
- 状态和类型必须来自租户配置。
- 历史活动导入不得触发不必要的当前待办或外部通知。

验证：

- `mvn -f pom.xml -pl backend/saas-admin-api "-Dtest=TenantTicketImportServiceTest,TenantVisitImportServiceTest,TenantFollowTaskImportServiceTest" test`

### 3.4 `[ ]` 跨对象依赖顺序与引用校验

范围：

- 支持同一批次内按客户、联系人、线索、商机、合同、工单、活动顺序执行。
- 跨对象引用失败时必须在预检阶段提示，正式导入不创建孤儿数据。
- 批次部分成功必须记录每个对象类型的成功、跳过和失败数量。
- 导入结果应能回到前端导入中心查看。

验证：

- `mvn -f pom.xml -pl backend/saas-admin-api "-Dtest=TenantImportDependencyServiceTest,TenantImportJobServiceTest" test`
- `node web-admin/tests/tenantImportCenter.test.js`

---

## 目标四：数据质量治理、回滚与验收收口

目标：让导入后的数据可治理、可追溯、可按批次撤销，降低真实上线迁移风险。

### 4.1 `[ ]` 重复数据治理

范围：

- 提供客户、联系人、线索的重复数据检测服务。
- 输出重复原因、候选记录、建议处理方式和影响范围。
- 第一版只做检测和标记，不自动合并。
- 重复检测必须按租户隔离，不跨租户比较。

验证：

- `mvn -f pom.xml -pl backend/saas-admin-api "-Dtest=TenantDataQualityServiceTest,TenantCustomerImportServiceTest" test`

### 4.2 `[ ]` 导入批次回滚

范围：

- 支持按导入批次撤销本批次新建的数据。
- 回滚前展示影响对象数量和不可回滚原因。
- 已被后续业务引用的数据不得直接删除，需标记不可回滚并给出原因。
- 回滚操作必须写入审计。

验证：

- `mvn -f pom.xml -pl backend/saas-admin-api "-Dtest=TenantImportRollbackServiceTest,TenantImportAuditServiceTest" test`

### 4.3 `[ ]` 导入审计、权限与风险登记

范围：

- 导入上传、预检、正式导入、错误报告下载、重试和回滚都写入审计。
- 风险登记新增越权导入、字段绕过、重复数据污染、错误报告泄露、批次回滚误删和历史活动误触发自动化风险。
- 手工验收脚本覆盖模板下载、预检、客户/联系人/线索导入、商机/合同/工单导入、错误报告和回滚。

建议文件：

- `docs/real-crm-risk-register.md`
- `docs/real-crm-manual-acceptance-script.md`
- `web-admin/tests/realCrmRiskRegister.test.js`
- `web-admin/tests/realCrmManualAcceptanceScript.test.js`

验证：

- `node web-admin/tests/realCrmRiskRegister.test.js`
- `node web-admin/tests/realCrmManualAcceptanceScript.test.js`

### 4.4 `[ ]` 后端全量测试和前端构建收口

范围：

- 跑导入底座、业务对象导入、数据质量、回滚和审计相关后端窄测。
- 跑后端全量测试。
- 跑导入中心相关 Node 行为测试和前端构建。
- 完成后将本轮完成项精简写入“已完成任务”，并将 `plan.md` 更新到下一轮待领取步骤或全部完成状态。

验证：

- `mvn -f pom.xml -pl backend/saas-admin-api "-Dtest=TenantImportJobServiceTest,TenantImportTemplateServiceTest,TenantImportPreviewServiceTest,TenantCustomerImportServiceTest,TenantLeadImportServiceTest,TenantImportRollbackServiceTest,TenantDataQualityServiceTest" test`
- `mvn -f pom.xml -pl backend/saas-admin-api test`
- `node web-admin/tests/tenantImportCenter.test.js`
- `node web-admin/tests/realCrmRiskRegister.test.js`
- `node web-admin/tests/realCrmManualAcceptanceScript.test.js`
- `cd web-admin && npm run build`
