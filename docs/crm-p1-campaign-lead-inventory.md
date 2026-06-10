# P1.1.1 Campaign 与线索来源字段盘点

## 盘点结论

- 当前系统尚无独立 Campaign 对象、Campaign 主表、负责人、预算、状态、时间窗口或批次统计模型。
- 线索表已存在 `source`、`channel`、`campaign`、`utm_source`、`utm_medium`、`utm_campaign`、`utm_content`、`utm_term` 字段，其中 `source` 是当前列表筛选、导入和报表归因的主口径。
- `campaign` 当前是线索文本字段，不具备租户内唯一对象、启停状态、负责人范围、预算口径、渠道批次统计或转化归因闭环。
- 后端已有租户边界和负责人范围校验基础，但 Campaign 相关字段尚未进入统一查询、导入模板、报表过滤和编辑链路。
- 前端线索页和报表页围绕“来源”展开，已有部分渠道/活动字段映射痕迹，但没有 Campaign 管理页、详情页或下拉选择能力。

## 后端现状

### 数据库与模型

- `backend/saas-admin-api/src/main/resources/db/schema.sql` 的 `crm_lead` 表包含 `source` 必填字段，以及 `channel`、`campaign`、`utm_*` 可选归因字段，并已有 `(tenant_id, channel)` 索引。
- `backend/saas-admin-api/src/main/resources/db/crm_lead_attribution_schema_patch.sql` 为历史库补齐 `channel`、`campaign` 和 `utm_*` 字段。
- `backend/saas-admin-api/src/main/java/com/aicode/saas/module/crm/model/Lead.java` 已建模归因字段，并提供 `updateAttribution` 方法。
- 当前缺口：缺少 `crm_campaign` 主表、Campaign 与线索的结构化外键或兼容迁移字段、Campaign 状态和负责人索引、Campaign 审计对象类型。

### 线索查询与写入

- `TenantLeadService` 的分页查询支持 `keyword`、`status`、`source`、`ownerUserId`、视图范围、跟进范围和创建时间范围。
- `TenantLeadService` 的关键词搜索只覆盖 `name` 和 `source`，列表行当前只返回 `source`，未返回 `channel`、`campaign`、`utm_*`。
- `TenantLeadCommandService#createTenantLead` 可读取 `channel`、`campaign`、`utm*` 并写入线索，但 `updateTenantLead` 只更新 `name`、`source`、`phone`、`email` 和未转化状态。
- 当前缺口：Campaign 作为对象后，需要新增 `campaignId` 或兼容映射字段，并让列表、详情、创建、编辑、批量导入和转化归因统一返回结构化 Campaign 摘要。

### 导入模板与导入服务

- `TenantImportTemplateService` 的线索模板目前包含 `name`、`company`、`source`、`phone`、`email`、`ownerUserId`、`remark`。
- `TenantLeadImportService` 的 CSV 表头别名支持 `name`、`company`、`source`、`phone`、`email`、`ownerUserId`、`remark`，正式导入只写入基础字段和导入扩展信息。
- 线索页旧版导入弹窗已有 `channel`、`campaign`、`utm*` 映射 UI 字段，但后端线索导入服务未识别这些字段。
- 当前缺口：Campaign 对象建立后，导入模板应支持 `campaignCode/campaignName/channel/source/utm*` 的受控映射，并校验 Campaign 属于当前租户且处于可用范围。

### 报表与统计

- `TenantLeadService#tenantLeadQualitySummary` 以 `source` 聚合线索质量摘要，空值归为“未标注”。
- `TenantSourceConversionReportService` 以线索 `source` 串联客户、商机、赢单和赢单金额，普通成员按本人负责人范围收敛。
- `TenantReportMetricService` 的核心指标筛选口径包含 `leadSource`，通用字段白名单包含 `source`。
- `TenantReportFilterService` 规范化了 `source` 筛选，但报表中心 API 当前未把 `source` 参数透传到统一报表中心请求。
- 当前缺口：后续需要新增 Campaign 维度的线索数、客户数、商机数、赢单数、赢单金额、响应时效和来源质量分析，并明确 `source/channel/campaign/utmCampaign` 的层级关系。

### 权限与租户隔离

- 线索列表、质量摘要和重复检测使用登录态租户，并通过 `CrmDataScopeResolver` 按角色收敛负责人范围。
- 线索创建、编辑、删除、导入、分配、批量分配、自动分配和转客户入口均从登录态取得租户，不接受前端提交 `tenantId` 扩大范围。
- 来源转化报表按租户查询，普通成员只统计本人负责线索、客户和商机。
- 当前缺口：Campaign 管理需要新增权限点或复用受控 CRM 管理权限，并在 Campaign 列表、详情、下拉、创建编辑、启停和统计中统一执行租户与负责人范围校验。

## 前端现状

### 线索列表与表单

- `web-admin/src/views/TenantLeads.vue` 展示线索名称、来源、电话、邮箱、负责人、状态、最近跟进和未跟进天数。
- `web-admin/src/views/tenant-leads/LeadFilterToolbar.vue` 提供关键词、状态、来源、负责人、跟进范围和创建时间筛选，其中来源选项为固定文本。
- 新增线索弹窗只展示 `name`、`source`、`phone`、`email`，默认来源为“手动录入”。
- API 层 `createTenantLead` 已支持透传 `channel`、`campaign`、`utm*`，但页面表单没有录入入口；`updateTenantLead` 也未透传归因字段。
- 当前缺口：需要将来源文本筛选升级为 Campaign/渠道/来源组合筛选，并为创建编辑、详情展示和列表列配置补齐 Campaign 字段。

### 导入中心

- `TenantImportCenter.vue` 使用后端模板生成对象字段和可视化字段映射，当前线索模板来自后端字段白名单。
- 线索页旧版导入弹窗文案仍提示 `name,source,phone,email`，字段映射配置中已有 `channel`、`campaign`、`utm*`。
- 当前缺口：统一导入中心应成为主入口，线索归因字段和 Campaign 选择应由后端模板白名单驱动，旧版弹窗需与后端导入能力保持一致或逐步收敛。

### 报表入口

- `TenantRevenueReports.vue` 展示“来源转化报表”，按 `source` 统计线索、客户、商机、赢单和赢单金额，并可钻取到线索列表的 `source` 查询参数。
- `TenantReports.vue` 默认交叉分析使用客户 `source` 与生命周期维度。
- `TenantReportCenter.vue` 当前钻取上下文只保留指标或分布来源描述，不具备 Campaign 维度筛选。
- 当前缺口：Campaign 对象化后需要在收入报表、报表中心和线索钻取中支持 `campaignId`，并保留旧 `source` 路由参数兼容。

## 字段与口径关系

| 字段 | 当前含义 | 当前状态 | P1.1 后续建议 |
| --- | --- | --- | --- |
| `source` | 来源文本或来源字典编码 | 主筛选和主报表口径 | 保留为来源分类，作为 Campaign 的上层来源或历史兼容字段 |
| `channel` | 获客渠道 | 数据库和模型已存在，页面未完整打通 | 作为 Campaign 渠道或线索入站渠道，可筛选和统计 |
| `campaign` | 营销活动文本 | 数据库和模型已存在，无对象语义 | 迁移为 Campaign 对象展示名或历史冗余名 |
| `utm_campaign` | UTM 活动参数 | 数据库和模型已存在，未进入报表 | 作为外部参数留痕，不等同站内 Campaign 主键 |
| `status` | 线索状态 | `new/following/converted` | 需扩展培育阶段时避免与转化状态混用 |
| 最近跟进时间 | 跟进记录计算结果 | 列表和风险筛选使用 | 可作为 SLA 响应时效的基础数据之一 |

## 风险与约束

- 不能把前端 `campaign` 文本直接作为可信 Campaign 归属，后端必须按登录态租户校验 Campaign 对象。
- 不能删除或改写历史 `source/campaign/utm*` 字段，否则会破坏现有导入、报表和历史线索兼容。
- Campaign 统计不能只按前端筛选实现，必须由后端按租户、负责人范围和角色权限重新计算。
- Campaign 对象化不能承诺广告平台、外部营销自动化、邮件、短信、企微、钉钉、飞书、WhatsApp、微信或真实消息触达。
- 后续导出和报表错误信息不得输出敏感配置、连接串、本地路径或存储键。

## P1.1 后续可执行改造清单

1. P1.1.2 建立 `crm_campaign` 主表，字段包含租户、名称、编码、来源、渠道、负责人、预算金额、预算口径、状态、开始结束时间、备注、创建人和更新时间，并建立租户维度索引。
2. 新增 Campaign 模型、Mapper、服务和数据库结构测试，保留 `crm_lead.campaign` 文本字段作为历史兼容。
3. P1.1.3 提供 Campaign 创建、编辑、启停、列表、详情和下拉选择接口，服务端按登录态租户和负责人范围过滤。
4. P1.1.4 在线索表增加结构化 Campaign 关联字段或兼容映射策略，并新增培育阶段、评分、SLA 时间、无效原因和响应时效字段。
5. 补齐线索列表、详情、创建、编辑、导入和导出对 `channel/campaign/utm*` 的后端返回与校验，避免前端已有字段映射落空。
6. P1.1.5 增加 Campaign 前端管理页，覆盖列表、详情、创建编辑、启停、关联线索统计和转化结果。
7. P1.1.6 增强线索工作流，支持 Campaign 下拉、培育阶段、评分、SLA、无效原因和导入映射。
8. P1.1.7 增加权限和报表验证，覆盖普通成员、部门主管或管理员的 Campaign 列表、线索归因、来源质量分析和响应时效。

## 本轮验证点

- 本文档仅记录源码字段和业务口径，不包含密码、Token、密钥、证书、连接串或本地绝对路径。
- 本轮不修改 `application.yml` 默认激活 `dev` 的配置。
- 本轮不执行数据库清理、删除、重置、发布、部署或 Git 历史重写操作。
