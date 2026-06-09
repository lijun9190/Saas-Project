# 当前任务执行单

## 状态

- 来源：`outline.md`、`procedure.md`、`docs/crm-p0-id-input-inventory.md`、`docs/superpowers/plans/2026-06-09-crm-p0-selector-upgrade.md`
- 当前阶段：CRM P0.1 表单 ID 输入改造为选择器。
- 执行规则：本文件仅保留下一轮待领取任务，已完成记录统一维护在 `procedure.md`。
- 下一步待领取：P0.1.7 完成选择器权限与回归验证。
- 当前目标：按实施计划 Task 6 补齐普通成员、部门主管、租户管理员的选择器可见范围回归，并验证关键写入接口不会因前端选择器上线而接受伪造 ID 越权。
- 暂缓范围：真实支付、真实退款、真实收款对账、发票、税务、外部财务、邮件、电话、短信、日历、企微、钉钉、飞书、WhatsApp、微信、外部 OA、外部 BI、外部工单和生产部署。
- 明确忽略：不得修改 `application.yml` 中默认激活 `dev` 的配置。

## 后续待领取步骤

范围：

- 增加或补强后端回归测试，覆盖普通成员、部门主管、租户管理员对成员、客户、商机、合同、工单、报价、导入任务和交接批次选择器的可见范围。
- 增加伪造 ID 写入防护回归，覆盖客户转移接收人、客户业务记录商机、交接复核和报表导出负责人筛选等关键入口。
- 增加前端静态回归，确认高频负责人、部门和业务对象输入已使用选择器，且 API wrapper 不提交 `tenantId`。
- 本步骤完成后，只在 `procedure.md` 勾选 P0.1.7 并保留一行高信号摘要；再将 `plan.md` 更新为 P0.2.1。

验证：

- 后端回归测试：`mvn -f pom.xml -pl backend/saas-admin-api "-Dtest=TenantCrmSelectorServiceTest,TenantDataScopeRegressionTest,TenantCustomerCommandServiceTest,TenantCustomerBusinessRecordServiceTest,TenantHandoverServiceTest,TenantReportExportServiceTest" test`
- 前端回归测试：`node web-admin/tests/tenantSelectorSources.test.js && node web-admin/tests/tenantCustomers.test.js && node web-admin/tests/tenantCustomerHandoff.test.js && node web-admin/tests/tenantReportCenter.test.js && node web-admin/tests/tenantImportCenter.test.js`
- 前端构建：`cd web-admin && npm run build`
- 确认未修改 `backend/saas-admin-api/src/main/resources/application.yml` 中默认激活 `dev` 的配置。
