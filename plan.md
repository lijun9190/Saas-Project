# 当前任务执行单

## 状态

- 来源：`outline.md`、`procedure.md`。
- 当前阶段：P1.1 Campaign 与线索培育。
- 执行规则：本文件仅保留下一轮待领取任务，已完成记录统一维护在 `procedure.md`。
- 当前状态：等待领取 P1.1.6。
- 下一步待领取：P1.1.6 增强线索培育工作流。
- 当前目标：增强线索列表、详情、行动入口和导入映射，使其支持 Campaign、评分、SLA、培育阶段和无效原因，并继续服从后端租户与负责人范围。
- 暂缓范围：广告平台、外部营销自动化、邮件、短信、企微、钉钉、飞书、WhatsApp、微信、真实消息触达。
- 明确忽略：不得修改 `application.yml` 中默认激活 `dev` 的配置；不得主动读取 `.env`、凭据、密钥、Token 或证书文件。

## 后续待领取步骤

范围：

- 线索列表和详情展示结构化 Campaign、培育阶段、评分、SLA、首次响应和无效原因字段。
- 新增/编辑线索行动入口支持选择可用 Campaign，并维护培育阶段、评分、SLA、首次响应和无效原因。
- 导入字段映射支持 Campaign、Campaign ID、评分、SLA、培育阶段和无效原因，并保持旧 CSV 兼容。
- 页面统计和筛选不得在前端扩大租户、负责人或状态范围，Campaign 可选项必须来自后端受控接口。
- 页面文案不得承诺广告平台、真实消息触达或外部营销自动化能力。

验证：

- 前端线索行为测试：`node web-admin/tests/tenantLeadActions.test.js && node web-admin/tests/tenantLeads.test.js`
- 前端 Campaign 行为回归：`node web-admin/tests/tenantCampaigns.test.js`
- 必要后端窄测：`mvn -f pom.xml -pl backend/saas-admin-api "-Dtest=TenantLeadServiceTest,TenantLeadCommandServiceTest,TenantLeadImportExportServiceTest" test`
- 差异检查：`git diff --check`
- 配置检查：确认未修改 `backend/saas-admin-api/src/main/resources/application.yml` 中默认激活 `dev` 的配置。
