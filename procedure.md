# CRM 租户运营后台与准商业交付闭环执行步骤

> 本文件覆盖上一轮租户业务配置中心与自助初始化闭环目标，用于推进平台方从“租户可自助配置”升级为“平台可交付、可运营、可跟踪租户使用健康”的准商业 SaaS 运营能力。本轮不接入真实支付、外部工单、外部 IM、外部 BI 或生产部署。

## 执行原则

- 每个步骤都必须产出可运行、可测试、可回退的增量能力。
- 后端能力必须优先补测试，先看到失败测试，再实现生产代码。
- 新增或修改的类、方法和关键业务逻辑必须添加简洁中文注释，说明业务意图或实现原因。
- 平台运营后台必须严格区分平台用户权限和租户用户权限，租户用户不得访问平台运营数据。
- 平台侧只能查看运营所需的租户状态、使用摘要和交付记录，不读取租户敏感业务明细、附件内容、Token、密钥或凭据。
- 租户生命周期状态第一版只做内部运营状态，不接真实支付、发票、合同签署或外部计费系统。
- 交付、健康度、运维检查和运营备注都必须写入审计或操作历史，便于追踪平台侧处理过程。
- 数据库结构改动必须同步更新 `backend/saas-admin-api/src/main/resources/db/schema.sql`，必要时新增受控补丁脚本；只要 MySQL 脚本有变动，任务完成前必须将对应变更同步应用到本地 `application-dev.yml` 指向的开发数据库，并验证本地库表、字段和关键索引与脚本一致。
- 已完成任务必须整体精简为一行高信号结果，可简要保留关键验收状态；不继续保留范围、建议文件、详细验证命令等执行展开内容。
- 连续执行多轮任务时，必须在本次连续执行范围全部完成并验证后统一提交一次代码；不允许每完成一轮就提交一次。
- 如只执行单轮任务，则该轮完成并验证后再提交；提交前必须确认 `git status`，提交信息必须使用中文。
- 不主动读取 `.env`、凭据、密钥、Token 或证书文件。
- 涉及 Git 提交时，提交信息必须使用中文。
- 本轮不引入 Redis 缓存，不接入真实支付、外部客服系统、外部 IM、邮件、短信、企微、钉钉、飞书、外部 BI 或生产部署。

## 业务边界

- 租户运营后台服务于平台方交付和运营管理，不替代租户内部 CRM 工作台。
- 租户使用健康度只基于平台可见聚合指标，不展示租户具体客户、合同、附件或业务备注明细。
- 交付状态第一版覆盖待初始化、已初始化、待培训、试用中、正式使用、暂停和归档，不做真实商业计费。
- 运维检查清单只做内部检查结果和处理建议，不自动修改租户配置或数据。
- 平台运营备注只记录平台对租户的交付跟进，不写入租户内部客户成功记录。

## 通用验证命令

- 租户运营后端窄范围测试：`mvn -f pom.xml -pl backend/saas-admin-api "-Dtest=PlatformTenantDeliveryServiceTest,PlatformTenantUsageHealthServiceTest,PlatformTenantOpsChecklistServiceTest" test`
- 租户生命周期和运营备注后端窄范围测试：`mvn -f pom.xml -pl backend/saas-admin-api "-Dtest=PlatformTenantLifecycleServiceTest,PlatformTenantOpsNoteServiceTest,PlatformTenantOpsAuditServiceTest" test`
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
- 本次连续执行已完成：1.1、1.2、1.3、1.4、2.1、2.2、2.3、2.4、3.1。

---

## 目标一：租户交付状态与运营工作台

目标：让平台运营人员能看到每个租户当前交付阶段、初始化结果、管理员状态和关键启用情况。

### 1.1 `[x]` 租户交付状态模型

已完成平台侧交付状态当前表与历史表、服务流转、平台权限校验、审计留痕和本地开发库结构同步；验证通过 `DatabaseSchemaTest,PlatformTenantDeliveryServiceTest`。

### 1.2 `[x]` 初始化结果与配置完成度聚合

已完成初始化状态、配置类别完整度、管理员账号登录状态、关键模块启用摘要和平台权限边界聚合；验证通过 `PlatformTenantDeliveryServiceTest,TenantInitializationTemplateServiceTest`。

### 1.3 `[x]` 平台租户交付工作台页面

已完成平台交付工作台页面、路由菜单、前端 API、后端聚合入口、筛选和敏感明细保护；验证通过 `platformTenantDeliveryWorkbench.test.js`、前端构建和交付后端入口测试。

### 1.4 `[x]` 交付状态流转与操作历史

已完成平台交付状态手动流转、原因校验、历史弹窗、控制器入口和审计/权限覆盖；验证通过交付服务/控制器测试、工作台 Node 测试和前端构建。

---

## 目标二：租户使用健康度与运维检查清单

目标：识别“创建了但没用起来”的租户，并给平台运营人员提供可执行的检查清单。

### 2.1 `[x]` 租户使用健康度指标

已完成平台租户使用健康度聚合服务，覆盖登录、成员、CRM、附件、自动化、报表使用、健康等级、原因建议和平台权限边界；验证通过 `PlatformTenantUsageHealthServiceTest`。

### 2.2 `[x]` 租户运维检查清单

已完成平台只读运维检查清单，覆盖初始化、默认配置、管理员登录、关键权限、附件容量、异常操作和敏感明细保护；验证通过 `PlatformTenantOpsChecklistServiceTest,PlatformTenantDeliveryServiceTest`。

### 2.3 `[x]` 健康度与检查清单前端接入

已完成交付工作台健康度聚合展示、异常筛选排序、检查清单详情、后端聚合入口和敏感明细保护；验证通过 `platformTenantUsageHealth.test.js`、交付工作台测试、控制器测试和前端构建。

### 2.4 `[x]` 健康度风险审计与趋势记录

已完成使用健康度查看审计、脱敏趋势记录和降级为高风险时的高风险审计记录；验证通过 `PlatformTenantUsageHealthServiceTest` 及运营控制器/检查清单组合测试。

---

## 目标三：租户生命周期、运营备注和跟进

目标：让平台方能管理租户试用、正式、暂停、归档等内部运营状态，并记录交付跟进过程。

### 3.1 `[x]` 租户生命周期状态管理

已完成平台内部生命周期状态流转、历史读取、原因校验、平台权限边界、交付状态分离和暂停/归档非破坏性审计；验证通过 `PlatformTenantLifecycleServiceTest,PlatformTenantDeliveryServiceTest`。

### 3.2 `[ ]` 平台运营备注与跟进记录

范围：

- 平台运营人员可给租户添加运营备注、交付问题、处理结果和下一步跟进时间。
- 备注支持软删除，删除后不在默认列表展示。
- 运营备注只属于平台侧，不进入租户 CRM 客户备注。
- 备注内容不得包含密码、Token、密钥或外部凭据。

建议文件：

- `PlatformTenantOpsNoteService.java`
- `PlatformTenantOpsNoteServiceTest.java`

验证：

- `mvn -f pom.xml -pl backend/saas-admin-api "-Dtest=PlatformTenantOpsNoteServiceTest,ConsoleAuditDetailSanitizerTest" test`

### 3.3 `[ ]` 运营跟进提醒与待办`

范围：

- 根据下一步跟进时间生成平台运营待办。
- 待办只在平台后台展示，不通知租户用户。
- 已完成、已取消和逾期待办必须可筛选。
- 重复保存备注不得生成重复待办。

验证：

- `mvn -f pom.xml -pl backend/saas-admin-api "-Dtest=PlatformTenantOpsNoteServiceTest,PlatformTenantOpsChecklistServiceTest" test`

### 3.4 `[ ]` 生命周期与备注前端接入

范围：

- 租户详情中展示生命周期状态、交付状态、运营备注、跟进记录和待办。
- 支持新增备注、软删除备注、更新跟进时间和标记待办完成。
- 页面必须提示本轮状态仅为内部运营状态，不代表真实支付或外部合同状态。

验证：

- `node web-admin/tests/platformTenantOpsNotes.test.js`
- `cd web-admin && npm run build`

---

## 目标四：准商业交付验收与风险收口

目标：把租户运营后台纳入准商业验收，明确平台侧可见范围、交付流程和暂缓外部系统边界。

### 4.1 `[ ]` 租户运营风险登记更新

范围：

- 风险登记新增平台越权查看租户明细、健康度误判、交付状态误操作、暂停归档误用、运营备注泄露敏感信息和检查清单误报风险。
- 每个风险必须包含影响、触发场景、缓解措施和验收方式。
- 明确平台侧只看聚合数据、操作审计、状态流转原因和备注脱敏是本轮关键门禁。

建议文件：

- `docs/real-crm-risk-register.md`
- `web-admin/tests/realCrmRiskRegister.test.js`

验证：

- `node web-admin/tests/realCrmRiskRegister.test.js`

### 4.2 `[ ]` 交付手工验收脚本更新

范围：

- 手工验收脚本覆盖租户交付工作台、初始化结果、配置完成度、使用健康度、运维检查清单、生命周期状态、运营备注和跟进待办。
- 明确本轮不承诺真实支付、外部工单、外部 IM、邮件、短信、外部 BI 或生产部署。
- 增加“平台用户可见范围”验收，确认不能直接查看租户敏感业务明细。

建议文件：

- `docs/real-crm-manual-acceptance-script.md`
- `web-admin/tests/realCrmManualAcceptanceScript.test.js`

验证：

- `node web-admin/tests/realCrmManualAcceptanceScript.test.js`

### 4.3 `[ ]` 后端全量测试和前端构建收口

范围：

- 跑租户交付、使用健康度、运维检查、生命周期、运营备注和审计相关后端窄测。
- 跑后端全量测试。
- 跑平台租户运营相关 Node 行为测试和前端构建。
- 完成后将本轮完成项精简写入“已完成任务”，并将 `plan.md` 更新到下一轮待领取步骤或全部完成状态。

验证：

- `mvn -f pom.xml -pl backend/saas-admin-api "-Dtest=PlatformTenantDeliveryServiceTest,PlatformTenantUsageHealthServiceTest,PlatformTenantOpsChecklistServiceTest,PlatformTenantLifecycleServiceTest,PlatformTenantOpsNoteServiceTest,PlatformTenantOpsAuditServiceTest" test`
- `mvn -f pom.xml -pl backend/saas-admin-api test`
- `node web-admin/tests/platformTenantDeliveryWorkbench.test.js`
- `node web-admin/tests/platformTenantUsageHealth.test.js`
- `node web-admin/tests/platformTenantOpsNotes.test.js`
- `cd web-admin && npm run build`
