# 当前任务执行单

## 状态

- 来源：`outline.md`、`procedure.md`、`docs/crm-p0-id-input-inventory.md`、`docs/superpowers/plans/2026-06-09-crm-p0-selector-upgrade.md`
- 当前阶段：CRM P0.1 表单 ID 输入改造为选择器。
- 执行规则：本文件仅保留下一轮待领取任务，已完成记录统一维护在 `procedure.md`。
- 下一步待领取：P0.1.4 补齐 CRM 对象选择数据源。
- 当前目标：按实施计划 Task 2 提供客户、线索、商机、合同、工单、报价、导入批次和交接批次搜索接口，服务端按登录态租户、角色和数据范围过滤；前端先补统一 API wrapper，不替换页面输入。
- 暂缓范围：真实支付、真实退款、真实收款对账、发票、税务、外部财务、邮件、电话、短信、日历、企微、钉钉、飞书、WhatsApp、微信、外部 OA、外部 BI、外部工单和生产部署。
- 明确忽略：不得修改 `application.yml` 中默认激活 `dev` 的配置。

## 后续待领取步骤

范围：

- 先补失败测试：`TenantCrmSelectorServiceTest`、`TenantConsoleControllerTest` 和 `web-admin/tests/tenantSelectorSources.test.js`，覆盖 `customer`、`lead`、`opportunity`、`contract`、`ticket`、`quote`、`import_job`、`handoff` 对象类型。
- 新增 `TenantCrmSelectorService` 和 `GET /api/tenant/crm/selectors/{objectType}`，统一返回 `{ id, label, subtitle, objectType, status }` 选择器选项。
- 在 `web-admin/src/api/tenant.js` 新增 `fetchTenantCrmSelectorOptions(objectType, params)`，使用 `pathSegment` 编码对象类型且不提交 `tenantId`。
- 本步骤完成后，只在 `procedure.md` 勾选 P0.1.4 并保留一行高信号摘要；再将 `plan.md` 更新为 P0.1.5。

验证：

- 后端窄范围测试：`mvn -f pom.xml -pl backend/saas-admin-api "-Dtest=TenantCrmSelectorServiceTest,TenantConsoleControllerTest" test`
- 前端静态测试：`node web-admin/tests/tenantSelectorSources.test.js`
- 确认未修改 `backend/saas-admin-api/src/main/resources/application.yml` 中默认激活 `dev` 的配置。
