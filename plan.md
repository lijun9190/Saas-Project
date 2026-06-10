# 当前任务执行单

## 状态

- 来源：`outline.md`、`procedure.md`。
- 当前阶段：P1.1 Campaign 与线索培育。
- 执行规则：本文件仅保留下一轮待领取任务，已完成记录统一维护在 `procedure.md`。
- 当前状态：P1.1.4 已完成，本轮按用户要求暂停，不继续领取下一项。
- 下一步待领取：P1.1.5 增加 Campaign 前端管理页。
- 当前目标：为租户后台增加 Campaign 管理页面，支持 Campaign 列表、详情、创建编辑、启停、关联线索统计和转化结果展示，并继续服从后端租户与负责人范围。
- 暂缓范围：广告平台、外部营销自动化、邮件、短信、企微、钉钉、飞书、WhatsApp、微信、真实消息触达。
- 明确忽略：不得修改 `application.yml` 中默认激活 `dev` 的配置；不得主动读取 `.env`、凭据、密钥、Token 或证书文件。

## 后续待领取步骤

范围：

- 增加租户侧 Campaign 管理入口、路由和页面，复用现有 `fetchTenantCampaigns`、`fetchTenantCampaignDetail`、`createTenantCampaign`、`updateTenantCampaign`、`updateTenantCampaignStatus` API。
- Campaign 列表支持关键词、状态、负责人、来源、渠道和时间窗口筛选，并展示预算、批次、负责人、状态、时间窗口等字段。
- Campaign 详情展示基础信息、关联线索统计和转化结果占位，统计必须来自后端或已受控的租户范围数据，不在前端扩大权限。
- 创建/编辑弹窗或页面只提交业务字段，不提交 `tenantId`，启停操作展示明确状态反馈。
- 页面文案不得承诺广告平台、真实消息触达或外部营销自动化能力。

验证：

- 前端 Campaign 行为测试：`node web-admin/tests/tenantCampaigns.test.js`
- 前端线索行为回归：`node web-admin/tests/tenantLeadActions.test.js`
- 必要后端窄测：`mvn -f pom.xml -pl backend/saas-admin-api "-Dtest=TenantCampaignServiceTest,TenantLeadServiceTest,TenantLeadCommandServiceTest" test`
- 差异检查：`git diff --check`
- 配置检查：确认未修改 `backend/saas-admin-api/src/main/resources/application.yml` 中默认激活 `dev` 的配置。
