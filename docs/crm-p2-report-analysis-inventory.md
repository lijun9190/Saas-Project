# CRM P2.1 报表与分析现状盘点

## 盘点结论

P2.1 不是从零开始。当前系统已经具备报表中心、经营报表、团队报表、老板看板、经营目标、保存视图、自定义指标、交叉分析、手工快照、钻取明细和导出审计的基础版本。

后续 P2.1 的重点应放在四类增强：保存视图模型完整化、报表分析能力服务端化、导出任务持久化、销售过程指标口径统一。权限与数据范围已经有部分后端兜底，但时间范围、部门范围、页面金额展示和导出任务存储仍需要在后续步骤继续收紧。

## 后端现状

### 控制器入口

- `backend/saas-admin-api/src/main/java/com/aicode/saas/api/TenantConsoleController.java`
  - `/crm/reports/filters`：返回服务端规范化筛选模型。
  - `/crm/reports/center/{reportType}`：统一报表中心入口。
  - `/crm/reports/views`：保存视图列表、创建、更新和删除。
  - `/crm/reports/metrics`：自定义指标查询和保存。
  - `/crm/reports/pivot`：交叉分析入口。
  - `/crm/reports/snapshots`：手工生成报表快照。
  - `/crm/reports/goal-variance`：目标偏差分析。
  - `/crm/business-goals` 与 `/crm/business-goals/progress`：经营目标和达成率。
  - `/crm/reports/funnel/stages/{stage}/opportunities`、`/crm/reports/sales-trend`、`/crm/reports/members/{ownerUserId}`、`/crm/reports/customer-groups/{customerId}`：漏斗、趋势、成员和集团客户钻取。
  - `/crm/reports/{reportType}/export` 与 `/crm/reports/exports`：报表导出和最近导出任务摘要。

### 服务与口径

- `TenantReportCenterService` 支持 `sales`、`customer_success`、`contract`、`ticket`、`visit` 五类报表，返回指标卡、趋势、分布和明细容器；排序字段有白名单。
- `TenantReportFilterService` 统一规范化时间、负责人、部门、来源、阶段、客户类型、健康等级、合同、工单、拜访和跟进状态；普通成员负责人范围会收敛到本人。
- `TenantReportMetricService` 提供核心指标口径，并对自定义指标对象、计算类型和字段做白名单校验。
- `TenantReportViewService` 已支持个人视图和团队共享视图，保存筛选、分组、排序和字段偏好，并过滤报表结果类字段。
- `TenantPivotReportService` 已支持客户和商机二维交叉分析，行列维度使用服务端白名单。
- `TenantReportSnapshotService` 已支持手工固化筛选条件和指标结果。
- `TenantGoalVarianceReportService` 已支持成员维度目标、实际、预测和缺口分析。
- `TenantReportExportService`、`TenantReportExportPermissionService`、`TenantReportExportAuditService` 已支持受控 CSV、字段白名单、动作权限、行数上限、失败摘要和导出审计。
- `TenantFunnelReportService`、`TenantSalesTrendReportService`、`TenantTeamReportService`、`TenantBossDashboardQueryService` 已提供漏斗、趋势、成员排行和老板看板相关能力。

### 测试覆盖

- 后端已有覆盖：`TenantReportCenterServiceTest`、`TenantReportFilterServiceTest`、`TenantReportMetricServiceTest`、`TenantReportViewServiceTest`、`TenantPivotReportServiceTest`、`TenantReportSnapshotServiceTest`、`TenantReportExportServiceTest`、`TenantReportExportPermissionServiceTest`、`TenantReportExportAuditServiceTest`、`TenantGoalVarianceReportServiceTest`、`TenantFunnelReportServiceTest`、`TenantSalesTrendReportServiceTest`、`TenantTeamReportServiceTest`、`TenantBossDashboardQueryServiceTest`。
- 现有测试证明了报表类型、排序、指标字段、交叉分析维度和导出字段已有白名单边界。
- 仍缺少覆盖：保存视图默认视图和复制、导出任务持久化、快照周期生成、部门范围聚合、页面金额权限、销售过程指标统一口径。

## 前端现状

### API

- `web-admin/src/api/tenant.js` 已提供报表筛选、报表中心、保存视图、自定义指标、交叉分析、快照、目标偏差、经营目标、漏斗钻取、销售趋势、成员明细、报表导出和导出任务查询 API。
- 报表导出 API 只提交筛选、字段偏好和指标口径说明，不提交明细原文。

### 页面

- `web-admin/src/views/TenantReportCenter.vue`
  - 已支持报表类型切换、筛选、指标卡、分布、明细表、导出、最近导出记录、保存视图、加载视图、重命名和删除。
  - 已区分个人视图和共享视图，并有移动端布局样式。
- `web-admin/src/views/TenantReports.vue`
  - 作为报表配置和分析入口，展示视图摘要、自定义指标、交叉分析、目标偏差和快照按钮。
- `web-admin/src/views/TenantRevenueReports.vue`
  - 已接入销售工作台、收入预测、来源转化、销售趋势、漏斗图和漏斗钻取。
- `web-admin/src/views/TenantTeamReports.vue`
  - 已接入团队目标、老板看板、成员排行、输单原因、复盘明细和成员业绩钻取。
- `web-admin/src/components/ReportChart.vue`
  - 支持柱状、折线和漏斗等基础图表形态。

### 前端测试

- `web-admin/tests/tenantReportCenter.test.js` 覆盖统一入口、页面入口、筛选、指标、分布、明细钻取和选择器。
- `web-admin/tests/tenantReportExport.test.js` 覆盖导出 API、导出动作、错误提示和最近导出记录。
- `web-admin/tests/tenantReportViews.test.js` 覆盖保存视图 API、保存加载、个人/共享视图区分和维护提示。
- `web-admin/tests/tenantReports.test.js` 覆盖报表中心入口、经营报表、团队报表、图表、保存视图、自定义指标、交叉分析、快照和目标偏差入口。

## 数据库现状

- `crm_report_view` 已保存租户、用户、视图名称、报表类型、图表类型、筛选配置、分组配置、排序配置、字段偏好和共享标记；缺少默认视图、复制来源、共享范围细分、显式维度配置和显式指标配置。
- `crm_report_metric` 已保存租户、自定义指标名称、对象类型、计算类型、字段编码和筛选配置；缺少指标版本、启停状态和被视图引用关系。
- `crm_report_snapshot` 已保存租户、创建人、快照名称、报表类型、筛选配置、指标结果和生成时间；缺少周期类型、口径版本、快照状态和查询列表接口。
- `crm_business_goal` 已保存经营目标，并有周期和维度索引。
- `crm_opportunity_stage_history`、`crm_follow_task`、`crm_activity`、`crm_quote`、`crm_quote_status_history`、续约相关服务已经为阶段停留、活动完成、线索响应、报价通过和续约推进提供了部分数据基础。
- 当前未看到报表导出任务持久化表；导出任务摘要由服务内存结构维护，重启后不可追溯。

## 白名单与权限确认

- 报表类型和排序字段：`TenantReportCenterService` 有服务端白名单。
- 报表筛选：`TenantReportFilterService` 会规范化筛选并把普通成员负责人范围收敛到本人。
- 自定义指标：`TenantReportMetricService` 对对象、计算类型和字段做白名单校验。
- 交叉分析：`TenantPivotReportService` 对对象和维度做白名单校验。
- 导出字段：`TenantReportExportPermissionService` 集中处理字段白名单、动作权限和脱敏输出。
- 金额导出：导出链路已有动作权限控制；页面明细仍需要后端按权限决定是否返回金额值。
- 数据范围风险：当前统一筛选已返回时间和部门条件，但部分聚合只使用租户、负责人和状态筛选，后续需要把时间范围和部门范围真正应用到报表查询。

## P2.1 缺口与后续拆分

### P2.1.2 保存视图模型

- 增补默认视图标记，确保同一用户、同一报表类型只有一个默认视图。
- 增补共享范围，区分个人、团队、指定角色或部门范围。
- 增补显式维度配置、指标配置和列配置，避免继续把全部扩展内容塞进单一字段偏好。
- 增补复制来源字段，为 P2.1.3 复制视图接口留出模型支撑。
- 同步更新 `schema.sql` 和受控补丁脚本，并补充模型、Mapper 和结构测试。

### P2.1.3 保存视图接口与前端入口

- 后端增加设为默认、复制、加载详情和按角色范围展示能力。
- 前端增加默认视图标记、复制入口、默认视图自动加载和更清晰的共享范围选择。
- 保存和加载时必须只保存配置，不保存报表结果。

### P2.1.4 交叉分析服务

- 从当前计数矩阵扩展到指标矩阵，支持计数、金额汇总、平均值和转化类指标。
- 增加服务端筛选、排序和明细入口，避免前端只导出当前展示结果。
- 将数据范围与报表筛选服务打通，覆盖普通成员、主管和管理员。

### P2.1.5 指标快照

- 增加日、周、月快照模型字段和查询入口。
- 固化计算口径版本，覆盖销售漏斗、线索质量、活动完成、报价通过和续约推进。
- 第一版可做站内生成入口，不接外部调度。

### P2.1.6 钻取明细

- 统一指标到明细的上下文参数，包括报表类型、指标编码、维度、筛选和对象类型。
- 后端返回受权限约束的明细列表，前端跳转时保留筛选上下文。
- 金额字段必须由后端根据权限决定是否返回可展示值。

### P2.1.7 导出任务管理

- 建立持久化导出任务表，保存状态、失败摘要、行数、文件名、过期时间和操作者。
- 导出下载动作需要独立审计。
- 失败原因只能保存安全摘要，不保存明细数据。

### P2.1.8 销售过程指标

- 阶段停留时长：已有阶段配置和工作台停滞识别，需进入报表指标口径。
- 活动完成率：已有跟进完成率和统一活动表，需统一活动口径。
- 线索响应时长：线索表已有首次响应字段，需形成报表聚合。
- 报价通过率：报价状态历史已有基础，需按提交、通过、拒绝口径统计。
- 续约推进率：续约风险、续约建议和 playbook 已有基础，需定义推进节点和完成口径。

### P2.1.9 权限、安全和性能验证

- 覆盖普通成员、部门主管、租户管理员三类数据范围。
- 覆盖字段白名单、排序白名单、维度白名单、导出字段白名单和金额权限。
- 覆盖导出审计、失败摘要、任务过期、分页性能和快照口径一致性。
- 覆盖时间范围、部门范围、负责人范围在聚合查询中真实生效。

## 下一轮建议

下一步应领取 P2.1.2，先补保存视图模型和数据库结构。该步骤是 P2.1.3 默认视图、复制视图和共享范围前端入口的前置条件，也能减少后续交叉分析和快照继续复用模糊配置字段的风险。
