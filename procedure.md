# CRM 深水区能力补齐执行步骤

> 本文件覆盖上一轮已完成的真实 CRM 高频能力目标，用于继续补齐更成熟 CRM 常见但当前仍偏弱的能力。本轮仍不接入真实支付，也不接入邮件、电话、短信、日历、企微、钉钉、飞书等外部沟通系统。

## 执行原则

- 每个步骤都必须产出可运行、可测试、可回退的增量能力。
- 后端能力优先补服务层测试，再补控制器、数据库结构和权限回归测试。
- 前端能力优先补 `web-admin/tests` 中的行为测试，再跑构建。
- 数据库结构改动必须同步更新 `backend/saas-admin-api/src/main/resources/db/schema.sql`，必要时新增受控补丁脚本。
- 已完成任务必须整体精简为一行高信号结果，可简要保留关键验收状态；不继续保留范围、建议文件、详细验证命令等执行展开内容。
- 连续执行多轮任务时，必须在本次连续执行范围全部完成并验证后统一提交一次代码；例如连续执行三轮时，三轮全部完成后只提交一次，不允许每完成一轮就提交一次。
- 如只执行单轮任务，则该轮完成并验证后再提交；提交前必须确认 `git status`，提交信息必须使用中文。
- 不主动读取 `.env`、凭据、密钥、Token 或证书文件。
- 涉及 Git 提交时，提交信息必须使用中文。
- 本轮不接入真实支付，也不实现真实外部消息、电话、邮件、日历或企业 IM 集成。

## 通用验证命令

- 后端窄范围测试：`mvn -f pom.xml -pl backend/saas-admin-api "-Dtest=测试类名" test`
- 后端全量测试：`mvn -f pom.xml -pl backend/saas-admin-api test`
- 前端单测：`node web-admin/tests/<name>.test.js`
- 前端构建：`cd web-admin && npm run build`

---

## 已完成任务

本次连续执行四轮已完成：8.1、8.2、8.3、8.4。

本次连续执行四轮已完成：8.5、1.1、1.2、1.3。

本次连续执行五轮已完成：1.4、1.5、2.1、2.2、2.3。

本次连续执行四轮已完成：2.4、2.5、5.1、5.2。

本次连续执行五轮已完成：5.3、5.4、5.5、4.1、4.2。

本次连续执行六轮已完成：4.3、4.4、4.5、6.1、6.2、6.3。

- 8.1 后端全量测试失败治理：已通过 785 个后端测试，修复默认 profile、审计脱敏、联系人导出和月初销售工作台日期边界问题。
- 8.2 前端全量行为测试和构建：已通过全部 `web-admin/tests/*.test.js` 和前端生产构建，保留 bundle 体积 warning 观察项。
- 8.3 准商业手工验收脚本：已新增准商业手工验收脚本，覆盖 CRM 核心流程、角色、预期结果和 No-Go 条件。
- 8.4 风险登记和发布边界更新：已补审批、工单、开放 API、自定义报表、移动外勤风险及 Go/Conditional Go/No-Go 边界。
- 8.5 演示数据和操作手册更新：已补演示审批定义种子、演示数据说明和手工验收脚本审批口径；验证 `DemoTenantSeedServiceTest` 与 `realCrmManualAcceptanceScript.test.js` 通过。
- 1.1 审批流数据模型：已新增审批定义、实例、节点、操作记录模型、Mapper、建表脚本和补丁脚本；验证 `DatabaseSchemaTest` 与 `TenantApprovalServiceTest` 通过。
- 1.2 报价审批：已将报价提交接入站内审批实例，审批通过确认报价、拒绝标记 rejected；验证 `TenantQuoteServiceTest` 与 `TenantApprovalServiceTest` 通过。
- 1.3 合同审批：已将合同创建接入 pending_approval 和站内审批，审批通过后 active、拒绝后 rejected；验证 `TenantContractServiceTest` 与 `TenantApprovalServiceTest` 通过。
- 1.4 折扣和金额阈值审批规则：已新增租户审批规则模型、Mapper、服务和阈值判断，并接入报价、合同自动审批口径；验证 `TenantApprovalRuleServiceTest`、`TenantQuoteServiceTest`、`TenantContractServiceTest` 通过。
- 1.5 审批中心页面：已新增租户审批中心路由、菜单、列表页和审批动作 API；验证 `tenantApprovalCenter.test.js` 与前端构建通过。
- 2.1 工单数据模型：已新增客户工单、工单处理记录和 SLA 规则模型、Mapper、建表脚本与补丁脚本；验证 `DatabaseSchemaTest`、`TenantTicketServiceTest` 通过。
- 2.2 工单流转：已支持工单创建、状态变更留痕、客户详情工单摘要和工单列表展示；验证 `TenantTicketServiceTest`、`TenantCustomerQueryServiceTest`、`tenantTickets.test.js` 通过。
- 2.3 SLA 和逾期风险：已新增工单 SLA 规则服务、工作台工单 SLA 风险输出和前端风险块；验证 `TenantTicketSlaServiceTest`、`TenantSalesWorkbenchQueryServiceTest`、`tenantTickets.test.js` 通过。
- 2.4 客户回访与满意度：已新增站内客户成功回访、满意度趋势、客户 360 回访展示和数据库脚本；验证 `TenantCustomerSuccessServiceTest`、`TenantCustomerQueryServiceTest`、`tenantCustomerSuccess.test.js` 通过。
- 2.5 客户成功看板：已新增续约风险、逾期工单、低满意度和待回访客户看板及菜单入口；验证 `TenantCustomerSuccessDashboardServiceTest`、`tenantCustomerSuccess.test.js`、前端构建通过。
- 5.1 对象布局配置：已新增对象布局模型、服务、接口、配置页和数据库脚本；验证 `TenantObjectLayoutServiceTest`、`DatabaseSchemaTest`、`tenantObjectLayout.test.js` 通过。
- 5.2 字段必填和显隐规则：已新增字段规则模型、服务、接口并接入客户和商机写入必填校验；验证 `TenantFieldRuleServiceTest`、`tenantObjectLayout.test.js`、前端构建通过。
- 5.3 行业模板：已新增四类行业模板、套用审计、后端接口和配置页模板展示；验证 `TenantIndustryTemplateServiceTest`、`DemoTenantSeedServiceTest`、`tenantCrmConfiguration.test.js` 通过。
- 5.4 列表视图配置增强：已支持列宽、排序、筛选条件和团队共享视图偏好保存；验证 `TenantUserViewPreferenceServiceTest`、`tenantViewPreferences.test.js` 通过。
- 5.5 表单配置管理页面：已在 CRM 配置页整合布局、字段规则和行业模板套用入口；验证 `tenantCrmConfiguration.test.js` 与前端构建通过。
- 4.1 报表视图保存：已新增个人/共享报表视图模型、服务、接口和报表中心展示；验证 `TenantReportViewServiceTest`、`tenantReports.test.js` 通过。
- 4.2 自定义指标配置：已新增自定义指标模型、字段白名单校验、服务接口和报表中心配置展示；验证 `TenantReportMetricServiceTest`、`TenantReportFilterServiceTest` 通过。
- 4.3 交叉分析表：已新增交叉分析矩阵服务、报表接口和前端 CSV 导出入口；验证 `TenantPivotReportServiceTest`、`tenantReports.test.js` 通过。
- 4.4 报表快照：已新增报表快照表、模型、服务、接口和生成审计；验证 `TenantReportSnapshotServiceTest`、`DatabaseSchemaTest` 通过。
- 4.5 目标偏差分析：已新增目标/实际/预测/缺口分析服务和报表中心展示；验证 `TenantGoalVarianceReportServiceTest`、`tenantReports.test.js` 通过。
- 6.1 客户层级关系：已新增 `parent_customer_id`、客户层级服务和客户详情集团层级展示；验证 `TenantCustomerHierarchyServiceTest`、`DatabaseSchemaTest` 通过。
- 6.2 客户关系图谱：已新增客户关系表、模型、服务、接口和客户 360 关系图谱展示；验证 `TenantCustomerRelationshipServiceTest`、`tenantCustomerRelationships.test.js` 通过。
- 6.3 联系人关系网络：已新增联系人关系表、模型、服务、接口和联系人决策链展示；验证 `TenantContactRelationshipServiceTest`、`tenantCustomerRelationships.test.js` 通过。

---

## 目标一：审批流与关键业务管控

目标：补齐报价、合同、折扣、客户转移和高风险批量操作的审批能力，让 CRM 不只是记录结果，也能管控关键业务过程。

### 1.1 `[x]` 审批流数据模型

已完成：新增审批定义、实例、节点、操作记录表与服务基础闭环；验证 `DatabaseSchemaTest`、`TenantApprovalServiceTest` 通过。

### 1.2 `[x]` 报价审批

已完成：报价提交生成站内审批实例，通过后 confirmed、拒绝后 rejected，并写入审批审计；验证 `TenantQuoteServiceTest`、`TenantApprovalServiceTest` 通过。

### 1.3 `[x]` 合同审批

已完成：合同创建进入 pending_approval，审批通过后 active、拒绝后 rejected；验证 `TenantContractServiceTest`、`TenantApprovalServiceTest` 通过。

### 1.4 `[x]` 折扣和金额阈值审批规则

已完成：新增租户审批规则表、阈值判断服务并接入报价和合同审批触发；验证 `TenantApprovalRuleServiceTest`、`TenantQuoteServiceTest`、`TenantContractServiceTest` 通过。

### 1.5 `[x]` 审批中心页面

已完成：新增审批中心页面、路由、菜单入口和审批动作 API；验证 `tenantApprovalCenter.test.js` 与 `npm run build` 通过。

---

## 目标二：售后服务与客户成功

目标：在销售 CRM 基础上补齐轻量售后和客户成功能力，覆盖工单、SLA、回访、满意度和续约健康度。

### 2.1 `[x]` 工单数据模型

已完成：新增客户工单、工单处理记录和 SLA 规则表及模型 Mapper；验证 `DatabaseSchemaTest`、`TenantTicketServiceTest` 通过。

### 2.2 `[x]` 工单流转

已完成：新增工单创建、状态变更留痕、客户详情未关闭工单摘要和最近工单展示；验证 `TenantTicketServiceTest`、`TenantCustomerQueryServiceTest`、`tenantTickets.test.js` 通过。

### 2.3 `[x]` SLA 和逾期风险

已完成：新增工单 SLA 规则服务和销售工作台工单 SLA 风险摘要；验证 `TenantTicketSlaServiceTest`、`TenantSalesWorkbenchQueryServiceTest`、`tenantTickets.test.js` 通过。

### 2.4 `[x]` 客户回访与满意度

已完成：新增客户成功回访、满意度趋势和客户 360 回访展示；验证 `TenantCustomerSuccessServiceTest`、`TenantCustomerQueryServiceTest`、`tenantCustomerSuccess.test.js` 通过。

### 2.5 `[x]` 客户成功看板

已完成：新增客户成功看板，覆盖续约风险、逾期工单、低满意度和待回访客户；验证 `TenantCustomerSuccessDashboardServiceTest`、`tenantCustomerSuccess.test.js` 与前端构建通过。

---

## 目标三：开放 API 与内部集成底座

目标：不接具体外部系统，但补齐准商业 SaaS 常见的开放接口、Webhook、接口密钥、调用审计和失败重试底座。

### 3.1 `[ ]` API Key 管理

**范围**
- 新增租户 API Key 表，存储哈希、名称、权限范围、状态、创建人和最近使用时间。
- 只在创建时返回明文 Key，后续不可再次查看。
- 平台和租户审计不得记录明文 Key。

**验证**
- `TenantApiKeyServiceTest`
- `ConsoleAuditDetailSanitizerTest`
- `node web-admin/tests/tenantDeveloperSettings.test.js`

### 3.2 `[ ]` 开放查询接口

**范围**
- 提供开放 API 查询线索、客户、联系人、商机、合同的分页接口。
- API Key 权限必须限定对象和读写范围。
- 返回字段遵守敏感信息脱敏和租户边界。

**验证**
- `OpenCrmApiControllerTest`
- `TenantDataScopeRegressionTest`

### 3.3 `[ ]` 开放写入接口

**范围**
- 提供开放 API 创建线索、创建客户、创建跟进记录和创建工单。
- 写入必须走现有服务，复用校验、审计、容量和自动化。
- 禁止开放接口绕过服务端租户和负责人规则。

**验证**
- `OpenCrmApiControllerTest`
- `TenantLeadCommandServiceTest`
- `TenantCustomerCommandServiceTest`

### 3.4 `[ ]` Webhook 订阅与投递日志

**范围**
- 新增 Webhook 订阅表和投递日志表。
- 支持事件：线索创建、客户创建、商机赢单、合同创建、工单关闭。
- 本轮只实现站内投递队列和日志，不要求真实外部系统可达。

**验证**
- `TenantWebhookServiceTest`
- `DatabaseSchemaTest`

### 3.5 `[ ]` 集成调用审计和限流

**范围**
- 记录 API Key 调用时间、路径、状态、耗时和脱敏错误。
- 支持按租户和 API Key 限流。
- 开发者设置页展示最近调用和失败原因。

**验证**
- `TenantApiUsageServiceTest`
- `OpenCrmApiControllerTest`
- `node web-admin/tests/tenantDeveloperSettings.test.js`

---

## 目标四：高级报表与自定义分析

目标：把固定报表升级为可保存视图、可自定义指标、可做交叉分析的轻量 BI 能力。

### 4.1 `[x]` 报表视图保存

已完成：新增个人/共享报表视图保存、查询接口和报表中心展示；验证 `TenantReportViewServiceTest`、`tenantReports.test.js` 通过。

### 4.2 `[x]` 自定义指标配置

已完成：新增自定义指标配置和字段白名单校验，支持报表中心配置展示；验证 `TenantReportMetricServiceTest`、`TenantReportFilterServiceTest` 通过。

### 4.3 `[x]` 交叉分析表

已完成：新增交叉分析矩阵服务、报表接口和前端 CSV 导出入口；验证 `TenantPivotReportServiceTest`、`tenantReports.test.js` 通过。

### 4.4 `[x]` 报表快照

已完成：新增报表快照表、模型、服务、接口和生成审计；验证 `TenantReportSnapshotServiceTest`、`DatabaseSchemaTest` 通过。

### 4.5 `[x]` 目标偏差分析

已完成：新增目标、实际、预测、缺口和偏差原因摘要；验证 `TenantGoalVarianceReportServiceTest`、`tenantReports.test.js` 通过。

---

## 目标五：对象配置、页面布局与业务模板

目标：让租户可以按行业和团队习惯配置字段、表单、布局、必填规则和业务模板，减少硬编码 CRM 流程。

### 5.1 `[x]` 对象布局配置

已完成：新增对象布局表、服务、接口和 CRM 配置页布局读取；验证 `TenantObjectLayoutServiceTest`、`DatabaseSchemaTest`、`tenantObjectLayout.test.js` 通过。

### 5.2 `[x]` 字段必填和显隐规则

已完成：新增字段规则表、服务、接口和客户/商机写入必填校验接入；验证 `TenantFieldRuleServiceTest`、`tenantObjectLayout.test.js` 与前端构建通过。

### 5.3 `[x]` 行业模板

已完成：预置四类行业模板并支持站内套用审计和配置页展示；验证 `TenantIndustryTemplateServiceTest`、`DemoTenantSeedServiceTest`、`tenantCrmConfiguration.test.js` 通过。

### 5.4 `[x]` 列表视图配置增强

已完成：列表视图偏好支持列宽、排序、筛选条件和团队共享保存；验证 `TenantUserViewPreferenceServiceTest`、`tenantViewPreferences.test.js` 通过。

### 5.5 `[x]` 表单配置管理页面

已完成：CRM 配置页整合对象布局、字段规则和行业模板套用入口；验证 `tenantCrmConfiguration.test.js` 与前端构建通过。

---

## 目标六：客户关系网络与集团客户

目标：补齐 B2B CRM 常见的母子公司、客户关系图谱、联系人关系和集团客户视图。

### 6.1 `[x]` 客户层级关系

已完成：客户表新增上级客户字段，客户详情展示上级、下级和同集团客户；验证 `TenantCustomerHierarchyServiceTest`、`DatabaseSchemaTest` 通过。

### 6.2 `[x]` 客户关系图谱

已完成：新增客户关系图谱表、服务、接口和客户 360 展示；验证 `TenantCustomerRelationshipServiceTest`、`tenantCustomerRelationships.test.js` 通过。

### 6.3 `[x]` 联系人关系网络

已完成：新增联系人关系网络表、服务、接口和联系人决策链展示，并支持合并迁移关系；验证 `TenantContactRelationshipServiceTest`、`tenantCustomerRelationships.test.js` 通过。

### 6.4 `[ ]` 集团客户汇总

**范围**
- 集团视图汇总下属客户的商机、合同、工单、回访和续约风险。
- 支持从集团客户跳转到子客户明细。
- 报表支持集团维度统计。

**验证**
- `TenantCustomerGroupReportServiceTest`
- `TenantCustomerQueryServiceTest`

### 6.5 `[ ]` 客户关系导入导出

**范围**
- 支持客户层级和客户关系 CSV 导入预览。
- 支持关系错误下载，例如引用客户不存在、关系循环。
- 导入关系写入审计。

**验证**
- `TenantCustomerRelationshipImportServiceTest`
- `node web-admin/tests/tenantImportPreview.test.js`

---

## 目标七：移动外勤与拜访管理

目标：在不做原生 App 的前提下，补齐 Web 移动端外勤销售常用的拜访、签到、照片附件和附近客户能力。

### 7.1 `[ ]` 拜访计划

**范围**
- 新增拜访计划表，绑定客户、联系人、负责人、计划时间、目的和状态。
- 工作台展示今日拜访和逾期拜访。
- 拜访计划可从客户详情创建。

**验证**
- `TenantVisitPlanServiceTest`
- `TenantSalesWorkbenchQueryServiceTest`
- `node web-admin/tests/mobileSalesWorkbenchLayout.test.js`

### 7.2 `[ ]` 拜访签到

**范围**
- 支持移动 Web 提交签到时间、位置文本、备注和附件元数据。
- 不强依赖真实地图服务；位置可以先保存文本和经纬度字段。
- 签到记录进入客户时间线。

**验证**
- `TenantVisitCheckinServiceTest`
- `TenantCustomerQueryServiceTest`
- `node web-admin/tests/tenantVisitManagement.test.js`

### 7.3 `[ ]` 拜访结果和下一步动作

**范围**
- 拜访完成时填写结果、客户反馈、下一步动作和下次跟进时间。
- 可自动创建跟进任务或商机。
- 拜访结果进入客户 360 和成员过程统计。

**验证**
- `TenantVisitResultServiceTest`
- `TenantFollowTaskCommandServiceTest`
- `TenantBossDashboardQueryServiceTest`

### 7.4 `[ ]` 附近客户和路线清单

**范围**
- 客户支持地址和经纬度字段。
- 在不接地图服务前提下，提供按地区、距离字段和拜访日期筛选的路线清单。
- 移动端展示今日路线卡片。

**验证**
- `TenantVisitRouteServiceTest`
- `node web-admin/tests/tenantVisitManagement.test.js`

### 7.5 `[ ]` 移动端离线草稿

**范围**
- 前端支持拜访记录、跟进记录和客户备注本地草稿。
- 网络恢复或用户确认后再提交。
- 草稿不存敏感 Token，不写入服务端日志。

**验证**
- `node web-admin/tests/mobileDrafts.test.js`
- `cd web-admin && npm run build`

---

## 目标八：准商业稳定性与验收收口

目标：把功能完成状态推进到可交付状态，优先关闭全量测试、回归矩阵、发布材料和风险登记。

### 8.1 `[x]` 后端全量测试失败治理

已完成：后端全量测试通过，修复默认 dev profile、审计脱敏断言、联系人导出字段和月初销售工作台日期边界问题；验证 `mvn -f pom.xml -pl backend/saas-admin-api test` 通过，785 个测试、0 失败、6 个跳过。

### 8.2 `[x]` 前端全量行为测试和构建

已完成：`web-admin/tests/*.test.js` 全部通过，`npm run build` 成功；保留 webpack 体积 warning 观察项，`app` 入口约 1.57 MiB。

### 8.3 `[x]` 准商业手工验收脚本

已完成：新增 `docs/real-crm-manual-acceptance-script.md`，覆盖线索、客户、商机、报价、合同、工单、报表、自动化和权限验收，并补敏感信息静态测试。

### 8.4 `[x]` 风险登记和发布边界更新

已完成：更新风险登记和准商业验收清单，补审批、工单、开放 API、自定义报表、移动外勤风险及 Go/Conditional Go/No-Go 发布边界。

### 8.5 `[x]` 演示数据和操作手册更新

已完成：补演示审批定义种子、演示数据说明和操作手册审批口径，明确工单、客户关系、拜访、报表视图样例不承诺外部服务接入；验证 `DemoTenantSeedServiceTest` 和 `realCrmManualAcceptanceScript.test.js` 通过。

---

## 本轮暂缓范围

- 真实支付、真实退款、真实收款对账。
- 真实邮件发送、邮件同步、电话外呼、短信、日历同步。
- 企微、钉钉、飞书、WhatsApp、微信等外部 IM 集成。
- 原生移动 App。
- 生产部署、公共仓库发布、镜像推送。

## 建议执行顺序

1. 目标八：准商业稳定性与验收收口。
2. 目标一：审批流与关键业务管控。
3. 目标二：售后服务与客户成功。
4. 目标五：对象配置、页面布局与业务模板。
5. 目标四：高级报表与自定义分析。
6. 目标六：客户关系网络与集团客户。
7. 目标七：移动外勤与拜访管理。
8. 目标三：开放 API 与内部集成底座。
