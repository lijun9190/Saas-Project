# CRM 正式商用套餐、订阅权益与内部账单闭环执行步骤

> 本文件覆盖上一轮准商业试点发布与客户反馈闭环目标，用于推进 CRM 从“可控试点发布”升级为“可管理套餐、可控制权益、可跟踪订阅、可形成内部账单口径”的正式商用准备能力。本轮不接入真实支付、发票开具、税务系统、外部财务系统或生产部署。

## 执行原则

- 每个步骤都必须产出可运行、可测试、可回退的增量能力。
- 后端能力必须优先补测试，先看到失败测试，再实现生产代码。
- 新增或修改的类、方法和关键业务逻辑必须添加简洁中文注释，说明业务意图或实现原因。
- 套餐、权益、订阅、用量、账单和限额判断必须在后端执行租户隔离、平台权限和动作权限校验，前端不能作为安全边界。
- 本轮只做内部商用口径和状态管理，不接真实支付渠道、自动扣款、在线收银、发票开具、税务系统或外部财务系统。
- 内部账单用于平台运营和商务跟进，不作为法律发票、财务凭证或自动收款依据。
- 套餐限额必须可解释，超限提示要明确到模块、当前用量、限制值和处理建议。
- 数据库结构改动必须同步更新 `backend/saas-admin-api/src/main/resources/db/schema.sql`，必要时新增受控补丁脚本；只要 MySQL 脚本有变动，任务完成前必须将对应变更同步应用到本地 `application-dev.yml` 指向的开发数据库，并验证本地库表、字段和关键索引与脚本一致。
- 已完成任务必须整体精简为一行高信号结果，可简要保留关键验收状态；不继续保留范围、建议文件、详细验证命令等执行展开内容。
- 连续执行多轮任务时，必须在本次连续执行范围全部完成并验证后统一提交一次代码；不允许每完成一轮就提交一次。
- 如只执行单轮任务，则该轮完成并验证后再提交；提交前必须确认 `git status`，提交信息必须使用中文。
- 不主动读取 `.env`、凭据、密钥、Token 或证书文件。
- 涉及 Git 提交时，提交信息必须使用中文。
- 本轮不引入 Redis 缓存，不接入真实支付、微信支付、支付宝、Stripe、发票、税务、外部财务、外部合同、邮件、短信、企微、钉钉、飞书或生产部署。

## 业务边界

- 套餐第一版覆盖功能权益、数量限额、用量统计、订阅状态、内部账单和商务跟进，不做真实支付。
- 订阅状态第一版支持试用中、待转正式、正式、暂停、到期、取消和归档。
- 用量统计优先基于已有业务元数据，不扫描文件内容，不读取敏感业务明细。
- 内部账单只记录应收口径、账期、金额、折扣、状态和备注，不生成发票，不推送外部系统。
- 超限控制第一版以阻止新增和明确提示为主，不自动删除历史数据。

## 通用验证命令

- 套餐权益后端窄范围测试：`mvn -f pom.xml -pl backend/saas-admin-api "-Dtest=CommercialPlanServiceTest,CommercialEntitlementServiceTest,CommercialUsageMeterServiceTest" test`
- 订阅账单后端窄范围测试：`mvn -f pom.xml -pl backend/saas-admin-api "-Dtest=CommercialSubscriptionServiceTest,CommercialInvoiceServiceTest,CommercialLimitGuardServiceTest" test`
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
- 准商业试点发布与客户反馈闭环：已完成试点发布门禁、版本记录、客户反馈、问题处理、验收看板、回归清单、风险登记、手工验收脚本和全量收口，覆盖试点发布反馈 1.1-4.3。
- 正式商用套餐与权益模型基线：已完成套餐基线字段、套餐权益定义表、平台维护权限、租户只读摘要、平台审计和本地开发库结构同步，`DatabaseSchemaTest`、`CommercialPlanServiceTest`、`CommercialEntitlementServiceTest` 通过。

---

## 目标一：套餐与权益模型

目标：建立正式商用的套餐、权益和限额底座，让平台能明确每个租户购买或试用的能力边界。

### 1.1 `[x]` 套餐与权益模型基线

已完成套餐基线字段、套餐权益定义表、平台维护权限、租户只读摘要、平台审计和本地开发库结构同步，`DatabaseSchemaTest`、`CommercialPlanServiceTest`、`CommercialEntitlementServiceTest` 通过。

### 1.2 `[ ]` 功能权益控制

范围：

- 定义 CRM 模块功能权益，例如自动化、文件资料、报表导出、数据导入、客户成功、审批、公海和安全运维。
- 后端关键入口按租户当前套餐判断功能是否可用。
- 前端菜单和按钮按权益展示或禁用，但后端仍为最终校验。
- 权益拒绝必须返回稳定业务错误和升级建议。

验证：

- `mvn -f pom.xml -pl backend/saas-admin-api "-Dtest=CommercialEntitlementServiceTest,ButtonPermissionServiceTest" test`
- `node web-admin/tests/commercialEntitlements.test.js`

### 1.3 `[ ]` 数量限额与用量口径

范围：

- 定义成员数、客户数、线索数、商机数、合同数、附件容量、自动化规则数、导出次数、导入批次数等限额。
- 用量统计优先读取业务元数据，不扫描附件文件内容。
- 用量统计必须按租户隔离，并支持平台侧查看摘要。
- 限额口径必须可测试，避免套餐页、拦截器和运营后台解释不一致。

验证：

- `mvn -f pom.xml -pl backend/saas-admin-api "-Dtest=CommercialUsageMeterServiceTest,TenantAttachmentQuotaServiceTest" test`

### 1.4 `[ ]` 套餐管理前端页面

范围：

- 新增平台套餐管理页面，支持查看、创建、编辑、启停套餐和维护权益。
- 展示套餐价格口径、权益列表、限额说明和适用周期。
- 页面入口按平台权限展示。
- 不展示真实支付渠道、收款码或外部财务信息。

验证：

- `node web-admin/tests/commercialPlans.test.js`
- `cd web-admin && npm run build`

---

## 目标二：订阅生命周期与试用转正式

目标：让平台能管理租户从试用到正式使用的订阅状态，并让租户清楚当前套餐、到期时间和权益限制。

### 2.1 `[ ]` 租户订阅模型

范围：

- 新增租户订阅模型，记录租户、套餐、订阅状态、开始时间、结束时间、试用标记、续费提醒时间和备注。
- 状态支持试用中、待转正式、正式、暂停、到期、取消和归档。
- 状态变更必须记录历史、操作人、原因和时间。
- 订阅状态不触发真实扣费或外部通知。

建议文件：

- `CommercialSubscriptionService.java`
- `CommercialSubscriptionServiceTest.java`

验证：

- `mvn -f pom.xml -pl backend/saas-admin-api "-Dtest=CommercialSubscriptionServiceTest,PlatformTenantLifecycleServiceTest" test`

### 2.2 `[ ]` 试用转正式流程

范围：

- 支持从试点验收通过的租户创建正式订阅。
- 转正式时必须选择套餐、订阅周期、开始/结束时间和商务备注。
- 转正式前校验试点门禁、阻塞问题、验收结论和当前租户状态。
- 转正式操作写入平台审计和租户运营历史。

验证：

- `mvn -f pom.xml -pl backend/saas-admin-api "-Dtest=CommercialSubscriptionServiceTest,PilotTenantAcceptanceServiceTest,PlatformTenantLifecycleServiceTest" test`

### 2.3 `[ ]` 到期提醒与暂停规则

范围：

- 支持订阅到期前提醒摘要、到期状态计算和平台侧待处理列表。
- 到期后第一版只限制新增高消耗资源，不删除历史数据。
- 暂停状态下租户登录和只读访问策略必须明确。
- 暂停、恢复和取消都必须填写原因并写入审计。

验证：

- `mvn -f pom.xml -pl backend/saas-admin-api "-Dtest=CommercialSubscriptionServiceTest,CommercialLimitGuardServiceTest" test`

### 2.4 `[ ]` 租户订阅前端入口

范围：

- 平台租户详情展示当前套餐、订阅状态、到期时间、权益用量和状态历史。
- 租户侧设置页展示当前套餐、权益摘要、用量和到期提醒。
- 平台侧支持试用转正式、暂停、恢复和取消。
- 页面必须明确本轮不支持在线支付。

验证：

- `node web-admin/tests/commercialSubscriptions.test.js`
- `cd web-admin && npm run build`

---

## 目标三：内部账单、用量拦截与商务跟进

目标：形成不接真实支付的内部应收和跟进口径，并在业务操作中执行套餐限额保护。

### 3.1 `[ ]` 内部账单模型

范围：

- 新增内部账单模型，记录租户、订阅、账期、套餐金额、折扣、应收金额、状态、创建人和备注。
- 状态支持草稿、待确认、已确认、已作废和已归档。
- 内部账单不得标记为真实发票，不生成税务信息。
- 作废账单必须填写原因并写入审计。

建议文件：

- `CommercialInvoiceService.java`
- `CommercialInvoiceServiceTest.java`

验证：

- `mvn -f pom.xml -pl backend/saas-admin-api "-Dtest=CommercialInvoiceServiceTest,CommercialSubscriptionServiceTest" test`

### 3.2 `[ ]` 用量超限拦截

范围：

- 在成员创建、客户创建、附件上传、自动化规则创建、导出和导入入口接入限额判断。
- 超限时返回模块、当前用量、限制值和升级建议。
- 超限不影响已有数据读取。
- 平台管理员可设置短期豁免，豁免必须记录原因和有效期。

验证：

- `mvn -f pom.xml -pl backend/saas-admin-api "-Dtest=CommercialLimitGuardServiceTest,TenantMemberServiceTest,TenantAttachmentQuotaServiceTest,TenantReportExportServiceTest,TenantImportJobServiceTest" test`

### 3.3 `[ ]` 商务跟进记录

范围：

- 支持平台商务记录订阅跟进、报价沟通、折扣原因、待确认事项和下一步跟进时间。
- 跟进记录属于平台侧，不进入租户 CRM 客户跟进。
- 跟进内容不得保存密码、Token、密钥、收款凭据或外部支付信息。
- 到期、超限和待确认账单可生成平台侧跟进待办。

验证：

- `mvn -f pom.xml -pl backend/saas-admin-api "-Dtest=CommercialFollowupServiceTest,CommercialInvoiceServiceTest,ConsoleAuditDetailSanitizerTest" test`

### 3.4 `[ ]` 内部账单和用量前端页面

范围：

- 新增平台商业运营页面，展示租户订阅、用量、内部账单、超限状态和商务跟进。
- 支持创建账单、确认账单、作废账单、记录跟进和查看用量明细摘要。
- 不展示真实支付入口、发票开具入口或外部财务同步入口。
- 金额和折扣操作按平台动作权限控制。

验证：

- `node web-admin/tests/commercialBilling.test.js`
- `cd web-admin && npm run build`

---

## 目标四：商用风险、验收和收口

目标：把套餐、订阅、限额、内部账单和试用转正式纳入准商业风险门禁，明确与真实支付/财务系统的边界。

### 4.1 `[ ]` 商用风险登记更新

范围：

- 风险登记新增套餐权益误配、用量统计不准、超限误拦截、试用转正式误操作、内部账单金额错误、折扣滥用和被误认为真实发票风险。
- 每个风险必须包含影响、触发场景、缓解措施和验收方式。
- 明确不接真实支付、发票、税务和外部财务系统。

建议文件：

- `docs/real-crm-risk-register.md`
- `web-admin/tests/realCrmRiskRegister.test.js`

验证：

- `node web-admin/tests/realCrmRiskRegister.test.js`

### 4.2 `[ ]` 商用手工验收脚本更新

范围：

- 手工验收脚本覆盖套餐配置、权益控制、用量统计、试用转正式、到期提醒、超限拦截、内部账单和商务跟进。
- 增加“本轮内部账单不是发票、不接真实支付”的验收确认项。
- 覆盖租户侧套餐权益展示和平台侧商业运营视图。

建议文件：

- `docs/real-crm-manual-acceptance-script.md`
- `web-admin/tests/realCrmManualAcceptanceScript.test.js`

验证：

- `node web-admin/tests/realCrmManualAcceptanceScript.test.js`

### 4.3 `[ ]` 后端全量测试和前端构建收口

范围：

- 跑套餐权益、订阅、内部账单、限额拦截和商务跟进相关后端窄测。
- 跑后端全量测试。
- 跑套餐、订阅、内部账单相关 Node 行为测试和前端构建。
- 完成后将本轮完成项精简写入“已完成任务”，并将 `plan.md` 更新到下一轮待领取步骤或全部完成状态。

验证：

- `mvn -f pom.xml -pl backend/saas-admin-api "-Dtest=CommercialPlanServiceTest,CommercialEntitlementServiceTest,CommercialUsageMeterServiceTest,CommercialSubscriptionServiceTest,CommercialInvoiceServiceTest,CommercialLimitGuardServiceTest,CommercialFollowupServiceTest" test`
- `mvn -f pom.xml -pl backend/saas-admin-api test`
- `node web-admin/tests/commercialPlans.test.js`
- `node web-admin/tests/commercialEntitlements.test.js`
- `node web-admin/tests/commercialSubscriptions.test.js`
- `node web-admin/tests/commercialBilling.test.js`
- `node web-admin/tests/realCrmRiskRegister.test.js`
- `node web-admin/tests/realCrmManualAcceptanceScript.test.js`
- `cd web-admin && npm run build`
