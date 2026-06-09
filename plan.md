# 当前任务执行单

## 状态

- 来源：`outline.md`、`procedure.md`、`docs/crm-p0-id-input-inventory.md`、`docs/superpowers/plans/2026-06-09-crm-p0-selector-upgrade.md`
- 当前阶段：CRM P0.1 表单 ID 输入改造为选择器。
- 执行规则：本文件仅保留下一轮待领取任务，已完成记录统一维护在 `procedure.md`。
- 下一步待领取：P0.1.6 前端替换高频业务对象 ID 输入。
- 当前目标：按实施计划 Task 4 新增 CRM 对象选择器组件，并优先替换客户详情业务记录商机 ID、客户成功交接批次 ID 等仍需人工输入业务对象编号的入口。
- 暂缓范围：真实支付、真实退款、真实收款对账、发票、税务、外部财务、邮件、电话、短信、日历、企微、钉钉、飞书、WhatsApp、微信、外部 OA、外部 BI、外部工单和生产部署。
- 明确忽略：不得修改 `application.yml` 中默认激活 `dev` 的配置。

## 后续待领取步骤

范围：

- 先补失败测试：`web-admin/tests/tenantSelectorSources.test.js`、`web-admin/tests/tenantCustomers.test.js`、`web-admin/tests/tenantCustomerSuccess.test.js`、`web-admin/tests/tenantImportCenter.test.js` 和 `web-admin/tests/tenantProductCatalog.test.js`，覆盖客户业务记录商机选择、客户成功交接批次选择、导入中心和报价/合同/工单行上下文兼容。
- 新增 `web-admin/src/components/crm/TenantCrmObjectSelect.vue`，支持远程搜索、清空、`objectType`、`customerId`、`ownerUserId`、`status`、`limit` 和 `value`，查询 `fetchTenantCrmSelectorOptions`。
- 将客户详情业务记录 `opportunityId` 数字输入替换为商机选择器，并按当前 `customerId` 过滤。
- 将客户成功交接确认/退回的 `handoffId` 手填输入替换为交接批次选择器。
- 保持导入任务、报价、合同和工单的行上下文动作，不引入新的手填 `jobId`、`quoteId`、`contractId` 或 `ticketId`。
- 本步骤完成后，只在 `procedure.md` 勾选 P0.1.6 并保留一行高信号摘要；再将 `plan.md` 更新为 P0.1.7。

验证：

- 前端静态与行为测试：`node web-admin/tests/tenantSelectorSources.test.js && node web-admin/tests/tenantCustomers.test.js && node web-admin/tests/tenantCustomerSuccess.test.js && node web-admin/tests/tenantImportCenter.test.js && node web-admin/tests/tenantProductCatalog.test.js`
- 确认未修改 `backend/saas-admin-api/src/main/resources/application.yml` 中默认激活 `dev` 的配置。
