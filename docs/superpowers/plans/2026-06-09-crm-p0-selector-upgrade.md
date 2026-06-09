# CRM P0.1 选择器改造 Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** 把租户 CRM 高频负责人、客户、商机、合同、工单、导入批次、交接批次和报价 ID 输入改造成受权限约束的选择器。

**Architecture:** 先补齐后端选择器数据源，所有选项接口都从登录态租户和当前用户角色推导范围，不接收前端 `tenantId`。前端新增小型可复用选择器组件，再逐步替换客户、客户成功、报表、客户详情业务记录和低频配置页中的直接 ID 输入，提交接口仍保留后端二次校验。

**Tech Stack:** Spring Boot 2.7, MyBatis-Plus, Spring Security, JUnit 5/Mockito, Vue 2, Element UI, Node static tests.

---

## Context

- 盘点来源：`docs/crm-p0-id-input-inventory.md`
- 当前入口：`plan.md` 的 P0.1.3
- 不改范围：真实支付、真实退款、发票、税务、外部沟通、外部审批、外部 BI、外部工单和生产部署。
- 安全约束：选择器只是交互入口，客户、线索、商机、合同、工单、报价、交接和导入批次的读取/写入权限必须由后端兜底。

## File Map

- Backend controller: `backend/saas-admin-api/src/main/java/com/aicode/saas/api/TenantConsoleController.java`
- Backend customer controller: `backend/saas-admin-api/src/main/java/com/aicode/saas/api/TenantCustomerController.java`
- Member services: `backend/saas-admin-api/src/main/java/com/aicode/saas/service/TenantMemberService.java`, `TenantOrgUnitService.java`, `TenantDataScopeService.java`
- CRM object services: `TenantCustomerQueryService.java`, `TenantLeadService.java`, `TenantOpportunityQueryService.java`, `TenantContractService.java`, `TenantTicketService.java`, `TenantQuoteService.java`, `TenantImportJobService.java`, `TenantHandoverService.java`
- Frontend API: `web-admin/src/api/tenant.js`
- Frontend selectors: `web-admin/src/components/crm/TenantMemberSelect.vue`, `TenantDepartmentSelect.vue`, `TenantCrmObjectSelect.vue`
- High-priority pages: `TenantCustomers.vue`, `tenant-customers/CustomerOwnershipActions.vue`, `TenantCustomerSuccess.vue`, `TenantReportCenter.vue`
- Secondary pages: `TenantLeadForms.vue`, `TenantBusinessGoals.vue`, `TenantAutomationRules.vue`

### Task 1: P0.1.3 Member And Department Selector Sources

**Files:**
- Modify: `backend/saas-admin-api/src/main/java/com/aicode/saas/api/TenantConsoleController.java`
- Modify: `backend/saas-admin-api/src/main/java/com/aicode/saas/service/TenantMemberService.java`
- Modify: `backend/saas-admin-api/src/main/java/com/aicode/saas/service/TenantOrgUnitService.java`
- Modify: `backend/saas-admin-api/src/main/java/com/aicode/saas/service/TenantDataScopeService.java`
- Modify: `web-admin/src/api/tenant.js`
- Test: `backend/saas-admin-api/src/test/java/com/aicode/saas/TenantMemberServiceTest.java`
- Test: `backend/saas-admin-api/src/test/java/com/aicode/saas/TenantConsoleControllerTest.java`
- Create: `web-admin/tests/tenantSelectorSources.test.js`

- [ ] Write failing backend tests proving `/api/tenant/members/selectable` returns only current-tenant active members, supports `scope=assignable`, `scope=department`, `departmentId`, and keyword search.
- [ ] Write failing backend tests proving `/api/tenant/departments/selectable` returns only current-tenant departments and ignores any submitted `tenantId`.
- [ ] Write failing frontend static test proving `tenant.js` exports `fetchTenantSelectableMembers(params)` and `fetchTenantSelectableDepartments(params)` and does not send `tenantId`.
- [ ] Run: `mvn -f pom.xml -pl backend/saas-admin-api "-Dtest=TenantMemberServiceTest,TenantConsoleControllerTest" test`; expected result before implementation: FAIL on missing selectable endpoints/service methods.
- [ ] Run: `node web-admin/tests/tenantSelectorSources.test.js`; expected result before implementation: FAIL on missing API wrappers.
- [ ] Implement controller endpoints `GET /api/tenant/members/selectable` and `GET /api/tenant/departments/selectable`; add Chinese comments on new methods explaining login tenant and data range intent.
- [ ] Implement service methods that derive tenant/user from authenticated context, filter inactive members, and use `TenantDataScopeService` for assignable/member-visible ranges.
- [ ] Add frontend wrappers `fetchTenantSelectableMembers` and `fetchTenantSelectableDepartments`.
- [ ] Run the same Maven and Node commands; expected result after implementation: PASS.

### Task 2: P0.1.4 CRM Object Selector Sources

**Files:**
- Create: `backend/saas-admin-api/src/main/java/com/aicode/saas/service/TenantCrmSelectorService.java`
- Modify: `backend/saas-admin-api/src/main/java/com/aicode/saas/api/TenantConsoleController.java`
- Modify: `web-admin/src/api/tenant.js`
- Create: `backend/saas-admin-api/src/test/java/com/aicode/saas/TenantCrmSelectorServiceTest.java`
- Test: `backend/saas-admin-api/src/test/java/com/aicode/saas/TenantConsoleControllerTest.java`
- Test: `web-admin/tests/tenantSelectorSources.test.js`

- [ ] Write failing tests for `TenantCrmSelectorService` covering object types `customer`, `lead`, `opportunity`, `contract`, `ticket`, `quote`, `import_job`, `handoff`.
- [ ] Write failing tests proving ordinary members cannot select objects outside their data scope while department managers and tenant admins get their permitted ranges.
- [ ] Write failing Node tests proving `fetchTenantCrmSelectorOptions(objectType, params)` URL-encodes `objectType`, supports `keyword`, `customerId`, `ownerUserId`, `status`, `limit`, and never sends `tenantId`.
- [ ] Run: `mvn -f pom.xml -pl backend/saas-admin-api "-Dtest=TenantCrmSelectorServiceTest,TenantConsoleControllerTest" test`; expected result before implementation: FAIL on missing selector service and endpoint.
- [ ] Run: `node web-admin/tests/tenantSelectorSources.test.js`; expected result before implementation: FAIL on missing object selector wrapper.
- [ ] Implement `TenantCrmSelectorService` with a small option DTO shape `{ id, label, subtitle, objectType, status }`; add a Chinese class comment and method comments.
- [ ] Add `GET /api/tenant/crm/selectors/{objectType}` in `TenantConsoleController`, rejecting unsupported object types with a business error and never accepting `tenantId`.
- [ ] Reuse existing object services/mappers for filtering; do not add schema changes in this task.
- [ ] Add frontend wrapper `fetchTenantCrmSelectorOptions`.
- [ ] Run the same Maven and Node commands; expected result after implementation: PASS.

### Task 3: P0.1.5 High-Frequency Owner And Department Inputs

**Files:**
- Create: `web-admin/src/components/crm/TenantMemberSelect.vue`
- Create: `web-admin/src/components/crm/TenantDepartmentSelect.vue`
- Modify: `web-admin/src/views/TenantCustomers.vue`
- Modify: `web-admin/src/views/tenant-customers/CustomerOwnershipActions.vue`
- Modify: `web-admin/src/views/TenantCustomerSuccess.vue`
- Modify: `web-admin/src/views/TenantReportCenter.vue`
- Test: `web-admin/tests/tenantSelectorSources.test.js`
- Test: `web-admin/tests/tenantCustomers.test.js`
- Test: `web-admin/tests/tenantCustomerHandoff.test.js`
- Test: `web-admin/tests/tenantReportCenter.test.js`

- [ ] Write failing Node tests proving customer create/edit no longer contains `label="负责人ID"` or `请输入负责人ID`, and uses `TenantMemberSelect`.
- [ ] Write failing Node tests proving customer transfer no longer contains `接收人ID` numeric input and uses member selector with assignable scope.
- [ ] Write failing Node tests proving customer success owner filter, handoff from owner, and handoff to owner use member selectors.
- [ ] Write failing Node tests proving report center owner and department filters use `TenantMemberSelect` and `TenantDepartmentSelect`.
- [ ] Run: `node web-admin/tests/tenantSelectorSources.test.js && node web-admin/tests/tenantCustomers.test.js && node web-admin/tests/tenantCustomerHandoff.test.js && node web-admin/tests/tenantReportCenter.test.js`; expected result before implementation: FAIL on missing selectors/replacements.
- [ ] Implement `TenantMemberSelect.vue` with remote search, clearable state, `scope`, `departmentId`, `value` props, and comments before non-trivial remote loading and value hydration methods.
- [ ] Implement `TenantDepartmentSelect.vue` with remote search and clearable state.
- [ ] Replace high-priority owner/department direct inputs in the four pages while preserving submitted field names `ownerUserId`, `toOwnerUserId`, `fromOwnerUserId`, and `departmentId`.
- [ ] Run the same Node commands; expected result after implementation: PASS.

### Task 4: P0.1.6 High-Frequency Business Object Inputs

**Files:**
- Create: `web-admin/src/components/crm/TenantCrmObjectSelect.vue`
- Modify: `web-admin/src/views/TenantCustomers.vue`
- Modify: `web-admin/src/views/TenantCustomerSuccess.vue`
- Modify: `web-admin/src/views/TenantImportCenter.vue`
- Modify: `web-admin/src/views/TenantOpportunities.vue`
- Test: `web-admin/tests/tenantSelectorSources.test.js`
- Test: `web-admin/tests/tenantCustomers.test.js`
- Test: `web-admin/tests/tenantCustomerSuccess.test.js`
- Test: `web-admin/tests/tenantImportCenter.test.js`
- Test: `web-admin/tests/tenantProductCatalog.test.js`

- [ ] Write failing Node tests proving customer business record no longer uses a numeric `商机ID` input and uses `TenantCrmObjectSelect` with `object-type="opportunity"` and current `customerId`.
- [ ] Write failing Node tests proving handoff confirm/reject uses `TenantCrmObjectSelect` with `object-type="handoff"` instead of free-text batch ID input.
- [ ] Write failing Node tests proving import center exposes selector-ready import job wrapper usage only for backend-returned jobs, without a manual `jobId` input.
- [ ] Write failing Node tests proving quote/contract actions continue to use row context and do not introduce manual `quoteId` or `contractId` inputs.
- [ ] Run: `node web-admin/tests/tenantSelectorSources.test.js && node web-admin/tests/tenantCustomers.test.js && node web-admin/tests/tenantCustomerSuccess.test.js && node web-admin/tests/tenantImportCenter.test.js && node web-admin/tests/tenantProductCatalog.test.js`; expected result before implementation: FAIL on missing object selector/replacements.
- [ ] Implement `TenantCrmObjectSelect.vue` with remote search, `objectType`, `customerId`, `ownerUserId`, `status`, `limit`, `value` props, and comments before remote loading and value hydration methods.
- [ ] Replace customer business record `opportunityId` numeric input with opportunity selector filtered by current customer.
- [ ] Replace handoff review `handoffId` text input with handoff selector filtered to pending/reviewable batches.
- [ ] Keep import job, quote, contract and ticket row-context actions as display/action flows; only wire selector wrappers where an actual chooser is needed.
- [ ] Run the same Node commands; expected result after implementation: PASS.

### Task 5: Secondary Inputs And Compatibility Cleanup

**Files:**
- Modify: `web-admin/src/views/TenantLeadForms.vue`
- Modify: `web-admin/src/views/TenantBusinessGoals.vue`
- Modify: `web-admin/src/views/TenantAutomationRules.vue`
- Create: `web-admin/tests/tenantLeadForms.test.js`
- Test: `web-admin/tests/tenantBusinessGoals.test.js`
- Test: `web-admin/tests/tenantAutomationRules.test.js`

- [ ] Add or update failing static tests for lead form default owner, business goal department/owner fields, and automation owner condition.
- [ ] Run: `node web-admin/tests/tenantLeadForms.test.js && node web-admin/tests/tenantBusinessGoals.test.js && node web-admin/tests/tenantAutomationRules.test.js`; expected result before implementation: FAIL on remaining direct ID inputs.
- [ ] Replace default owner, goal department, goal owner, and automation owner condition inputs with the reusable selectors while preserving payload compatibility.
- [ ] Run the same Node commands; expected result after implementation: PASS.

### Task 6: P0.1.7 Permissions And Regression Gate

**Files:**
- Modify: `backend/saas-admin-api/src/test/java/com/aicode/saas/TenantCrmSelectorServiceTest.java`
- Modify: `backend/saas-admin-api/src/test/java/com/aicode/saas/TenantDataScopeRegressionTest.java`
- Modify: `web-admin/tests/tenantSelectorSources.test.js`
- Modify: `procedure.md`
- Modify: `plan.md`

- [ ] Add regression tests for ordinary member, department manager, and tenant admin selector visibility across member, customer, opportunity, contract, ticket, quote, import job, and handoff objects.
- [ ] Add tests proving forged IDs still fail existing write APIs: customer transfer receiver, customer business record opportunity, handoff review, report export owner filter.
- [ ] Run: `mvn -f pom.xml -pl backend/saas-admin-api "-Dtest=TenantCrmSelectorServiceTest,TenantDataScopeRegressionTest,TenantCustomerCommandServiceTest,TenantCustomerBusinessRecordServiceTest,TenantHandoverServiceTest,TenantReportExportServiceTest" test`; expected result: PASS.
- [ ] Run: `node web-admin/tests/tenantSelectorSources.test.js && node web-admin/tests/tenantCustomers.test.js && node web-admin/tests/tenantCustomerHandoff.test.js && node web-admin/tests/tenantReportCenter.test.js && node web-admin/tests/tenantImportCenter.test.js`; expected result: PASS.
- [ ] Run: `cd web-admin && npm run build`; expected result: PASS.
- [ ] Mark P0.1.3-P0.1.7 complete in `procedure.md` only after the above evidence is present; update `plan.md` to P0.2.1.
- [ ] Commit once with a Chinese commit message for the full continuous P0.1 selector range.

## Self-Review

- Spec coverage: P0.1.3 is covered by Task 1, P0.1.4 by Task 2, P0.1.5 by Tasks 3 and 5, P0.1.6 by Task 4, P0.1.7 by Task 6.
- Placeholder scan: no placeholder keyword or unspecified task remains.
- Type consistency: frontend wrappers use `fetchTenantSelectableMembers`, `fetchTenantSelectableDepartments`, and `fetchTenantCrmSelectorOptions`; Vue components preserve current payload field names.
