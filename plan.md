# 当前任务执行单

## 状态

- 来源：`outline.md`、`procedure.md`、`docs/crm-p0-id-input-inventory.md`、`docs/superpowers/plans/2026-06-09-crm-p0-selector-upgrade.md`
- 当前阶段：CRM P0.1 表单 ID 输入改造为选择器。
- 执行规则：本文件仅保留下一轮待领取任务，已完成记录统一维护在 `procedure.md`。
- 下一步待领取：P0.1.5 前端替换高频负责人 ID 输入。
- 当前目标：按实施计划 Task 3 新增成员和部门选择器组件，并优先替换客户新增/编辑、客户转移、客户交接、线索分配、商机负责人和客户成功筛选中的负责人或部门 ID 输入。
- 暂缓范围：真实支付、真实退款、真实收款对账、发票、税务、外部财务、邮件、电话、短信、日历、企微、钉钉、飞书、WhatsApp、微信、外部 OA、外部 BI、外部工单和生产部署。
- 明确忽略：不得修改 `application.yml` 中默认激活 `dev` 的配置。

## 后续待领取步骤

范围：

- 先补失败测试：`web-admin/tests/tenantSelectorSources.test.js`、`web-admin/tests/tenantCustomers.test.js`、`web-admin/tests/tenantCustomerHandoff.test.js` 和 `web-admin/tests/tenantReportCenter.test.js`，覆盖客户新增/编辑、客户转移、客户成功负责人筛选/交接和报表负责人/部门筛选。
- 新增 `web-admin/src/components/crm/TenantMemberSelect.vue`，支持远程搜索、清空、`scope`、`departmentId` 和 `value`，查询 `fetchTenantSelectableMembers`。
- 新增 `web-admin/src/components/crm/TenantDepartmentSelect.vue`，支持远程搜索、清空和 `value`，查询 `fetchTenantSelectableDepartments`。
- 替换高频负责人/部门直接 ID 输入，同时保持提交字段名 `ownerUserId`、`toOwnerUserId`、`fromOwnerUserId` 和 `departmentId` 不变。
- 本步骤完成后，只在 `procedure.md` 勾选 P0.1.5 并保留一行高信号摘要；再将 `plan.md` 更新为 P0.1.6。

验证：

- 前端静态与行为测试：`node web-admin/tests/tenantSelectorSources.test.js && node web-admin/tests/tenantCustomers.test.js && node web-admin/tests/tenantCustomerHandoff.test.js && node web-admin/tests/tenantReportCenter.test.js`
- 确认未修改 `backend/saas-admin-api/src/main/resources/application.yml` 中默认激活 `dev` 的配置。
