# 当前任务执行单

## 状态

- 来源：`outline.md`、`procedure.md`、`docs/crm-p0-id-input-inventory.md`、`docs/superpowers/plans/2026-06-09-crm-p0-selector-upgrade.md`
- 当前阶段：CRM P0.1 表单 ID 输入改造为选择器。
- 执行规则：本文件仅保留下一轮待领取任务，已完成记录统一维护在 `procedure.md`。
- 下一步待领取：P0.1.3 补齐租户成员选择数据源。
- 当前目标：按实施计划 Task 1 提供当前租户 active 成员、部门成员、可分配成员和部门选择数据源，普通成员只能看到允许协作或分配的范围；前端先补 API wrapper，不替换页面输入。
- 暂缓范围：真实支付、真实退款、真实收款对账、发票、税务、外部财务、邮件、电话、短信、日历、企微、钉钉、飞书、WhatsApp、微信、外部 OA、外部 BI、外部工单和生产部署。
- 明确忽略：不得修改 `application.yml` 中默认激活 `dev` 的配置。

## 后续待领取步骤

范围：

- 先补失败测试：`TenantMemberServiceTest`、`TenantConsoleControllerTest` 和 `web-admin/tests/tenantSelectorSources.test.js`，覆盖 active 成员、可分配成员、部门成员、部门选择和不提交 `tenantId`。
- 新增或扩展 `GET /api/tenant/members/selectable`、`GET /api/tenant/departments/selectable`，服务端从登录态租户和当前用户角色推导范围。
- 在 `web-admin/src/api/tenant.js` 新增 `fetchTenantSelectableMembers(params)` 和 `fetchTenantSelectableDepartments(params)`，不改页面输入。
- 本步骤完成后，只在 `procedure.md` 勾选 P0.1.3 并保留一行高信号摘要；再将 `plan.md` 更新为 P0.1.4。

验证：

- 后端窄范围测试：`mvn -f pom.xml -pl backend/saas-admin-api "-Dtest=TenantMemberServiceTest,TenantConsoleControllerTest" test`
- 前端静态测试：`node web-admin/tests/tenantSelectorSources.test.js`
- 确认未修改 `backend/saas-admin-api/src/main/resources/application.yml` 中默认激活 `dev` 的配置。
