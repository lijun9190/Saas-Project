# 当前任务执行单

## 状态

- 来源：`outline.md`、`procedure.md`。
- 当前阶段：P1.1 Campaign 与线索培育。
- 执行规则：本文件仅保留下一轮待领取任务，已完成记录统一维护在 `procedure.md`。
- 当前状态：等待领取 P1.1.7。
- 下一步待领取：P1.1.7 完成 Campaign 与线索培育权限和报表验证。
- 当前目标：补齐 Campaign 与线索培育的租户隔离、负责人范围、线索转化归因、来源质量分析和响应时效指标验证，并确保报表口径继续由后端权限收敛。
- 暂缓范围：广告平台、外部营销自动化、邮件、短信、企微、钉钉、飞书、WhatsApp、微信、真实消息触达。
- 明确忽略：不得修改 `application.yml` 中默认激活 `dev` 的配置；不得主动读取 `.env`、凭据、密钥、Token 或证书文件。

## 后续待领取步骤

范围：

- 覆盖 Campaign 列表、详情统计和线索列表中普通成员、主管/管理员的租户隔离与负责人范围验证。
- 验证线索转客户后保留 Campaign 归因字段，并在客户/报表相关返回中可追踪来源。
- 补充来源质量分析和响应时效指标口径，至少覆盖 Campaign 关联线索数、转化数、转化率、评分和 SLA/首次响应统计。
- 前端报表或页面展示仅使用后端返回的受控统计，不在前端重新扩大租户或负责人范围。
- 页面文案不得承诺广告平台、真实消息触达或外部营销自动化能力。

验证：

- 前端 Campaign/线索行为测试：`node web-admin/tests/tenantCampaigns.test.js && node web-admin/tests/tenantLeadActions.test.js`
- 报表相关前端测试：`node web-admin/tests/tenantReportCenter.test.js && node web-admin/tests/tenantReports.test.js`
- 必要后端窄测：`mvn -f pom.xml -pl backend/saas-admin-api "-Dtest=TenantCampaignServiceTest,TenantLeadServiceTest,TenantLeadCommandServiceTest,TenantLeadConvertServiceTest" test`
- 差异检查：`git diff --check`
- 配置检查：确认未修改 `backend/saas-admin-api/src/main/resources/application.yml` 中默认激活 `dev` 的配置。
