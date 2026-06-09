# CRM P0.1 高频 ID 输入入口盘点

盘点日期：2026-06-09

## 盘点范围

- 覆盖目录：`web-admin/src/views/`、`web-admin/src/api/tenant.js`、`web-admin/tests/`。
- 覆盖关键词：`ownerUserId`、`customerId`、`opportunityId`、`contractId`、`ticketId`、`leadId`、`handoffId`、`jobId`、`quoteId`。
- 判定口径：只把需要用户手工输入或记忆内部编号的入口列为改造对象；路由跳转、表格展示、后端返回上下文编号和已由列表选择产生的编号单独标注。

## 直接输入入口清单

| 对象类型 | 优先级 | 位置 | 当前入口 | 后续改造建议 |
| --- | --- | --- | --- | --- |
| 成员/负责人 | 高 | `web-admin/src/views/TenantCustomers.vue:234` | 客户新增/编辑表单使用 `ownerUserId` 数字输入，校验提示要求输入负责人 ID。 | P0.1.5 首批改为成员选择器，选项必须来自 P0.1.3 的可分配成员数据源。 |
| 成员/负责人 | 高 | `web-admin/src/views/tenant-customers/CustomerOwnershipActions.vue:7` | 客户转移弹窗使用 `toOwnerUserId` 数字输入。 | P0.1.5 首批改为接收人选择器，并在后端继续校验转移权限和数据范围。 |
| 成员/负责人 | 高 | `web-admin/src/views/TenantCustomerSuccess.vue:12` | 客户成功工作台负责人筛选使用用户 ID 文本输入。 | P0.1.5 改为可清空成员筛选器，普通成员只展示自身或允许协作范围。 |
| 成员/负责人 | 高 | `web-admin/src/views/TenantCustomerSuccess.vue:91` | 客户交接清单的原负责人、接收人均要求输入用户 ID。 | P0.1.5 改为成员选择器，并区分转出范围与可接收范围。 |
| 交接批次 | 高 | `web-admin/src/views/TenantCustomerSuccess.vue:113` | 交接确认/退回需要手工输入 `handoffId` 批次 ID。 | P0.1.6 改为待复核交接批次选择器，结果按登录态和复核权限过滤。 |
| 成员/部门 | 高 | `web-admin/src/views/TenantReportCenter.vue:28` | 报表中心负责人、部门筛选使用 `ownerUserId`、`departmentId` 文本输入。 | P0.1.5/P0.1.6 改为成员和部门选择器，报表导出继续由后端按权限收敛。 |
| 商机 | 高 | `web-admin/src/views/TenantCustomers.vue:649` | 客户详情业务记录需要手工输入 `opportunityId`。 | P0.1.6 首批改为当前客户可见商机选择器，后端仍校验商机属于当前客户。 |
| 客户 | 中 | `web-admin/src/views/TenantCustomers.vue:308` | 客户关系导入示例要求 CSV 填写来源客户 ID、目标客户 ID。 | P0.1.6 后置为可视化关系选择或导入映射校验增强，优先保留导入预检错误提示。 |
| 成员/负责人 | 中 | `web-admin/src/views/TenantLeadForms.vue:56` | 线索表单默认负责人使用数字输入。 | P0.1.5 后置改为成员选择器，默认负责人必须属于当前租户 active 成员。 |
| 成员/部门 | 中 | `web-admin/src/views/TenantBusinessGoals.vue:79` | 经营目标按部门/负责人维度时直接输入部门 ID、负责人 ID。 | P0.1.5 后置改为部门和成员选择器，目标写入继续由后端鉴权。 |
| 成员/负责人 | 低 | `web-admin/src/views/TenantAutomationRules.vue:135` | 自动化规则条件里的负责人筛选直接输入 `ownerUserId`。 | P0.1.5 后置改为成员条件选择器，兼容规则 JSON 存量结构。 |

## 已具备选择器但需统一数据源的入口

| 对象类型 | 位置 | 当前状态 | 后续要求 |
| --- | --- | --- | --- |
| 线索负责人 | `web-admin/src/views/tenant-leads/LeadFilterToolbar.vue:39`、`web-admin/src/views/TenantLeads.vue:347` | 筛选和分配均已是负责人下拉。 | P0.1.3 统一为可分配成员数据源，并补普通成员/主管/管理员范围验证。 |
| 商机客户 | `web-admin/src/views/TenantOpportunities.vue:107` | 新增商机客户已是 `el-select`。 | P0.1.4 统一客户搜索接口，避免一次性加载超量客户并确保数据范围过滤。 |
| 商机负责人 | `web-admin/src/views/TenantOpportunities.vue:191` | 批量分配商机已是成员下拉。 | P0.1.3 统一为可分配成员数据源，提交后后端逐条校验商机权限。 |
| 跟进任务负责人 | `web-admin/src/views/SalesWorkbench.vue:373` | 新增跟进任务已是成员下拉。 | P0.1.3 复用成员选择源，保持当前工作台体验。 |

## 上下文编号入口

| 对象类型 | 位置 | 当前状态 | 处理结论 |
| --- | --- | --- | --- |
| 导入批次 | `web-admin/src/views/TenantImportCenter.vue:102` | `jobId` 来自预检结果按钮，不需要用户输入。 | P0.1.4 仍需提供导入批次搜索能力，服务于后续批次详情、回滚预览和治理入口。 |
| 报价/合同 | `web-admin/src/views/TenantOpportunities.vue:785` | 报价和合同操作来自商机行上下文，不需要用户输入 `quoteId` 或 `contractId`。 | P0.1.4 需提供报价、合同搜索接口，供审批、报表钻取和后续选择器复用。 |
| 工单 | `web-admin/src/views/TenantCustomers.vue:536`、`web-admin/src/views/SalesWorkbench.vue:879` | 当前主要展示和按行流转工单，未发现独立工单创建表单。 | P0.1.4 需覆盖工单搜索；若后续补创建入口，客户和负责人字段必须直接使用选择器。 |
| 客户/工单路由 | `web-admin/src/views/TenantCustomers.vue:1535`、`web-admin/src/views/SalesWorkbench.vue:879` | `customerId`、`ticketId` 由页面跳转传递。 | 不作为手工输入改造对象，但目标页面必须继续按后端权限重新加载。 |

## P0.1.2 拆分建议

- P0.1.3 成员数据源：覆盖 active 成员、部门成员、可分配成员和部门列表，优先服务客户负责人、客户转移、客户成功交接、报表筛选、线索/商机分配。
- P0.1.4 CRM 对象数据源：覆盖客户、线索、商机、合同、工单、报价、导入批次和交接批次搜索，接口必须按租户、角色和数据范围过滤。
- P0.1.5 负责人输入替换：首批改客户新增/编辑、客户转移、客户成功筛选、客户交接和报表负责人/部门筛选；线索表单、经营目标、自动化规则后置。
- P0.1.6 业务对象输入替换：首批改客户详情业务记录的商机选择和交接批次选择；客户关系导入、报价合同、工单和导入批次入口随对象搜索能力后置接入。
- P0.1.7 权限回归：至少覆盖普通成员、部门主管、租户管理员，验证伪造 ID 不能越权读取或写入。
