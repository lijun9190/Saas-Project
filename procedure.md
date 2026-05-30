# 真实 CRM 高频能力增强执行步骤

> 本文件覆盖上一轮八大目标执行单，用于把项目从“轻量 CRM 可试用/可演示”推进到“不接真实支付的准商业 CRM”。本轮明确暂缓外部沟通集成：邮件、电话、日历、企微、钉钉、飞书等真实外部系统不纳入本轮目标。

## 执行原则

- 每个步骤都必须产出可运行、可测试、可回退的增量能力。
- 后端能力优先补服务层测试，再补控制器、数据库结构和权限回归测试。
- 前端能力优先补 `web-admin/tests` 中的行为测试，再跑构建。
- 数据库结构改动必须同步更新 `backend/saas-admin-api/src/main/resources/db/schema.sql`，必要时新增受控补丁脚本。
- 已完成任务必须整体精简为一行高信号结果，可简要保留关键验收状态；不继续保留范围、建议文件、详细验证命令等执行展开内容。
- 不主动读取 `.env`、凭据、密钥、Token 或证书文件。
- 涉及 Git 提交时，提交信息必须使用中文。
- 本轮不接入真实支付，也不实现真实外部消息、电话、邮件、日历或企业 IM 集成。

## 通用验证命令

- 后端窄范围测试：`mvn -f pom.xml -pl backend/saas-admin-api "-Dtest=测试类名" test`
- 后端全量测试：`mvn -f pom.xml -pl backend/saas-admin-api test`
- 前端单测：`node web-admin/tests/<name>.test.js`
- 前端构建：`cd web-admin && npm run build`

---

## 目标一：客户 360 与客户生命周期

目标：让客户详情从“资料+时间线”升级为可支撑销售日常经营的客户全景，覆盖画像、生命周期、决策链、健康度和重复客户治理。

### 1.1 `[x]` 扩展客户画像字段

- 已贯通客户画像字段的数据库、后端读写导出和前端展示维护；窄范围后端测试、客户页测试和前端构建已通过。

### 1.2 `[x]` 客户生命周期状态流转

- 已贯通客户生命周期状态、变更历史、时间线筛选和手动调整审计；生命周期、客户命令/查询和客户页测试已通过。

### 1.3 `[x]` 联系人决策链增强

- 已扩展联系人决策链字段并贯通后端读写、导入导出和客户详情维护；联系人命令/查询、库表和客户页测试已通过。

### 1.4 `[x]` 客户重复识别与合并

- 已支持客户重复识别、合并迁移关联对象与标签、合并审计/时间线和客户页治理入口；客户合并/查询服务测试和客户页测试已通过。

### 1.5 `[ ]` 客户 360 详情页重构

**范围**
- 客户详情聚合：画像、生命周期、联系人决策链、最近沟通、待办、商机、业务记录、附件、标签、评分、时间线。
- 增加详情页分区筛选和一键创建跟进、商机、业务记录入口。
- 普通成员仍只能查看本人或数据范围内客户。

**验证**
- `TenantCustomerQueryServiceTest`
- `TenantFollowTaskCommandServiceTest`
- `TenantOpportunityCommandServiceTest`
- `node web-admin/tests/tenantCustomerContacts.test.js`
- `cd web-admin && npm run build`

---

## 目标二：产品、报价与合同闭环

目标：补齐真实 CRM 高频成交链路，让商机能从产品明细、报价、合同到业务记录形成可追踪闭环。仍不接入真实收款和支付。

### 2.1 `[ ]` 产品/服务目录

**范围**
- 新增产品/服务表：名称、编码、类型、标准价、单位、状态、说明。
- 提供租户级产品列表、新增、编辑、停用接口。
- 前端新增产品目录页面或在 CRM 设置中提供管理入口。

**验证**
- `DatabaseSchemaTest`
- `TenantProductServiceTest`
- `node web-admin/tests/tenantProductCatalog.test.js`

### 2.2 `[ ]` 商机产品明细

**范围**
- 新增商机明细表：商机、产品、数量、单价、折扣、金额。
- 商机金额可由明细汇总，也允许无明细时保留手工金额。
- 商机详情展示产品明细和汇总金额。

**验证**
- `TenantOpportunityLineItemServiceTest`
- `TenantOpportunityCommandServiceTest`
- `TenantOpportunityQueryServiceTest`
- `node web-admin/tests/tenantOpportunities.test.js`

### 2.3 `[ ]` 报价单最小闭环

**范围**
- 新增报价单表和报价明细表。
- 支持从商机生成报价、保存草稿、提交、确认、作废、复制新版本。
- 报价单状态变化写入商机时间线和审计。

**验证**
- `TenantQuoteServiceTest`
- `TenantOpportunityQueryServiceTest`
- `node web-admin/tests/tenantQuotes.test.js`

### 2.4 `[ ]` 合同记录最小闭环

**范围**
- 新增合同表，或将现有客户业务记录升级为合同记录：合同编号、客户、商机、报价、金额、签约日期、生效日期、到期日期、状态。
- 支持从赢单商机生成合同，合同反向进入客户 360。
- 合同不触发真实支付，仅用于 CRM 经营记录。

**验证**
- `TenantContractServiceTest`
- `TenantCustomerBusinessRecordServiceTest`
- `TenantCustomerQueryServiceTest`
- `node web-admin/tests/tenantContracts.test.js`

### 2.5 `[ ]` 合同到期与续约商机

**范围**
- 合同到期前生成续约提醒和可选续约商机。
- 销售工作台展示即将到期合同和续约机会。
- 支持按租户配置到期提醒天数。

**验证**
- `TenantContractRenewalServiceTest`
- `TenantSalesWorkbenchQueryServiceTest`
- `TenantNotificationDigestServiceTest`

---

## 目标三：销售漏斗、预测与过程管理深化

目标：让商机管理从“阶段推进”升级为可解释、可追踪、可预测的销售过程管理。

### 3.1 `[ ]` 阶段停留分析和销售周期

**范围**
- 基于商机阶段历史计算每个阶段停留天数、总销售周期、超期阶段。
- 商机详情、工作台和报表展示阶段停留风险。
- 自定义阶段继续复用租户销售流程配置。

**验证**
- `TenantOpportunityStageAnalyticsServiceTest`
- `TenantSalesWorkbenchQueryServiceTest`
- `TenantBossDashboardQueryServiceTest`

### 3.2 `[ ]` 赢率配置和预测金额统一

**范围**
- 统一销售流程阶段赢率、商机预测金额和收入预测服务口径。
- 支持租户按阶段配置赢率，报表和工作台使用同一套计算。
- 防止前端伪造赢率或预测金额。

**验证**
- `TenantSalesProcessServiceTest`
- `TenantRevenueForecastServiceTest`
- `TenantSalesWorkbenchQueryServiceTest`

### 3.3 `[ ]` 输单复盘增强

**范围**
- 输单时必填输单原因、竞争对手、复盘说明和下一步建议。
- 老板看板增加输单原因、竞争对手和金额分布。
- 支持按成员、阶段、来源筛选输单复盘。

**验证**
- `TenantOpportunityCommandServiceTest`
- `TenantBossDashboardQueryServiceTest`
- `node web-admin/tests/tenantOpportunities.test.js`

### 3.4 `[ ]` 商机批量操作

**范围**
- 支持批量分配商机负责人、批量改阶段、批量关闭无效商机。
- 所有批量操作必须校验租户、数据范围和目标成员有效性。
- 批量操作写入审计和商机阶段历史。

**验证**
- `TenantOpportunityBulkOperationServiceTest`
- `TenantDataScopeRegressionTest`
- `node web-admin/tests/tenantOpportunities.test.js`

### 3.5 `[ ]` 销售目标按周期管理

**范围**
- 将成员销售目标从月度扩展为月度、季度、年度。
- 工作台和报表按周期展示目标、完成、缺口和预测达成。
- 普通成员只能查看本人目标，主管按数据范围查看团队目标。

**验证**
- `TenantMemberSalesTargetServiceTest`
- `TenantBossDashboardQueryServiceTest`
- `TenantRevenueForecastServiceTest`

---

## 目标四：报表中心图表化与钻取

目标：把当前摘要型报表升级为可用于经营复盘的图表化、可钻取报表中心。

### 4.1 `[ ]` 报表统一查询模型

**范围**
- 统一报表时间范围、成员范围、部门范围、来源、阶段和客户类型筛选参数。
- 后端所有报表接口复用统一范围解析和数据权限收敛。
- 前端报表中心使用统一筛选栏。

**验证**
- `TenantReportFilterServiceTest`
- `TenantDataScopeRegressionTest`
- `node web-admin/tests/tenantReports.test.js`

### 4.2 `[ ]` 销售漏斗钻取

**范围**
- 漏斗图支持点击阶段查看商机明细。
- 明细列表支持导出，导出继续受套餐权益和数据范围控制。
- 钻取结果展示阶段金额、数量、平均停留天数。

**验证**
- `TenantFunnelReportServiceTest`
- `PlanEntitlementServiceTest`
- `node web-admin/tests/tenantReports.test.js`

### 4.3 `[ ]` 销售趋势图表

**范围**
- 增加新增线索、新增客户、新增商机、赢单金额、完成跟进趋势。
- 支持日、周、月粒度。
- 图表下方提供明细钻取入口。

**验证**
- `TenantSalesTrendReportServiceTest`
- `node web-admin/tests/tenantReports.test.js`

### 4.4 `[ ]` 成员业绩钻取

**范围**
- 成员排行支持点击成员查看线索、客户、商机、跟进和赢单明细。
- 主管按部门数据范围查看下属，普通成员只能看本人。
- 展示目标完成率和过程指标。

**验证**
- `TenantTeamReportServiceTest`
- `TenantDataScopeRegressionTest`
- `node web-admin/tests/tenantReports.test.js`

### 4.5 `[ ]` 报表导出与口径说明

**范围**
- 报表导出增加脱敏口径、筛选条件、生成时间和操作人。
- 每个核心报表展示“指标口径”说明，避免经营复盘时口径不清。
- 导出写入租户审计。

**验证**
- `ConsoleCsvExporterTest`
- `TenantReportExportServiceTest`
- `node web-admin/tests/csvDownload.test.js`

---

## 目标五：数据迁移、导入与数据质量治理

目标：提升真实客户从 Excel 或旧系统迁移到本 CRM 的成功率，降低重复、脏数据和导入失败成本。

### 5.1 `[ ]` 客户、联系人、商机导入预览

**范围**
- 复用线索导入预览模式，新增客户、联系人、商机 CSV 导入预览。
- 预览只解析和校验，不写数据库、不消耗容量、不写导入审计。
- 返回新增、冲突、错误、跳过、字段识别摘要。

**验证**
- `TenantCustomerImportExportServiceTest`
- `TenantContactImportExportServiceTest`
- `TenantOpportunityImportExportServiceTest`
- `node web-admin/tests/tenantImportPreview.test.js`

### 5.2 `[ ]` 导入字段映射模板

**范围**
- 支持保存租户级字段映射模板。
- 线索、客户、联系人、商机导入都可选择模板。
- 模板只能在当前租户内使用，普通成员按权限限制管理。

**验证**
- `TenantImportMappingTemplateServiceTest`
- `TenantDataScopeRegressionTest`
- `node web-admin/tests/tenantImportPreview.test.js`

### 5.3 `[ ]` 逐行错误下载

**范围**
- 导入预览和正式导入返回逐行错误。
- 前端支持下载错误行 CSV，包含原始行号、错误原因和建议处理。
- 敏感字段不得在错误日志中额外扩散。

**验证**
- `TenantLeadImportExportServiceTest`
- `TenantCustomerImportExportServiceTest`
- `node web-admin/tests/csvDownload.test.js`

### 5.4 `[ ]` 批量更新和批量清洗

**范围**
- 支持批量更新客户负责人、客户生命周期、客户优先级、标签。
- 支持批量清洗手机号、邮箱、空白字符和重复标签。
- 所有批量动作写入审计，并受数据范围限制。

**验证**
- `TenantBulkOperationServiceTest`
- `TenantCustomerCommandServiceTest`
- `TenantDataScopeRegressionTest`

### 5.5 `[ ]` 数据质量仪表盘

**范围**
- 展示重复线索、重复客户、缺联系人客户、长期未跟进客户、无负责人对象、无下次跟进商机等质量指标。
- 每个指标可跳转到对应筛选结果。
- 支持管理员一键生成治理任务。

**验证**
- `TenantDataQualityServiceTest`
- `TenantSalesWorkbenchQueryServiceTest`
- `node web-admin/tests/tenantDataQuality.test.js`

---

## 目标六：自动化规则与提醒频控增强

目标：在不接外部系统的前提下，把站内自动化和提醒能力做成可配置、可解释、可控频率的内部自动化。

### 6.1 `[ ]` 自动化触发器扩展

**范围**
- 新增触发器：客户生命周期变化、客户长期未跟进、合同即将到期、商机预计成交临近、任务逾期、客户评分变化。
- 每类触发器必须有明确条件配置和租户边界。
- 自动化执行日志记录触发对象、命中条件和动作结果。

**验证**
- `TenantAutomationExecutionServiceTest`
- `TenantAutomationServiceTest`
- `TenantNotificationServiceTest`

### 6.2 `[ ]` 自动化条件构建器

**范围**
- 支持常见条件：客户优先级、生命周期、来源、标签、负责人、金额区间、阶段、未跟进天数。
- 后端使用白名单字段解析条件，禁止任意 SQL 或任意字段注入。
- 前端以表单方式配置条件，不要求用户手写 JSON。

**验证**
- `TenantAutomationConditionServiceTest`
- `TenantAutomationServiceTest`
- `node web-admin/tests/tenantAutomationRules.test.js`

### 6.3 `[ ]` 自动化动作扩展

**范围**
- 新增动作：创建站内通知、创建跟进任务、打标签、改生命周期、分配负责人、创建续约商机。
- 每个动作都复用已有服务，保持审计和数据权限一致。
- 动作失败必须写入执行日志，不影响其他规则继续执行。

**验证**
- `TenantAutomationExecutionServiceTest`
- `TenantTagServiceTest`
- `TenantFollowTaskCommandServiceTest`

### 6.4 `[ ]` 提醒频率控制

**范围**
- 支持按规则、对象和接收人设置重复保护窗口。
- 避免同一任务、同一客户、同一商机短时间内重复通知或重复建任务。
- 工作台展示最近跳过原因，便于管理员排查。

**验证**
- `TenantAutomationExecutionServiceTest`
- `TenantNotificationServiceTest`
- `TenantFollowTaskGenerationServiceTest`

### 6.5 `[ ]` 自动化试运行和影响预估

**范围**
- 每条规则保存前支持试运行，返回预计命中对象数、预计动作数和跳过原因。
- 试运行不写业务数据，只写必要的脱敏操作审计。
- 前端规则编辑页展示试运行结果。

**验证**
- `TenantAutomationServiceTest`
- `TenantAutomationExecutionServiceTest`
- `node web-admin/tests/tenantAutomationRules.test.js`

---

## 目标七：组织权限、协作与审计深化

目标：补齐准商业 CRM 必需的团队协作和权限边界，让部门、主管、共享、交接和审计更加可控。

### 7.1 `[ ]` 部门主管视图完善

**范围**
- 明确部门主管可见本人、本部门和下级部门成员数据。
- 成员、客户、线索、商机、任务、报表统一使用同一数据范围解析。
- 老板看板和报表中心补部门筛选。

**验证**
- `CrmDataScopeResolverTest`
- `TenantDataScopeRegressionTest`
- `TenantBossDashboardQueryServiceTest`

### 7.2 `[ ]` 客户共享与协作人

**范围**
- 新增客户协作人表，支持客户负责人外的协作成员查看或跟进客户。
- 协作人权限不等于负责人权限，不能随意转移或删除客户。
- 客户详情展示负责人和协作人。

**验证**
- `TenantCustomerCollaboratorServiceTest`
- `TenantCustomerQueryServiceTest`
- `TenantDataScopeRegressionTest`

### 7.3 `[ ]` 离职交接流程

**范围**
- 停用成员前提示其名下线索、客户、商机、任务数量。
- 支持选择接收人后执行交接，再停用成员。
- 交接批次、对象数量和操作者写入审计。

**验证**
- `TenantMemberServiceTest`
- `TenantHandoverServiceTest`
- `node web-admin/tests/tenantMembers.test.js`

### 7.4 `[ ]` 字段级敏感信息展示控制

**范围**
- 对手机号、邮箱、联系人信息支持按角色脱敏展示。
- 导出时继续遵守权限和脱敏口径。
- 审计日志不得记录完整敏感联系方式。

**验证**
- `TenantCustomerQueryServiceTest`
- `TenantLeadServiceTest`
- `ConsoleAuditDetailSanitizerTest`
- `node web-admin/tests/tenantRolePermissions.test.js`

### 7.5 `[ ]` 高风险操作审计细化

**范围**
- 客户合并、客户删除、批量交接、批量更新、合同作废、报价作废等高风险动作写入结构化审计。
- 平台和租户审计查询支持对象类型、对象 ID、操作者和时间筛选。
- 前端展示审计详情时脱敏敏感字段。

**验证**
- `PlatformAuditWriterTest`
- `PlatformAuditLogQueryServiceTest`
- `TenantAuditLogQueryServiceTest`

---

## 目标八：前端体验、移动适配与发布验收

目标：补齐真实销售日常使用体验，降低页面分散、移动端不可用和发布验收不可复现的问题。

### 8.1 `[ ]` 移动端销售工作台适配

**范围**
- 销售工作台、客户详情、线索列表、商机详情和今日待办适配手机宽度。
- 移动端优先展示今日任务、逾期提醒、重点客户、最近客户和快捷跟进。
- 不新增原生 App，仅做 Web 响应式适配。

**验证**
- `node web-admin/tests/mobileSalesWorkbenchLayout.test.js`
- `cd web-admin && npm run build`

### 8.2 `[ ]` 快捷跟进入口

**范围**
- 在线索、客户、商机列表和详情中提供统一快捷跟进入口。
- 跟进保存后可选择创建下次跟进任务。
- 跟进记录进入对应对象时间线。

**验证**
- `TenantLeadFollowServiceTest`
- `TenantCustomerCommunicationServiceTest`
- `TenantFollowTaskCommandServiceTest`
- `node web-admin/tests/tenantQuickFollow.test.js`

### 8.3 `[ ]` 全局搜索

**范围**
- 支持按关键词搜索线索、客户、联系人、商机、合同和报价。
- 搜索结果按数据范围收敛，普通成员不能搜到无权限数据。
- 前端顶部提供全局搜索入口和分类跳转。

**验证**
- `TenantGlobalSearchServiceTest`
- `TenantDataScopeRegressionTest`
- `node web-admin/tests/tenantGlobalSearch.test.js`

### 8.4 `[ ]` 空状态、引导和演示数据升级

**范围**
- 关键页面补真实业务空状态和下一步动作入口。
- 三类演示租户补产品、报价、合同、生命周期、报表和数据质量样例。
- 不在文案中承诺真实支付或真实外部消息能力。

**验证**
- `DemoTenantSeedServiceTest`
- `node web-admin/tests/tenantProductizationApi.test.js`
- `cd web-admin && npm run build`

### 8.5 `[ ]` 准商业验收清单

**范围**
- 新增本轮验收文档，覆盖客户 360、报价合同、报表钻取、数据迁移、自动化、权限协作和移动适配。
- 列出明确 No-Go：租户隔离失败、数据范围绕过、敏感信息泄露、关键写入无审计、导入破坏数据。
- 明确暂缓项：真实支付、真实邮件、电话、日历、企微、钉钉、飞书。

**建议文件**
- `docs/real-crm-commercial-readiness-checklist.md`
- `docs/real-crm-risk-register.md`

**验证**
- 文档审阅
- 后端全量测试
- 前端构建

---

## 本轮暂缓范围

- 真实支付、真实退款、真实收款对账。
- 真实邮件发送、邮件同步、电话外呼、短信、日历同步。
- 企微、钉钉、飞书、WhatsApp、微信等外部 IM 集成。
- 原生移动 App。
- 生产部署、公共仓库发布、镜像推送。

## 建议执行顺序

1. 目标一：客户 360 与客户生命周期。
2. 目标二：产品、报价与合同闭环。
3. 目标五：数据迁移、导入与数据质量治理。
4. 目标四：报表中心图表化与钻取。
5. 目标六：自动化规则与提醒频控增强。
6. 目标七：组织权限、协作与审计深化。
7. 目标三：销售漏斗、预测与过程管理深化。
8. 目标八：前端体验、移动适配与发布验收。
