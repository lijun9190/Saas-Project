# CRM 租户业务配置中心与自助初始化闭环执行步骤

> 本文件覆盖上一轮报表导出与经营分析闭环目标，用于推进 CRM 从“功能完整”升级为“租户可自助配置、可初始化落地、可审计回滚”的准商业配置能力。本轮不做复杂低代码平台，不接入外部 HR、外部 BI、真实支付、外部消息或生产部署。

## 执行原则

- 每个步骤都必须产出可运行、可测试、可回退的增量能力。
- 后端能力必须优先补测试，先看到失败测试，再实现生产代码。
- 新增或修改的类、方法和关键业务逻辑必须添加简洁中文注释，说明业务意图或实现原因。
- 配置能力必须受租户隔离、角色权限、动作权限和审计约束，前端不能作为安全边界。
- 租户配置只能影响当前租户，不得修改平台默认模板或其他租户数据。
- 第一版只做受控配置项，不做任意表单设计器、任意脚本、任意 SQL 或插件系统。
- 高风险配置变更必须记录变更前后差异、操作人、影响范围和审计日志。
- 数据库结构改动必须同步更新 `backend/saas-admin-api/src/main/resources/db/schema.sql`，必要时新增受控补丁脚本；只要 MySQL 脚本有变动，任务完成前必须将对应变更同步应用到本地 `application-dev.yml` 指向的开发数据库，并验证本地库表、字段和关键索引与脚本一致。
- 已完成任务必须整体精简为一行高信号结果，可简要保留关键验收状态；不继续保留范围、建议文件、详细验证命令等执行展开内容。
- 连续执行多轮任务时，必须在本次连续执行范围全部完成并验证后统一提交一次代码；不允许每完成一轮就提交一次。
- 如只执行单轮任务，则该轮完成并验证后再提交；提交前必须确认 `git status`，提交信息必须使用中文。
- 不主动读取 `.env`、凭据、密钥、Token 或证书文件。
- 涉及 Git 提交时，提交信息必须使用中文。
- 本轮不引入 Redis 缓存，不接入外部组织架构同步、外部审批、外部 BI、真实支付、邮件、短信、企微、钉钉或飞书。

## 业务边界

- 租户业务配置中心第一版覆盖字典、阶段、字段显示、编号规则、业务规则和初始化模板，不做全量低代码。
- 字段配置只允许控制列表显示、排序、必填和只读提示，不允许租户动态创建数据库字段。
- 业务规则配置只覆盖明确白名单规则，例如公海回收天数、续约提醒提前天数、单文件限制、目标周期默认值。
- 初始化模板只用于新租户或明确执行的租户初始化，不自动覆盖已有租户配置。
- 配置恢复第一版支持查看历史和恢复默认值，不做任意时间点全量回滚。

## 通用验证命令

- 配置中心后端窄范围测试：`mvn -f pom.xml -pl backend/saas-admin-api "-Dtest=TenantBusinessConfigServiceTest,TenantDictionaryConfigServiceTest,TenantFieldConfigServiceTest" test`
- 编号规则与初始化后端窄范围测试：`mvn -f pom.xml -pl backend/saas-admin-api "-Dtest=TenantNumberingRuleServiceTest,TenantInitializationTemplateServiceTest,TenantConfigAuditServiceTest" test`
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
- 本次连续执行五轮已完成：1.1、1.2、1.3、1.4、2.1。

---

## 目标一：租户字典与阶段配置

目标：先把租户最常需要调整的业务字典和阶段口径从硬编码或默认数据中抽出，形成受控配置中心底座。

### 1.1 `[x]` 配置中心模型与权限基线

已完成租户配置模型、权限动作、平台默认只读、租户覆盖、恢复默认值和脱敏审计，窄测覆盖配置读写、租户隔离和审计。

### 1.2 `[x]` 租户业务字典配置

已完成客户、合同、工单、拜访和标签等受控字典配置服务，支持默认回退、租户覆盖和停用替代删除。

### 1.3 `[x]` 销售与服务阶段配置

已完成商机、客户生命周期、工单和合同阶段配置服务，支持默认阶段、赢输单语义、排序启停和默认阶段依赖保护。

### 1.4 `[x]` 配置中心前端页面

已完成租户配置中心页面、路由、权限菜单、前端 API 和移动端基础适配，覆盖配置、字典、阶段和字段显示入口。

---

## 目标二：字段显示与业务规则配置

目标：让租户能在受控范围内调整页面字段、编号规则和常用业务规则，减少开发介入。

### 2.1 `[x]` 列表字段显示配置

已完成客户、线索、商机、合同和工单列表字段显示配置，保存时按后端白名单校验并限定租户级或用户级作用域。

### 2.2 `[ ]` 表单必填和只读提示配置

范围：

- 支持客户、线索、商机、合同的受控必填规则配置。
- 第一版只做前端提示和后端白名单校验，不做动态数据库字段。
- 系统关键字段不得被配置为非必填或隐藏。
- 后端保存时必须校验配置规则，避免前端绕过。

验证：

- `mvn -f pom.xml -pl backend/saas-admin-api "-Dtest=TenantFieldConfigServiceTest,TenantCustomerCommandServiceTest,TenantLeadCommandServiceTest" test`

### 2.3 `[ ]` 自动编号规则配置

范围：

- 支持客户编号、合同编号、工单编号和拜访计划编号规则。
- 编号规则支持前缀、日期片段、递增序列和最小位数。
- 同一租户同一对象类型必须保证编号唯一。
- 编号生成失败不得创建半成品业务记录。

建议文件：

- `TenantNumberingRuleService.java`
- `TenantNumberingRuleServiceTest.java`

验证：

- `mvn -f pom.xml -pl backend/saas-admin-api "-Dtest=TenantNumberingRuleServiceTest,TenantCustomerCommandServiceTest,TenantContractServiceTest" test`

### 2.4 `[ ]` 租户业务规则配置

范围：

- 支持公海回收天数、续约提醒提前天数、客户沉睡天数、单文件大小限制和经营目标默认周期配置。
- 所有规则必须有默认值、最小值、最大值和业务说明。
- 规则变更只影响后续计算，不改写历史审计和历史业务记录。
- 自动化、客户成功、附件和经营目标读取规则时保持租户隔离。

验证：

- `mvn -f pom.xml -pl backend/saas-admin-api "-Dtest=TenantBusinessRuleConfigServiceTest,TenantCustomerPoolServiceTest,TenantRenewalRiskServiceTest,TenantAttachmentQuotaServiceTest" test`

---

## 目标三：租户初始化模板与恢复默认值

目标：让新租户可以快速获得可用配置，让已有租户能安全查看历史、恢复默认值并理解影响范围。

### 3.1 `[ ]` 平台默认配置模板

范围：

- 建立平台默认模板，包含基础字典、销售阶段、客户生命周期、编号规则、业务规则和默认报表视图。
- 默认模板只允许平台管理员维护，租户管理员只能查看继承结果。
- 模板内容必须可测试，避免新租户初始化后缺少关键配置。

建议文件：

- `TenantInitializationTemplateService.java`
- `TenantInitializationTemplateServiceTest.java`
- `backend/saas-admin-api/src/main/resources/db/schema.sql`

验证：

- `mvn -f pom.xml -pl backend/saas-admin-api "-Dtest=DatabaseSchemaTest,TenantInitializationTemplateServiceTest" test`

### 3.2 `[ ]` 新租户初始化配置应用

范围：

- 新租户创建或首次进入时应用默认模板。
- 初始化过程必须幂等，重复执行不得创建重复字典、阶段、编号规则或报表视图。
- 初始化失败必须返回明确错误并保留可重试状态。
- 初始化不得覆盖租户已修改配置。

验证：

- `mvn -f pom.xml -pl backend/saas-admin-api "-Dtest=TenantInitializationTemplateServiceTest,PlatformTenantServiceTest" test`

### 3.3 `[ ]` 配置历史与恢复默认值

范围：

- 记录配置变更历史，包含变更前值、变更后值、操作人、时间和原因。
- 支持单项配置恢复平台默认值。
- 恢复前展示影响范围，例如会影响哪些表单、筛选、报表或自动化判断。
- 恢复默认值必须写入审计。

验证：

- `mvn -f pom.xml -pl backend/saas-admin-api "-Dtest=TenantConfigHistoryServiceTest,TenantConfigAuditServiceTest" test`

### 3.4 `[ ]` 初始化和恢复前端入口

范围：

- 配置中心展示当前配置来源：平台默认、租户覆盖或用户视图。
- 支持查看配置历史、恢复默认值和查看影响范围。
- 新租户初始化状态在租户设置页展示。
- 恢复操作必须有二次确认。

验证：

- `node web-admin/tests/tenantConfigInitialization.test.js`
- `cd web-admin && npm run build`

---

## 目标四：验收、风险和收口

目标：把租户自助配置纳入准商业验收，避免配置错误、越权修改和初始化覆盖已有数据。

### 4.1 `[ ]` 配置风险登记更新

范围：

- 风险登记新增配置越权、跨租户配置污染、字段配置绕过权限、编号重复、阶段停用破坏流程、初始化覆盖已有配置和恢复默认值误操作风险。
- 每个风险必须包含影响、触发场景、缓解措施和验收方式。
- 明确动作权限、审计、白名单、幂等初始化和恢复确认是本轮关键门禁。

建议文件：

- `docs/real-crm-risk-register.md`
- `web-admin/tests/realCrmRiskRegister.test.js`

验证：

- `node web-admin/tests/realCrmRiskRegister.test.js`

### 4.2 `[ ]` 手工验收脚本更新

范围：

- 手工验收脚本覆盖字典配置、阶段配置、字段配置、编号规则、业务规则、初始化模板、配置历史和恢复默认值。
- 明确本轮不承诺低代码表单设计器、外部组织同步、外部 BI、真实支付、外部消息或生产部署。
- 增加新租户初始化验收路径和已有租户配置变更验收路径。

建议文件：

- `docs/real-crm-manual-acceptance-script.md`
- `web-admin/tests/realCrmManualAcceptanceScript.test.js`

验证：

- `node web-admin/tests/realCrmManualAcceptanceScript.test.js`

### 4.3 `[ ]` 后端全量测试和前端构建收口

范围：

- 跑租户配置、字典阶段、字段规则、编号规则、初始化模板和配置审计相关后端窄测。
- 跑后端全量测试。
- 跑配置中心相关 Node 行为测试和前端构建。
- 完成后将本轮完成项精简写入“已完成任务”，并将 `plan.md` 更新到下一轮待领取步骤或全部完成状态。

验证：

- `mvn -f pom.xml -pl backend/saas-admin-api "-Dtest=TenantBusinessConfigServiceTest,TenantDictionaryConfigServiceTest,TenantFieldConfigServiceTest,TenantNumberingRuleServiceTest,TenantInitializationTemplateServiceTest,TenantConfigAuditServiceTest" test`
- `mvn -f pom.xml -pl backend/saas-admin-api test`
- `node web-admin/tests/tenantBusinessConfig.test.js`
- `node web-admin/tests/tenantFieldConfig.test.js`
- `node web-admin/tests/tenantConfigInitialization.test.js`
- `cd web-admin && npm run build`
