# CRM 评审问题修复执行步骤

> 本文件承接 `review-codex.md` 中确认成立或部分成立的改进点，用于推进 CRM 项目的前端可维护性、认证会话安全、后端服务边界、客户备注恢复能力和动态查询安全复查。本轮不接入 Redis、真实支付、外部审批、外部 IM 或生产部署。

## 执行原则

- 每个步骤都必须产出可运行、可测试、可回退的增量能力。
- 后端能力必须优先补测试，先看到失败测试，再实现生产代码。
- 前端结构性拆分必须保留现有交互、权限按钮、数据筛选和测试覆盖，不能只做视觉或文件移动。
- 新增或修改的类、方法和关键业务逻辑必须添加简洁中文注释，说明业务意图或实现原因。
- 权限判断和会话有效性必须在后端执行，前端只做入口展示和交互提示，不能作为安全边界。
- 数据库结构改动必须同步更新 `backend/saas-admin-api/src/main/resources/db/schema.sql`，必要时新增受控补丁脚本；只要 MySQL 脚本有变动，任务完成前必须将对应变更同步应用到本地 `application-dev.yml` 指向的开发数据库，并验证本地库表、字段和关键索引与脚本一致。
- 已完成任务必须整体精简为一行高信号结果，可简要保留关键验收状态；不继续保留范围、建议文件、详细验证命令等执行展开内容。
- 连续执行多轮任务时，必须在本次连续执行范围全部完成并验证后统一提交一次代码；不允许每完成一轮就提交一次。
- 如只执行单轮任务，则该轮完成并验证后再提交；提交前必须确认 `git status`，提交信息必须使用中文。
- 不主动读取 `.env`、凭据、密钥、Token 或证书文件。
- 涉及 Git 提交时，提交信息必须使用中文。
- 本轮不引入 Redis 缓存，除非已有慢查询、压测或线上指标证明收益大于一致性和运维复杂度。

## 业务边界

- 前端拆分优先降低 `TenantCustomers.vue`、`TenantLeads.vue`、`SalesWorkbench.vue` 的维护复杂度，不重做整套 UI。
- 路由懒加载只改变页面加载方式，不改变登录态、平台/租户空间隔离和导航权限语义。
- JWT 会话版本只处理密码修改、角色变更、账号禁用等已登录会话失效问题，不接入统一登录中心或多端设备管理。
- 后端拆分以现有 Controller/Service 责任边界为准，不做跨模块大重构。
- 客户备注软删除只覆盖 CRM 内部备注，不替代附件回收站、审计日志或外部文档系统。
- 动态查询安全复查聚焦 SQL 拼接、排序字段、报表维度、导出筛选和租户数据范围，不做全仓库安全扫描。

## 通用验证命令

- 前端客户页窄范围测试：`node web-admin/tests/tenantCustomers.test.js`
- 前端线索/销售工作台窄范围测试：按实际改动运行 `node web-admin/tests/<name>.test.js`
- 前端构建：`cd web-admin && npm run build`
- JWT 会话安全窄范围测试：`mvn -f pom.xml -pl backend/saas-admin-api "-Dtest=JwtTokenServiceTest,JwtAuthenticationFilterTest,SecurityUsersTest,PlatformUserCommandServiceTest,TenantMemberServiceTest" test`
- 客户备注软删除窄范围测试：`mvn -f pom.xml -pl backend/saas-admin-api "-Dtest=TenantCustomerCommandServiceTest,TenantCustomerQueryServiceTest,DatabaseSchemaTest" test`
- 动态查询安全窄范围测试：`mvn -f pom.xml -pl backend/saas-admin-api "-Dtest=TenantCustomerQueryServiceTest,TenantOpportunityQueryServiceTest,PlatformMetricsQueryServiceTest" test`
- 后端全量测试：`mvn -f pom.xml -pl backend/saas-admin-api test`

---

## 已完成任务

- 自动化真实动作执行器：已完成动作契约、站内真实动作、触发接入、幂等保护、日志解释和风险验收更新，覆盖自动化 1.1-4.3。
- 文件资料与本地存储闭环：已完成 local provider、真实附件上传下载、鉴权审计、清理限额、客户/合同/工单/拜访资料入口和验收收口，覆盖文件资料 1.1-4.4。
- 客户成功与续约经营闭环：已完成客户健康度、续约风险预警、客户成功工作台、客户交接、经营指标、风险验收和全量收口，覆盖客户成功 1.1-4.4。
- 组织权限与协作升级：已完成部门团队、成员归属、数据范围、动作权限、对象协作、站内审批、客户转移、公海领取回收和全量收口，覆盖组织协作 1.1-4.4。
- 前端大组件拆分与加载优化：已完成客户页基线与组件拆分、线索页/销售工作台轻量拆分、路由懒加载和前端构建验证，覆盖目标一 1.1-1.5。
- 本次连续执行五轮已完成：1.1、1.2、1.3、1.4、1.5。
- JWT 用户级会话版本与主动失效：已完成会话版本字段、JWT claim、认证过滤器版本校验、密码/角色/状态变更版本递增和本地 dev 库结构同步，覆盖目标二 2.1-2.4。
- 本次连续执行四轮已完成：2.1、2.2、2.3、2.4。
- 后端超大入口拆分盘点：已完成 `TenantConsoleController` 路由领域分组、测试覆盖梳理和客户/协作第一批迁移清单，覆盖目标三 3.1。
- 本次连续执行一轮已完成：3.1。
- 客户与协作 Controller 拆分：已新增 `TenantCustomerController`，迁出客户列表/详情/备注/联系人/协作/归属动作入口并通过后端客户窄测和前端客户页测试，覆盖目标三 3.2。
- 本次连续执行一轮已完成：3.2。
- 审批与附件 Controller 拆分：已新增 `TenantApprovalAttachmentController`，迁出审批中心和通用附件入口并通过后端审批附件窄测和前端审批/附件测试，覆盖目标三 3.3。
- 本次连续执行一轮已完成：3.3。
- 客户查询高频区域拆分：已抽出 `TenantCustomerVisibilityService` 集中处理负责人范围、协作共享范围和客户详情可读性，客户查询/协作/公海/前端客户页回归通过，覆盖目标三 3.4。
- 本次连续执行一轮已完成：3.4。
- 指标查询与备注软删除安全收口：已拆出平台指标/Boss Dashboard 支撑服务，完成客户备注软删除 Schema、删除接口、查询过滤和收入维度白名单复查，并同步本地 dev 库结构，覆盖目标三 3.5 和目标四 4.1-4.4。
- 本次连续执行五轮已完成：3.5、4.1、4.2、4.3、4.4。
- SQL 与租户数据范围风险登记：已在真实 CRM 风险登记表补充 JWT 会话失效、客户备注软删除、动态查询白名单和前端拆分回归风险，并通过文档敏感信息检查，覆盖目标四 4.5。
- 本次连续执行一轮已完成：4.5。
- 前端全量构建与关键行为回归：已通过客户、线索、销售工作台、审批中心、附件和报表 Node 行为测试，`npm run build` 成功且仅保留既有体积 warning，覆盖目标五 5.1。
- 本次连续执行一轮已完成：5.1。
- 后端窄测与全量测试：已通过 JWT 会话、客户备注、动态查询安全、客户/商机数据范围窄测和后端全量测试，覆盖目标五 5.2。
- 更新完成记录、下一轮计划与统一提交：已完成 `procedure.md`、`plan.md` 状态一致性收口并统一中文提交，覆盖目标五 5.3。
- 本次连续执行三轮已完成：5.1、5.2、5.3。

---

## 目标一：前端大组件拆分与加载优化

目标：降低租户 CRM 关键页面的单文件复杂度，并通过路由懒加载减少后台首屏包体压力。

### 1.1 `[x]` 客户页结构盘点与回归基线

- 范围：梳理 `web-admin/src/views/TenantCustomers.vue` 的数据状态、API 调用、权限按钮、详情抽屉、协作人入口、归属/公海动作和现有测试。
- 建议文件：`web-admin/src/views/TenantCustomers.vue`、`web-admin/src/api/tenant.js`、`web-admin/tests/tenantCustomers.test.js`、相关客户页测试。
- 验收：形成可执行拆分边界，补齐或修正客户页关键行为测试；拆分前测试可稳定复现当前行为。

### 1.2 `[x]` 拆分客户页筛选、列表与批量动作

- 范围：将客户筛选工具栏、表格列表、分页、批量动作和空状态从 `TenantCustomers.vue` 中拆为子组件，父页面只保留状态编排和 API 调度。
- 建议文件：`web-admin/src/views/TenantCustomers.vue`、`web-admin/src/views/tenant-customers/CustomerFilterBar.vue`、`web-admin/src/views/tenant-customers/CustomerTable.vue`、`web-admin/src/views/tenant-customers/CustomerBatchActions.vue`。
- 验收：客户列表筛选、分页、选择、批量操作行为不变；`tenantCustomers` 相关测试通过。

### 1.3 `[x]` 拆分客户详情、协作人和归属动作

- 范围：将客户详情抽屉、协作人管理、进入公海、领取、转移、待回收提示等高风险交互拆为聚焦组件，并保留权限按钮和错误提示。
- 建议文件：`web-admin/src/views/TenantCustomers.vue`、`web-admin/src/views/tenant-customers/CustomerDetailDrawer.vue`、`web-admin/src/views/tenant-customers/CustomerSharingPanel.vue`、`web-admin/src/views/tenant-customers/CustomerOwnershipActions.vue`。
- 验收：协作人新增/移除、客户归属动作、详情刷新、后端错误展示均与拆分前一致；前端构建通过。

### 1.4 `[x]` 线索页与销售工作台轻量拆分

- 范围：按客户页形成的组件边界，拆分 `TenantLeads.vue` 和 `SalesWorkbench.vue` 中最重的筛选、列表、指标或抽屉区域，不追求一次性拆完全部。
- 建议文件：`web-admin/src/views/TenantLeads.vue`、`web-admin/src/views/SalesWorkbench.vue`、新增 `tenant-leads/` 与 `sales-workbench/` 子组件目录。
- 验收：线索列表、销售工作台核心指标和关键动作不变；相关 Node 测试和前端构建通过。

### 1.5 `[x]` 路由懒加载与 Element UI 引入评估

- 范围：将 `web-admin/src/router/index.js` 的页面静态 import 改为路由级动态 import；评估 Element UI 全量引入是否先保留，避免一次性引入大量样式和注册变更风险。
- 建议文件：`web-admin/src/router/index.js`、`web-admin/src/main.js`、`web-admin/package.json`。
- 验收：登录跳转、平台/租户空间隔离和所有主要路由访问正常；`npm run build` 产物生成成功。

---

## 目标二：JWT 用户级会话版本与主动失效

目标：密码修改、角色变更、账号禁用后，旧 JWT 不再继续通过认证，避免只依赖登出黑名单。

### 2.1 `[x]` 会话版本字段与 Schema 基线

- 范围：为用户账号增加可校验的会话版本或凭证更新时间字段，确定 JWT 中写入的 claim 名称和认证过滤器校验规则。
- 建议文件：`backend/saas-admin-api/src/main/resources/db/schema.sql`、必要补丁脚本、`UserAccount.java`、`DatabaseSchemaTest`。
- 验收：Schema 测试覆盖字段、默认值和兼容旧数据；本地 dev 库结构同步通过。

### 2.2 `[x]` JWT 签发与认证过滤器校验会话版本

- 范围：JWT 签发写入会话版本，认证过滤器解析 Token 后加载当前用户版本并拒绝过期版本；保留现有登出黑名单能力。
- 建议文件：`JwtTokenService.java`、`JwtAuthenticationFilter.java`、`SecurityUsers.java` 或用户查询支撑服务、相关安全测试。
- 验收：旧版本 Token 被拒绝，新版本 Token 正常访问；登出黑名单测试继续通过。

### 2.3 `[x]` 密码修改与密码重置触发会话版本递增

- 范围：租户用户密码重置、平台用户密码重置和用户主动修改密码后递增会话版本，避免旧 Token 继续可用。
- 建议文件：`AuthController.java`、`SecurityUsers.java`、`PlatformUserCommandService.java`、相关认证和平台用户测试。
- 验收：密码变更前签发的 Token 在变更后认证失败；变更后重新登录可正常签发新 Token。

### 2.4 `[x]` 角色变更、账号禁用与成员状态变化触发会话版本递增

- 范围：平台用户角色变更、租户成员角色变更、账号禁用或成员停用时递增会话版本，并补审计或测试说明。
- 建议文件：`PlatformUserCommandService.java`、`TenantMemberService.java`、用户账号/成员相关 Mapper 与测试。
- 验收：角色或状态变化前的 Token 被拒绝；新登录 Token 包含最新角色和版本。

---

## 目标三：后端超大入口与查询服务拆分

目标：降低超大 Controller/Service 的维护风险，先拆入口编排和高频查询区域，不做无边界大重构。

### 3.1 `[x]` `TenantConsoleController` 路由分组盘点

- 范围：按客户、线索、商机、审批、附件、报表、配置等领域梳理 `TenantConsoleController` 的接口分布和测试覆盖。
- 建议文件：`TenantConsoleController.java`、相关 Controller 测试、前端 API 调用文件。
- 验收：明确第一批可迁移接口清单，保证路由路径和响应结构不变。

### 3.2 `[x]` 拆分客户与协作相关 Controller

- 范围：将客户列表/详情/协作人/归属动作相关接口迁移到聚焦 Controller，保留原路径和鉴权语义。
- 建议文件：新增 `TenantCustomerController.java` 或项目现有命名风格对应文件、`TenantConsoleController.java`、客户相关测试。
- 验收：客户相关 API 测试通过，前端无需改接口地址。

### 3.3 `[x]` 拆分审批与附件相关 Controller

- 范围：将审批中心、附件上传下载、附件删除等接口从大 Controller 中迁出，统一保留审计和权限校验入口。
- 建议文件：新增审批/附件 Controller、`TenantConsoleController.java`、审批与附件测试。
- 验收：审批中心测试、附件权限测试和前端构建通过。

### 3.4 `[x]` 拆分 `TenantCustomerQueryService` 高频查询区域

- 范围：将客户列表筛选、客户详情聚合、客户归属/协作范围查询拆成较小服务或内部协作类，优先减少重复数据范围判断。
- 建议文件：`TenantCustomerQueryService.java`、新增客户查询支撑服务、`TenantDataScopeService.java`、客户查询测试。
- 验收：客户列表、详情、协作可见性、公海查询测试通过。

### 3.5 `[x]` 拆分平台指标与 Boss Dashboard 查询区域

- 范围：将 `PlatformMetricsQueryService` 与 `TenantBossDashboardQueryService` 中趋势、汇总、风险提醒等低耦合查询拆成小型支撑服务。
- 建议文件：`PlatformMetricsQueryService.java`、`TenantBossDashboardQueryService.java`、新增指标查询服务、相关测试。
- 验收：平台指标、Boss Dashboard 测试通过；响应字段保持兼容。

---

## 目标四：客户备注软删除与动态查询安全复查

目标：补齐客户备注误删恢复能力，并复查动态查询、排序、报表和导出中的 SQL 与越权风险。

### 4.1 `[x]` 客户备注软删除 Schema 与模型更新

- 范围：为 `crm_customer_note` 增加 `deleted`、`deleted_at`、`deleted_by` 字段和包含 `deleted` 的查询索引，更新模型和 Schema 测试。
- 建议文件：`backend/saas-admin-api/src/main/resources/db/schema.sql`、必要补丁脚本、客户备注模型、`DatabaseSchemaTest`。
- 验收：Schema 和本地 dev 库字段、索引一致；历史备注默认未删除。

### 4.2 `[x]` 客户备注删除接口改为软删除并保留审计

- 范围：新增或调整备注删除服务逻辑，删除时只标记软删除并记录删除人、删除时间和审计，不物理删除。
- 建议文件：客户命令服务、客户备注 Mapper、租户审计服务、客户命令测试。
- 验收：删除后列表不可见，数据库记录仍保留，审计记录包含业务对象和操作者。

### 4.3 `[x]` 客户备注查询过滤软删除记录

- 范围：客户详情、备注列表、导出或聚合查询统一过滤 `deleted = 0`，避免已删除备注出现在业务界面。
- 建议文件：`TenantCustomerQueryService.java`、客户查询测试、前端客户详情测试。
- 验收：已软删除备注不出现在详情和列表；未删除备注排序和分页不变。

### 4.4 `[x]` 动态排序与报表维度白名单复查

- 范围：复查客户、商机、报表、平台指标中动态排序、筛选字段、聚合维度和导出字段，移除字符串拼接风险或增加白名单。
- 建议文件：客户/商机查询服务、报表服务、平台指标服务、导出服务。
- 验收：非法排序字段、非法报表维度、非法导出字段被拒绝或回退安全默认值；相关测试覆盖成功和失败路径。

### 4.5 `[x]` SQL 与租户数据范围风险登记更新

- 范围：将本轮发现的动态查询、备注删除、会话失效和大组件拆分风险补入风险登记或验收文档。
- 建议文件：`docs/` 下现有风险登记或验收脚本文件、相关文档测试。
- 验收：文档测试通过，风险项包含触发条件、影响、现有控制和回归验证方式。

---

## 目标五：全量验证与收口

目标：完成本轮评审修复的跨模块验证、文档收口和统一提交。

### 5.1 `[x]` 前端全量构建与关键行为回归

- 范围：运行客户、线索、销售工作台、审批中心相关 Node 测试和 `npm run build`，修复拆分或懒加载引发的回归。
- 验收：前端测试和生产构建通过。

### 5.2 `[x]` 后端窄测与全量测试

- 范围：运行 JWT 会话、客户备注、动态查询安全、客户/商机数据范围和后端全量测试。
- 验收：所有后端测试通过；如有环境限制，记录具体失败原因和替代验证结果。

### 5.3 `[x]` 更新完成记录、下一轮计划与统一提交

- 范围：将本轮完成步骤精简写入已完成任务，`plan.md` 更新为下一轮待领取步骤或暂无；提交前确认 `git status`。
- 验收：`procedure.md`、`plan.md` 状态一致；Git 提交信息使用中文。
