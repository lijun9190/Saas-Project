# CRM 报表导出与经营分析闭环执行步骤

> 本文件覆盖上一轮评审问题修复目标，用于推进 CRM 从“业务数据已沉淀”升级为“经营者可分析、可导出、可复盘、可追踪口径”的报表闭环。本轮不接入外部 BI、Redis、真实支付、外部消息或生产部署。

## 执行原则

- 每个步骤都必须产出可运行、可测试、可回退的增量能力。
- 后端能力必须优先补测试，先看到失败测试，再实现生产代码。
- 新增或修改的类、方法和关键业务逻辑必须添加简洁中文注释，说明业务意图或实现原因。
- 报表查询、导出和经营指标必须在后端执行租户隔离、数据范围、动作权限和字段脱敏校验，前端不能作为安全边界。
- 指标必须有明确口径，同一指标在报表中心、经营看板和导出文件中必须保持一致。
- 导出第一版只做站内同步或受控任务导出，不接入外部 BI、第三方报表平台、邮件推送或对象存储。
- 导出文件不得包含密码、Token、密钥、本地绝对路径、`storageKey` 或其他敏感配置。
- 数据库结构改动必须同步更新 `backend/saas-admin-api/src/main/resources/db/schema.sql`，必要时新增受控补丁脚本；只要 MySQL 脚本有变动，任务完成前必须将对应变更同步应用到本地 `application-dev.yml` 指向的开发数据库，并验证本地库表、字段和关键索引与脚本一致。
- 已完成任务必须整体精简为一行高信号结果，可简要保留关键验收状态；不继续保留范围、建议文件、详细验证命令等执行展开内容。
- 连续执行多轮任务时，必须在本次连续执行范围全部完成并验证后统一提交一次代码；不允许每完成一轮就提交一次。
- 如只执行单轮任务，则该轮完成并验证后再提交；提交前必须确认 `git status`，提交信息必须使用中文。
- 不主动读取 `.env`、凭据、密钥、Token 或证书文件。
- 涉及 Git 提交时，提交信息必须使用中文。
- 本轮不引入 Redis 缓存，除非已有慢查询、压测或线上指标证明收益大于一致性和运维复杂度。

## 业务边界

- 报表中心第一版覆盖 CRM 内部经营分析，不替代专业 BI、财务系统或数据仓库。
- 导出第一版支持 CSV 或 Excel 之一即可，但必须具备权限、脱敏和审计闭环。
- 可保存视图只保存筛选条件、排序、字段偏好和归属用户，不保存查询结果快照。
- 经营目标第一版只做租户内部目标与达成率，不接入绩效、薪酬或财务结算。
- 报表数据必须基于已有客户、线索、商机、合同、回款、工单、拜访、跟进、客户成功和组织权限数据，不新增外部数据源。

## 通用验证命令

- 报表查询后端窄范围测试：`mvn -f pom.xml -pl backend/saas-admin-api "-Dtest=TenantReportCenterServiceTest,TenantReportMetricServiceTest,TenantReportViewServiceTest" test`
- 导出与审计后端窄范围测试：`mvn -f pom.xml -pl backend/saas-admin-api "-Dtest=TenantReportExportServiceTest,TenantReportExportPermissionServiceTest,TenantReportExportAuditServiceTest" test`
- 经营目标后端窄范围测试：`mvn -f pom.xml -pl backend/saas-admin-api "-Dtest=TenantBusinessGoalServiceTest,TenantBusinessGoalProgressServiceTest" test`
- 后端全量测试：`mvn -f pom.xml -pl backend/saas-admin-api test`
- 前端构建：`cd web-admin && npm run build`

---

## 已完成任务

- 自动化真实动作执行器：已完成动作契约、站内真实动作、触发接入、幂等保护、日志解释和风险验收更新，覆盖自动化 1.1-4.3。
- 文件资料与本地存储闭环：已完成 local provider、真实附件上传下载、鉴权审计、清理限额、客户/合同/工单/拜访资料入口和验收收口，覆盖文件资料 1.1-4.4。
- 客户成功与续约经营闭环：已完成客户健康度、续约风险预警、客户成功工作台、客户交接、经营指标、风险验收和全量收口，覆盖客户成功 1.1-4.4。
- 组织权限与协作升级：已完成部门团队、成员归属、数据范围、动作权限、对象协作、站内审批、客户转移、公海领取回收和全量收口，覆盖组织协作 1.1-4.4。
- 评审问题修复：已完成前端大组件拆分、路由懒加载、JWT 会话版本、后端入口拆分、客户备注软删除、动态查询安全复查、风险登记和全量测试收口，覆盖评审修复 1.1-5.3。

---

## 目标一：统一报表中心与指标口径

目标：建立统一报表查询入口，覆盖销售、客户成功、合同回款、工单服务和拜访经营分析，并固化指标口径。

### 1.1 `[x]` 报表指标口径基线

- 已完成销售漏斗、客户健康、续约风险、合同回款、工单 SLA、拜访覆盖率和跟进完成率 7 个核心指标口径基线，覆盖指标编码、展示名称、计算口径、数据来源、筛选维度和权限要求；验证：`TenantReportMetricServiceTest` 通过。

### 1.2 `[ ]` 报表中心查询服务

范围：

- 新增报表中心服务，支持按报表类型返回指标卡、趋势、分布和明细列表。
- 支持时间范围、部门、负责人、客户等级、健康等级、商机阶段、合同状态等筛选。
- 查询必须复用租户隔离、组织数据范围和动作权限。
- 动态排序和维度字段必须使用白名单，禁止拼接任意 SQL 字段。

建议文件：

- `TenantReportCenterService.java`
- `TenantReportCenterServiceTest.java`
- `TenantConsoleController.java` 或聚焦报表 Controller

验证：

- `mvn -f pom.xml -pl backend/saas-admin-api "-Dtest=TenantReportCenterServiceTest,TenantDataScopeServiceTest" test`

### 1.3 `[ ]` 报表中心前端页面

范围：

- 新增报表中心页面，展示销售漏斗、客户健康、续约风险、合同回款、工单 SLA 和拜访覆盖率。
- 支持筛选、刷新、空状态、加载状态和错误状态。
- 页面入口遵循现有菜单、路由懒加载和按钮权限风格。
- 移动端宽度下筛选栏、图表和表格不得遮挡。

建议文件：

- `web-admin/src/views/TenantReportCenter.vue`
- `web-admin/src/api/tenant.js`
- `web-admin/src/router/index.js`
- `web-admin/tests/tenantReportCenter.test.js`

验证：

- `node web-admin/tests/tenantReportCenter.test.js`
- `cd web-admin && npm run build`

### 1.4 `[ ]` 报表明细钻取

范围：

- 指标卡和图表支持钻取到明细列表，例如高风险客户、临期合同、未解决工单、未跟进客户。
- 明细列表字段必须与当前用户权限匹配，金额字段按动作权限控制。
- 明细跳转到客户 360、商机、合同、工单或拜访详情时沿用原有鉴权。

验证：

- `mvn -f pom.xml -pl backend/saas-admin-api "-Dtest=TenantReportCenterServiceTest,TenantActionPermissionServiceTest" test`
- `node web-admin/tests/tenantReportCenter.test.js`

---

## 目标二：安全导出与审计闭环

目标：让管理者可以安全导出经营数据，同时防止越权批量导出、敏感字段泄露和导出行为无审计。

### 2.1 `[ ]` 导出权限与字段脱敏

范围：

- 建立报表导出动作权限，区分查看报表、导出明细、导出金额字段和导出客户联系方式。
- 导出字段按权限脱敏，普通成员不得导出超出数据范围的客户、金额或联系方式。
- 导出前复用报表查询条件和后端数据范围，不接受前端传入任意 SQL 字段。
- 脱敏规则必须覆盖手机号、邮箱、金额、附件路径和内部备注。

建议文件：

- `TenantReportExportPermissionService.java`
- `TenantReportExportPermissionServiceTest.java`
- `TenantActionPermissionService.java`

验证：

- `mvn -f pom.xml -pl backend/saas-admin-api "-Dtest=TenantReportExportPermissionServiceTest,TenantActionPermissionServiceTest" test`

### 2.2 `[ ]` CSV 或 Excel 导出服务

范围：

- 第一版实现 CSV 或 Excel 之一，优先选择项目现有依赖可支持的方案。
- 导出内容包含报表名称、筛选条件摘要、导出时间、导出人和明细数据。
- 大数据量第一版设置最大导出行数，超限返回明确错误。
- 导出文件不得包含本地绝对路径、`storageKey`、Token、密钥或敏感配置。

建议文件：

- `TenantReportExportService.java`
- `TenantReportExportServiceTest.java`
- 报表导出 Controller 或现有报表 Controller

验证：

- `mvn -f pom.xml -pl backend/saas-admin-api "-Dtest=TenantReportExportServiceTest" test`

### 2.3 `[ ]` 导出任务记录与审计

范围：

- 记录导出任务：报表类型、筛选摘要、导出人、行数、字段集合、状态、失败原因和时间。
- 成功导出、失败导出和越权导出都写入审计。
- 审计详情不得记录完整客户联系方式、绝对路径或敏感配置。
- 支持用户查看自己的导出记录，管理员查看租户内导出记录。

建议文件：

- `backend/saas-admin-api/src/main/resources/db/schema.sql`
- `TenantReportExportAuditService.java`
- `TenantReportExportAuditServiceTest.java`

验证：

- `mvn -f pom.xml -pl backend/saas-admin-api "-Dtest=DatabaseSchemaTest,TenantReportExportAuditServiceTest,ConsoleAuditDetailSanitizerTest" test`

### 2.4 `[ ]` 前端导出入口

范围：

- 报表中心支持按当前筛选条件导出。
- 导出按钮按权限展示或禁用，并显示脱敏或行数限制提示。
- 导出失败展示后端业务错误，不泄露内部异常。
- 导出记录入口展示最近导出任务状态。

验证：

- `node web-admin/tests/tenantReportExport.test.js`
- `cd web-admin && npm run build`

---

## 目标三：可保存筛选视图与经营目标

目标：让管理者保存常用分析视图，并设置经营目标跟踪达成率。

### 3.1 `[ ]` 可保存报表视图

范围：

- 支持保存报表类型、筛选条件、排序、字段偏好和视图名称。
- 视图归属当前用户，可设置租户内共享但必须受权限控制。
- 保存视图不保存查询结果快照，打开时实时按权限重新查询。
- 删除或修改视图必须校验创建人或管理权限。

建议文件：

- `TenantReportViewService.java`
- `TenantReportViewServiceTest.java`

验证：

- `mvn -f pom.xml -pl backend/saas-admin-api "-Dtest=TenantReportViewServiceTest,TenantReportCenterServiceTest" test`

### 3.2 `[ ]` 报表视图前端接入

范围：

- 报表中心支持保存当前筛选、加载已保存视图、重命名和删除视图。
- 共享视图和个人视图区分展示。
- 视图加载后刷新指标卡、图表和明细列表。
- 没有管理权限的用户不能修改他人共享视图。

验证：

- `node web-admin/tests/tenantReportViews.test.js`
- `cd web-admin && npm run build`

### 3.3 `[ ]` 经营目标模型

范围：

- 支持设置月度或季度目标：新签金额、续约金额、回款金额、拜访数、工单响应和跟进完成率。
- 目标支持按租户、部门和负责人维度设置。
- 目标值、周期、负责人、创建人和状态必须记录。
- 重叠周期同一维度同一指标不得重复创建有效目标。

建议文件：

- `TenantBusinessGoalService.java`
- `TenantBusinessGoalServiceTest.java`
- `backend/saas-admin-api/src/main/resources/db/schema.sql`

验证：

- `mvn -f pom.xml -pl backend/saas-admin-api "-Dtest=DatabaseSchemaTest,TenantBusinessGoalServiceTest" test`

### 3.4 `[ ]` 目标达成率与排名

范围：

- 根据已有经营数据计算目标完成值、完成率、差距和负责人或部门排名。
- 金额类目标必须复用报表指标口径。
- 无权限查看金额的用户只能看到脱敏或非金额指标。
- 完成率超过 100% 时保留真实比例，不截断为 100%。

验证：

- `mvn -f pom.xml -pl backend/saas-admin-api "-Dtest=TenantBusinessGoalProgressServiceTest,TenantReportMetricServiceTest" test`

### 3.5 `[ ]` 经营目标前端页面

范围：

- 新增经营目标页面或报表中心目标标签页，展示目标、达成率、差距和排名。
- 支持创建、编辑、停用和筛选目标。
- 金额展示按动作权限控制。
- 页面必须覆盖空状态、加载状态、错误状态和移动端布局。

验证：

- `node web-admin/tests/tenantBusinessGoals.test.js`
- `cd web-admin && npm run build`

---

## 目标四：验收、风险和收口

目标：把报表、导出、保存视图和经营目标纳入准商业验收，明确安全边界和指标口径。

### 4.1 `[ ]` 报表口径文档和手工验收脚本更新

范围：

- 手工验收脚本覆盖销售漏斗、客户健康、续约风险、合同回款、工单 SLA、拜访覆盖率、导出、保存视图和经营目标。
- 明确每个核心指标的统计口径、筛选条件和边界情况。
- 记录本轮不承诺外部 BI、外部邮件推送、Redis 缓存、生产部署或财务结算。

建议文件：

- `docs/real-crm-manual-acceptance-script.md`
- `web-admin/tests/realCrmManualAcceptanceScript.test.js`

验证：

- `node web-admin/tests/realCrmManualAcceptanceScript.test.js`

### 4.2 `[ ]` 风险登记更新

范围：

- 风险登记新增越权导出、导出敏感字段、跨租户统计、金额口径不一致、动态维度 SQL 注入、保存视图越权共享和目标达成率误导风险。
- 每个风险必须包含影响、触发场景、缓解措施和验收方式。
- 明确导出审计、字段脱敏、动作权限和指标口径测试是本轮关键门禁。

建议文件：

- `docs/real-crm-risk-register.md`
- `web-admin/tests/realCrmRiskRegister.test.js`

验证：

- `node web-admin/tests/realCrmRiskRegister.test.js`

### 4.3 `[ ]` 后端全量测试和前端构建收口

范围：

- 跑报表查询、导出、视图、经营目标相关后端窄测。
- 跑后端全量测试。
- 跑前端构建和报表相关 Node 行为测试。
- 完成后将本轮完成项精简写入“已完成任务”，并将 `plan.md` 更新到下一轮待领取步骤或全部完成状态。

验证：

- `mvn -f pom.xml -pl backend/saas-admin-api "-Dtest=TenantReportCenterServiceTest,TenantReportExportServiceTest,TenantReportViewServiceTest,TenantBusinessGoalServiceTest,TenantBusinessGoalProgressServiceTest" test`
- `mvn -f pom.xml -pl backend/saas-admin-api test`
- `node web-admin/tests/tenantReportCenter.test.js`
- `node web-admin/tests/tenantReportExport.test.js`
- `node web-admin/tests/tenantBusinessGoals.test.js`
- `cd web-admin && npm run build`
