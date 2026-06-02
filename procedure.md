# CRM 客户成功与续约经营闭环执行步骤

> 本文件覆盖上一轮文件资料与本地存储闭环目标，用于推进 CRM 从销售过程管理升级为客户健康、续约风险、客户成功工作台和经营指标闭环。本轮不接入外部沟通服务，不接入真实支付，不做生产部署。

## 执行原则

- 每个步骤都必须产出可运行、可测试、可回退的增量能力。
- 后端能力必须优先补服务层测试，先看到失败测试，再实现生产代码。
- 新增或修改的类、方法和关键业务逻辑必须添加简洁中文注释，说明业务意图或实现原因。
- 客户健康度、续约风险和经营指标必须优先使用系统内已有数据：客户、联系人、商机、合同、回款、工单、拜访、跟进任务、自动化日志和附件元数据。
- 风险评分必须可解释，不能只返回一个分数；必须给出风险原因、关联对象和建议动作。
- 自动生成的待办、通知或续约商机必须复用已完成的自动化真实动作执行器能力，并保留幂等保护。
- 数据库结构改动必须同步更新 `backend/saas-admin-api/src/main/resources/db/schema.sql`，必要时新增受控补丁脚本。
- 已完成任务必须整体精简为一行高信号结果，可简要保留关键验收状态；不继续保留范围、建议文件、详细验证命令等执行展开内容。
- 连续执行多轮任务时，必须在本次连续执行范围全部完成并验证后统一提交一次代码；不允许每完成一轮就提交一次。
- 如只执行单轮任务，则该轮完成并验证后再提交；提交前必须确认 `git status`，提交信息必须使用中文。
- 不主动读取 `.env`、凭据、密钥、Token 或证书文件。
- 涉及 Git 提交时，提交信息必须使用中文。
- 本轮不接入真实支付、邮件、电话、短信、日历、企微、钉钉、飞书、外部 BI、外部客户成功平台或生产部署。

## 业务边界

- 客户健康度只作为内部经营辅助，不作为自动扣费、自动封禁或外部通知依据。
- 续约风险预警第一版只做站内提醒、待办和续约商机建议，不触发外部消息。
- 健康分和风险等级必须支持人工查看原因，后续可调整规则权重。
- 客户成功工作台只展示当前租户、当前用户权限范围内的数据。
- 经营看板不得泄露跨租户数据，金额、数量和趋势统计都必须按租户隔离。

## 通用验证命令

- 客户成功后端窄范围测试：`mvn -f pom.xml -pl backend/saas-admin-api "-Dtest=TenantCustomerHealthServiceTest,TenantRenewalRiskServiceTest,TenantCustomerSuccessWorkbenchServiceTest" test`
- 续约经营后端窄范围测试：`mvn -f pom.xml -pl backend/saas-admin-api "-Dtest=TenantRenewalOpportunityServiceTest,TenantCustomerHandoffServiceTest,TenantCustomerSuccessMetricsServiceTest" test`
- 后端全量测试：`mvn -f pom.xml -pl backend/saas-admin-api test`
- 前端构建：`cd web-admin && npm run build`

---

## 已完成任务

- 自动化真实动作执行器：已完成动作契约、站内真实动作、触发接入、幂等保护、日志解释和风险验收更新，覆盖自动化 1.1-4.3。
- 文件资料与本地存储闭环：已完成 local provider、真实附件上传下载、鉴权审计、清理限额、客户/合同/工单/拜访资料入口和验收收口，覆盖文件资料 1.1-4.4。
- 客户健康度与续约风险识别底座：已完成客户健康聚合、健康分规则、健康查询接口和续约风险识别，覆盖 1.1、1.2、1.3、2.1；验证 `TenantCustomerHealthServiceTest`、`TenantCustomerHealthApiTest`、`TenantRenewalRiskServiceTest` 通过。
- 本次连续执行四轮已完成：1.1、1.2、1.3、2.1。

---

## 目标一：客户健康度与风险评分底座

目标：建立可解释的客户健康度模型，为续约预警、客户成功工作台和经营看板提供统一数据口径。

### 1.1 `[x]` 客户健康度数据聚合基线：已完成客户、合同、商机、工单、拜访、跟进任务和附件元数据聚合，并过滤租户、负责人范围和附件存储敏感字段。

### 1.2 `[x]` 健康分规则与等级口径：已完成健康/关注/风险/高风险评分规则，扣分原因包含关联对象类型、编号和建议动作。

### 1.3 `[x]` 客户健康度查询接口：已完成健康度分页、单客户详情和续约风险只读接口，保留分页筛选与登录态租户隔离。

---

## 目标二：续约风险预警与站内动作闭环

目标：让系统能识别即将续约或可能流失的客户，并通过站内动作推动负责人处理。

### 2.1 `[x]` 续约风险识别规则：已完成合同到期/过期、续约商机缺失/停滞、高风险工单和长期无拜访识别，输出风险等级、金额、原因和建议动作。

### 2.2 `[ ]` 续约风险站内提醒和待办

范围：

- 对高风险客户生成站内通知和跟进任务。
- 复用自动化真实动作执行器，保留动作级幂等保护。
- 同一客户、同一风险窗口不得重复生成相同待办。
- 通知内容只包含业务摘要，不包含敏感配置或文件路径。

验证：

- `mvn -f pom.xml -pl backend/saas-admin-api "-Dtest=TenantRenewalRiskServiceTest,TenantAutomationExecutionServiceTest" test`

### 2.3 `[ ]` 续约商机建议与创建

范围：

- 对即将到期且无续约商机的有效合同生成续约商机建议。
- 支持负责人确认后创建续约商机。
- 创建后写入来源合同、来源客户和建议原因。
- 重复点击或重复触发不得创建重复续约商机。

验证：

- `mvn -f pom.xml -pl backend/saas-admin-api "-Dtest=TenantRenewalOpportunityServiceTest,TenantRenewalRiskServiceTest" test`

### 2.4 `[ ]` 风险处理状态闭环

范围：

- 支持标记风险为处理中、已处理、暂不处理。
- 记录处理人、处理时间和处理备注。
- 已处理风险在新的风险窗口出现时可以重新生成。
- 风险处理记录必须纳入客户成功工作台统计。

验证：

- `mvn -f pom.xml -pl backend/saas-admin-api "-Dtest=TenantRenewalRiskServiceTest,TenantCustomerSuccessWorkbenchServiceTest" test`

---

## 目标三：客户成功工作台与交接闭环

目标：给销售、客服和客户成功角色提供一个可操作的客户经营入口，而不是只展示静态报表。

### 3.1 `[ ]` 客户成功工作台后端聚合

范围：

- 聚合高风险客户、即将到期客户、待续约商机、未处理工单、逾期跟进任务和最近拜访。
- 按当前用户角色和数据范围返回可见客户。
- 输出适合前端卡片、列表和筛选的结构化数据。

验证：

- `mvn -f pom.xml -pl backend/saas-admin-api "-Dtest=TenantCustomerSuccessWorkbenchServiceTest" test`

### 3.2 `[ ]` 客户成功工作台页面

范围：

- 新增客户成功工作台页面，展示风险客户、续约任务、待处理工单和最近客户活动。
- 支持按负责人、风险等级、到期窗口筛选。
- 页面入口遵循现有路由、权限和菜单风格。
- 移动端宽度下列表、按钮和金额字段不得遮挡。

建议文件：

- `web-admin/src/views`
- `web-admin/src/router`
- `web-admin/tests/tenantCustomerSuccessWorkbench.test.js`

验证：

- `node web-admin/tests/tenantCustomerSuccessWorkbench.test.js`
- `cd web-admin && npm run build`

### 3.3 `[ ]` 客户交接清单

范围：

- 支持销售向客户成功交接客户。
- 自动汇总联系人、合同、商机、工单、拜访、跟进任务、关键附件和风险说明。
- 交接清单支持确认、退回和备注。
- 交接过程写入审计日志。

验证：

- `mvn -f pom.xml -pl backend/saas-admin-api "-Dtest=TenantCustomerHandoffServiceTest,TenantCustomerHealthServiceTest" test`
- `node web-admin/tests/tenantCustomerHandoff.test.js`

### 3.4 `[ ]` 客户经营动作入口

范围：

- 在工作台支持创建跟进任务、进入客户 360、创建续约商机、查看风险详情和处理风险。
- 动作入口必须复用既有服务，不在前端伪造业务状态。
- 操作成功后刷新对应统计和列表。

验证：

- `mvn -f pom.xml -pl backend/saas-admin-api "-Dtest=TenantCustomerSuccessWorkbenchServiceTest,TenantRenewalRiskServiceTest" test`
- `node web-admin/tests/tenantCustomerSuccessWorkbench.test.js`

---

## 目标四：经营指标、验收和风险收口

目标：把客户成功和续约能力纳入准商业验收，使经营者能看到续约质量和客户风险变化。

### 4.1 `[ ]` 客户成功经营指标

范围：

- 统计续约风险金额、即将到期合同数、高风险客户数、健康分分布、工单未解决数、拜访覆盖率和跟进完成率。
- 支持按时间窗口、负责人和客户等级筛选。
- 指标口径必须写入文档或测试断言，避免页面和后端解释不一致。

验证：

- `mvn -f pom.xml -pl backend/saas-admin-api "-Dtest=TenantCustomerSuccessMetricsServiceTest" test`

### 4.2 `[ ]` 经营看板前端接入

范围：

- 在租户经营看板或客户成功工作台展示续约风险、健康分分布和待处理事项趋势。
- 图表和列表必须支持空状态、加载状态和错误状态。
- 不做外部 BI 集成。

验证：

- `node web-admin/tests/tenantCustomerSuccessMetrics.test.js`
- `cd web-admin && npm run build`

### 4.3 `[ ]` 风险登记和手工验收脚本更新

范围：

- 风险登记新增健康分误判、续约重复提醒、越权查看客户风险、风险金额口径不一致和自动化重复创建待办风险。
- 手工验收脚本覆盖健康度、续约预警、客户成功工作台、交接清单和经营指标。
- 明确本轮不承诺外部沟通集成、外部 BI、真实支付或生产部署。

建议文件：

- `docs/real-crm-risk-register.md`
- `docs/real-crm-manual-acceptance-script.md`

验证：

- `node web-admin/tests/realCrmRiskRegister.test.js`
- `node web-admin/tests/realCrmManualAcceptanceScript.test.js`

### 4.4 `[ ]` 后端全量测试和前端构建收口

范围：

- 跑客户成功和续约经营相关后端窄测。
- 跑后端全量测试。
- 跑前端构建。
- 完成后将本轮完成项精简写入“已完成任务”，并将 `plan.md` 更新到下一轮待领取步骤或全部完成状态。

验证：

- `mvn -f pom.xml -pl backend/saas-admin-api "-Dtest=TenantCustomerHealthServiceTest,TenantRenewalRiskServiceTest,TenantCustomerSuccessWorkbenchServiceTest,TenantCustomerSuccessMetricsServiceTest" test`
- `mvn -f pom.xml -pl backend/saas-admin-api test`
- `cd web-admin && npm run build`
