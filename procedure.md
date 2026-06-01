# CRM 自动化真实动作执行器执行步骤

> 本文件覆盖上一轮已完成的真实 CRM 高频能力目标，用于推进自动化从“规则登记和执行日志”升级为“站内真实动作执行器”。本轮仍不接入真实支付，也不接入邮件、电话、短信、日历、企微、钉钉、飞书等外部沟通系统。

## 执行原则

- 每个步骤都必须产出可运行、可测试、可回退的增量能力。
- 后端能力必须优先补服务层测试，先看到失败测试，再实现生产代码。
- 新增或修改的类、方法和关键业务逻辑必须添加简洁中文注释，说明业务意图或实现原因。
- 自动化动作只执行站内能力，包括跟进任务、站内通知、对象标签、客户生命周期、负责人分配和续约商机。
- 数据库结构改动必须同步更新 `backend/saas-admin-api/src/main/resources/db/schema.sql`，必要时新增受控补丁脚本。
- 已完成任务必须整体精简为一行高信号结果，可简要保留关键验收状态；不继续保留范围、建议文件、详细验证命令等执行展开内容。
- 连续执行多轮任务时，必须在本次连续执行范围全部完成并验证后统一提交一次代码；不允许每完成一轮就提交一次。
- 如只执行单轮任务，则该轮完成并验证后再提交；提交前必须确认 `git status`，提交信息必须使用中文。
- 不主动读取 `.env`、凭据、密钥、Token 或证书文件。
- 涉及 Git 提交时，提交信息必须使用中文。
- 本轮不接入真实支付，也不实现真实外部消息、电话、邮件、日历或企业 IM 集成。

## 通用验证命令

- 自动化后端窄范围测试：`mvn -f pom.xml -pl backend/saas-admin-api "-Dtest=TenantAutomationExecutionServiceTest" test`
- 相关服务窄范围测试：`mvn -f pom.xml -pl backend/saas-admin-api "-Dtest=TenantAutomationServiceTest,TenantAutomationConditionServiceTest,TenantNotificationServiceTest,TenantTagServiceTest,TenantContractRenewalServiceTest,TenantLeadAssignmentServiceTest" test`
- 后端全量测试：`mvn -f pom.xml -pl backend/saas-admin-api test`
- 前端构建：`cd web-admin && npm run build`

---

## 已完成任务

本次连续执行三轮已完成：1.1、1.2、2.1-2.6。

---

## 目标一：动作执行契约与日志口径

目标：先把自动化执行器的真实动作边界和日志口径锁定，替换“扩展动作只写日志”的旧语义。

### 1.1 `[x]` 动作真实执行测试基线

已完成：真实动作测试覆盖任务、通知、打标、生命周期、负责人、线索分配和续约商机，并保留商机阶段与新线索兼容回归；验证 `TenantAutomationExecutionServiceTest` 通过。

### 1.2 `[x]` 动作结果模型与日志口径

已完成：执行器统一 `ActionResult`、成功/跳过/失败日志数量口径和失败详情脱敏截断；验证自动化执行器与条件服务窄测通过。

---

## 目标二：站内真实动作落地

目标：把自动化支持的动作逐步接到现有站内领域服务，形成真正可运营的 CRM 自动化闭环。

### 2.1 `[x]` `create_follow_task` 真实创建跟进任务

已完成：对象触发规则真实创建跟进任务，来源绑定触发对象并按标题做重复保护；验证执行器和跟进任务服务窄测通过。

### 2.2 `[x]` `create_notification` 和 `notify_owner` 真实创建站内通知

已完成：通知动作复用站内通知服务，支持配置接收人与对象负责人通知并保留来源对象；验证执行器和通知服务窄测通过。

### 2.3 `[x]` `tag_object` 真实绑定对象标签

已完成：标签动作复用标签服务绑定客户、线索和商机标签，创建数按实际新增关系统计；验证执行器和标签服务窄测通过。

### 2.4 `[x]` `change_customer_lifecycle` 真实更新客户生命周期

已完成：客户生命周期动作通过客户命令服务更新白名单阶段并写入生命周期历史；验证执行器和客户命令服务窄测通过。

### 2.5 `[x]` `assign_owner` 和 `assign_lead` 真实分配负责人

已完成：客户、商机和线索分配复用对应领域服务，保留成员校验、历史和审计口径；验证执行器、线索分配、客户命令和商机批量操作窄测通过。

### 2.6 `[x]` `create_renewal_opportunity` 真实创建续约商机

已完成：合同对象触发续约商机创建并在成功日志保留来源合同和新商机编号；验证执行器和合同续约服务窄测通过。

---

## 目标三：触发接入与幂等保护

目标：让自动化真实动作被现有业务事件稳定触发，并避免重复执行污染数据。

### 3.1 `[ ]` 商机阶段变化触发兼容回归

范围：

- 保留当前 `opportunity_stage_changed` 对 `create_follow_task` 的兼容行为。
- 阶段未变化、规则阶段不匹配、管道不匹配时不执行动作。
- 既有任务重复时只写跳过日志。

验证：

- `mvn -f pom.xml -pl backend/saas-admin-api "-Dtest=TenantAutomationExecutionServiceTest,TenantOpportunityCommandServiceTest" test`

### 3.2 `[ ]` 新线索创建分配规则回归

范围：

- 保留当前 `lead_created` 对 `assign_lead` 的兼容行为。
- 指定成员、按负载和轮询策略继续由线索分配服务统一写负责人、历史和首次跟进任务。
- 自动化执行失败不得破坏线索创建主流程。

验证：

- `mvn -f pom.xml -pl backend/saas-admin-api "-Dtest=TenantAutomationExecutionServiceTest,TenantLeadAssignmentServiceTest,TenantLeadCommandServiceTest" test`

### 3.3 `[ ]` 客户、合同、任务对象触发统一真实执行

范围：

- 梳理现有调用 `executeObjectTriggeredRules` 的入口，补齐客户沉睡、生命周期变化、合同到期、商机临期、任务逾期等站内触发点。
- 每个触发点传入最小必要 facts，不传敏感内容。
- 对象类型、对象 ID、负责人、金额、阶段、优先级等 facts 必须由服务端可信数据构造。

验证：

- `mvn -f pom.xml -pl backend/saas-admin-api "-Dtest=TenantAutomationExecutionServiceTest,TenantSalesWorkbenchQueryServiceTest,TenantContractRenewalServiceTest,TenantCustomerSuccessDashboardServiceTest" test`

### 3.4 `[ ]` 动作级幂等和重复保护

范围：

- 重复保护不再只依赖日志文本模糊匹配，优先使用规则编码、对象类型、对象 ID、动作类型和接收人或负责人组合判断。
- 任务、通知、标签和续约商机必须各自有可验证的幂等路径。
- 重复保护命中后写跳过日志，并返回 `skippedCount`。

验证：

- `mvn -f pom.xml -pl backend/saas-admin-api "-Dtest=TenantAutomationExecutionServiceTest,TenantNotificationServiceTest,TenantTagServiceTest,TenantContractRenewalServiceTest" test`

---

## 目标四：验收与风险收口

目标：将自动化真实动作执行器纳入准商业风险、验收脚本和回归验证。

### 4.1 `[ ]` 自动化执行日志可解释

范围：

- 自动化执行日志列表能区分成功、跳过和失败。
- 日志详情展示动作类型、对象类型、对象 ID 和数量，不展示敏感内容。
- 前端自动化规则页保留执行日志入口，不要求新增外部通知或外部投递能力。

验证：

- `mvn -f pom.xml -pl backend/saas-admin-api "-Dtest=TenantAutomationServiceTest,TenantAutomationExecutionServiceTest" test`
- `node web-admin/tests/tenantAutomationRules.test.js`

### 4.2 `[ ]` 风险登记和手工验收脚本更新

范围：

- 更新真实 CRM 风险登记，新增自动化误触发、重复触发、越权分配和敏感日志风险。
- 更新手工验收脚本，加入创建规则、触发动作、检查任务/通知/标签/生命周期/续约商机的步骤。
- 文档不得承诺外部邮件、电话、短信、日历或企业 IM 集成。

建议文件：

- `docs/real-crm-risk-register.md`
- `docs/real-crm-manual-acceptance-script.md`

验证：

- `node web-admin/tests/realCrmRiskRegister.test.js`
- `node web-admin/tests/realCrmManualAcceptanceScript.test.js`

### 4.3 `[ ]` 后端相关测试与前端构建收口

范围：

- 跑自动化执行器相关后端窄测。
- 跑后端全量测试。
- 跑前端构建，确认自动化页面未被接口变更破坏。
- 完成后将本轮完成项精简写入“已完成任务”，并将 `plan.md` 更新到下一轮待领取步骤或全部完成状态。

验证：

- `mvn -f pom.xml -pl backend/saas-admin-api "-Dtest=TenantAutomationExecutionServiceTest,TenantAutomationServiceTest,TenantAutomationConditionServiceTest" test`
- `mvn -f pom.xml -pl backend/saas-admin-api test`
- `cd web-admin && npm run build`
