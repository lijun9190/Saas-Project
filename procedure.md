# CRM 权限与组织协作升级执行步骤

> 本文件覆盖上一轮客户成功与续约经营闭环目标，用于推进 CRM 从单租户角色权限升级为更贴近真实公司的组织层级、数据共享、动作权限、审批流和客户归属协作体系。本轮不接入外部审批、外部 IM、真实支付或生产部署。

## 执行原则

- 每个步骤都必须产出可运行、可测试、可回退的增量能力。
- 后端能力必须优先补服务层测试，先看到失败测试，再实现生产代码。
- 新增或修改的类、方法和关键业务逻辑必须添加简洁中文注释，说明业务意图或实现原因。
- 权限判断必须在后端执行，前端只做入口展示和交互提示，不能作为安全边界。
- 数据范围必须同时考虑租户、角色、部门、负责人、协作人和对象共享关系。
- 审批流第一版只做站内审批，不接入企微、钉钉、飞书、短信、邮件或其他外部沟通系统。
- 数据库结构改动必须同步更新 `backend/saas-admin-api/src/main/resources/db/schema.sql`，必要时新增受控补丁脚本；只要 MySQL 脚本有变动，任务完成前必须将对应变更同步应用到本地 `application-dev.yml` 指向的开发数据库，并验证本地库表、字段和关键索引与脚本一致。
- 已完成任务必须整体精简为一行高信号结果，可简要保留关键验收状态；不继续保留范围、建议文件、详细验证命令等执行展开内容。
- 连续执行多轮任务时，必须在本次连续执行范围全部完成并验证后统一提交一次代码；不允许每完成一轮就提交一次。
- 如只执行单轮任务，则该轮完成并验证后再提交；提交前必须确认 `git status`，提交信息必须使用中文。
- 不主动读取 `.env`、凭据、密钥、Token 或证书文件。
- 涉及 Git 提交时，提交信息必须使用中文。
- 本轮不接入真实支付、外部审批、外部 IM、邮件、电话、短信、日历、外部 HR 系统、外部组织架构同步或生产部署。

## 业务边界

- 组织架构第一版只做租户内部门和团队层级，不做跨租户集团组织。
- 部门负责人可以查看下级团队数据，但必须受租户隔离和动作权限约束。
- 协作人只获得明确对象的协作权限，不自动获得客户下所有关联对象的无限权限。
- 审批流只处理 CRM 内部高风险动作，不替代财务、法务或外部合同系统。
- 客户公海、领取、转移和回收必须记录历史，避免客户归属争议无据可查。

## 通用验证命令

- 组织权限后端窄范围测试：`mvn -f pom.xml -pl backend/saas-admin-api "-Dtest=TenantOrgUnitServiceTest,TenantDataScopeServiceTest,TenantActionPermissionServiceTest" test`
- 协作审批后端窄范围测试：`mvn -f pom.xml -pl backend/saas-admin-api "-Dtest=TenantObjectSharingServiceTest,TenantApprovalWorkflowServiceTest,TenantCustomerOwnershipServiceTest" test`
- 后端全量测试：`mvn -f pom.xml -pl backend/saas-admin-api test`
- 前端构建：`cd web-admin && npm run build`

---

## 已完成任务

- 自动化真实动作执行器：已完成动作契约、站内真实动作、触发接入、幂等保护、日志解释和风险验收更新，覆盖自动化 1.1-4.3。
- 文件资料与本地存储闭环：已完成 local provider、真实附件上传下载、鉴权审计、清理限额、客户/合同/工单/拜访资料入口和验收收口，覆盖文件资料 1.1-4.4。
- 客户成功与续约经营闭环：已完成客户健康度、续约风险预警、客户成功工作台、客户交接、经营指标、风险验收和全量收口，覆盖客户成功 1.1-4.4。
- 组织权限与协作底座首批能力：已完成部门团队模型、成员主部门归属、部门数据范围、动作权限细化和通用对象协作人模型，覆盖 1.1、1.2、1.3、2.1；验证组织/数据范围/动作权限/对象协作窄测和本地 dev 库结构同步通过。
- 本次连续执行四轮已完成：1.1、1.2、1.3、2.1。

---

## 目标一：组织层级与数据范围底座

目标：建立部门、团队、成员归属和数据范围的统一底座，让主管、成员和管理员看到符合真实组织边界的数据。

### 1.1 `[x]` 部门团队模型与成员归属基线：已完成部门负责人/排序字段、默认未分配部门、部门树、成员主部门归属和本地 dev 库结构同步，验证 `DatabaseSchemaTest,TenantOrgUnitServiceTest` 通过。

### 1.2 `[x]` 部门数据范围规则：已完成角色负责人范围与对象协作范围聚合，保留客户/商机查询数据范围回归，验证 `TenantDataScopeServiceTest,TenantDataScopeRegressionTest,TenantCustomerQueryServiceTest,TenantOpportunityQueryServiceTest` 通过。

### 1.3 `[x]` 动作权限细化：已完成导出、客户转移、附件删除、合同金额修改、合同作废、审批通过和经营金额查看权限编码、按钮推导与拒绝审计，验证 `TenantActionPermissionServiceTest,RbacPermissionServiceTest` 和 `buttonPermissions.test.js` 通过。

---

## 目标二：对象协作人与共享权限

目标：支持真实团队多人共同维护客户、商机、合同和工单，同时避免协作权限无限扩散。

### 2.1 `[x]` 对象协作人模型：已完成 `crm_object_sharing` 通用协作模型、Mapper、服务和重复校验，支持客户、商机、合同和工单，验证 `TenantObjectSharingServiceTest` 通过。

### 2.2 `[ ]` 协作权限接入业务查询

范围：

- 客户、商机、合同、工单列表和详情支持协作人可见。
- 附件下载沿用对象可见性，协作人只能下载其有权对象附件。
- 协作权限不得突破租户隔离。
- 协作权限变更后列表、详情和工作台统计口径一致。

验证：

- `mvn -f pom.xml -pl backend/saas-admin-api "-Dtest=TenantDataScopeServiceTest,TenantObjectSharingServiceTest,TenantAttachmentPermissionServiceTest" test`

### 2.3 `[ ]` 协作人前端入口

范围：

- 客户 360、商机详情、合同详情和工单详情支持查看、添加和移除协作人。
- 成员选择器只展示当前租户有效成员。
- 没有管理权限的用户只能查看协作人，不能修改协作关系。
- 移动端下协作人列表和操作按钮不得遮挡主业务内容。

验证：

- `node web-admin/tests/tenantObjectSharing.test.js`
- `cd web-admin && npm run build`

### 2.4 `[ ]` 协作变更审计

范围：

- 添加、移除和修改协作权限都写入审计。
- 审计详情记录对象类型、对象 ID、协作成员和权限变化，不记录敏感配置。
- 越权修改协作人记录为风险操作。

验证：

- `mvn -f pom.xml -pl backend/saas-admin-api "-Dtest=TenantObjectSharingAuditServiceTest,ConsoleAuditDetailSanitizerTest" test`

---

## 目标三：站内审批流

目标：将合同作废、折扣申请、客户转移、客户交接复核等高风险动作纳入站内审批，形成可追踪的协作闭环。

### 3.1 `[ ]` 审批单模型与流程状态

范围：

- 新增审批单模型，包含审批类型、发起人、审批人、关联对象、状态、原因、结果和时间。
- 支持待审批、已通过、已拒绝、已撤回和已取消状态。
- 第一版使用固定审批人或部门负责人，不做复杂流程设计器。
- 审批单必须按租户隔离。

建议文件：

- `TenantApprovalWorkflowService.java`
- `TenantApprovalWorkflowServiceTest.java`

验证：

- `mvn -f pom.xml -pl backend/saas-admin-api "-Dtest=TenantApprovalWorkflowServiceTest" test`

### 3.2 `[ ]` 高风险动作审批接入

范围：

- 合同作废、客户转移、重要客户交接复核和大额折扣申请接入审批。
- 未审批通过前不得直接改变最终业务状态。
- 审批通过后由后端执行原业务动作，并写入审计。
- 重复提交同一对象同一待审批动作必须被拦截。

验证：

- `mvn -f pom.xml -pl backend/saas-admin-api "-Dtest=TenantApprovalWorkflowServiceTest,TenantContractServiceTest,TenantCustomerOwnershipServiceTest" test`

### 3.3 `[ ]` 审批中心页面

范围：

- 新增我的发起、待我审批、已处理审批列表。
- 支持审批详情、通过、拒绝和撤回。
- 审批详情展示关联对象摘要和风险原因，不展示敏感配置。
- 页面入口按权限展示。

验证：

- `node web-admin/tests/tenantApprovalCenter.test.js`
- `cd web-admin && npm run build`

### 3.4 `[ ]` 审批通知与超时提示

范围：

- 审批发起、通过、拒绝和撤回写入站内通知。
- 超过配置时间未处理的审批在审批中心标记超时。
- 不接外部 IM、短信或邮件提醒。

验证：

- `mvn -f pom.xml -pl backend/saas-admin-api "-Dtest=TenantApprovalWorkflowServiceTest,TenantNotificationServiceTest" test`

---

## 目标四：客户归属、公海与验收收口

目标：补齐客户领取、转移、回收、公海和归属历史，解决真实销售团队常见的撞单、离职交接和客户无人跟进问题。

### 4.1 `[ ]` 客户归属历史与转移规则

范围：

- 记录客户负责人变更历史，包含原负责人、新负责人、操作人、原因和时间。
- 客户转移支持直接转移和审批后转移两种路径。
- 转移后关联商机、合同、工单和拜访的可见性按新负责人和协作规则重新计算。

验证：

- `mvn -f pom.xml -pl backend/saas-admin-api "-Dtest=TenantCustomerOwnershipServiceTest,TenantCustomerQueryServiceTest" test`

### 4.2 `[ ]` 客户公海与领取回收

范围：

- 支持客户进入公海、从公海领取、超期未跟进自动标记待回收。
- 领取必须校验成员权限和领取上限。
- 回收和领取都写入归属历史和审计。
- 第一版只做站内规则，不做外部线索平台同步。

验证：

- `mvn -f pom.xml -pl backend/saas-admin-api "-Dtest=TenantCustomerPoolServiceTest,TenantCustomerOwnershipServiceTest" test`

### 4.3 `[ ]` 组织协作风险登记和手工验收脚本更新

范围：

- 风险登记新增跨部门越权、协作权限扩散、审批绕过、客户转移争议、公海误回收和动作权限遗漏风险。
- 手工验收脚本覆盖部门层级、数据范围、协作人、审批中心、客户转移、公海领取和审计记录。
- 明确本轮不承诺外部组织同步、外部审批、外部 IM、真实支付或生产部署。

建议文件：

- `docs/real-crm-risk-register.md`
- `docs/real-crm-manual-acceptance-script.md`

验证：

- `node web-admin/tests/realCrmRiskRegister.test.js`
- `node web-admin/tests/realCrmManualAcceptanceScript.test.js`

### 4.4 `[ ]` 后端全量测试和前端构建收口

范围：

- 跑组织权限、协作共享、审批和客户归属相关后端窄测。
- 跑后端全量测试。
- 跑前端构建。
- 完成后将本轮完成项精简写入“已完成任务”，并将 `plan.md` 更新到下一轮待领取步骤或全部完成状态。

验证：

- `mvn -f pom.xml -pl backend/saas-admin-api "-Dtest=TenantOrgUnitServiceTest,TenantDataScopeServiceTest,TenantObjectSharingServiceTest,TenantApprovalWorkflowServiceTest,TenantCustomerOwnershipServiceTest" test`
- `mvn -f pom.xml -pl backend/saas-admin-api test`
- `cd web-admin && npm run build`
