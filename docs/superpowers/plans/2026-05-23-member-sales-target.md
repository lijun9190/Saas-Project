# 成员销售目标 Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** Build a four-iteration member monthly won-amount target loop for the CRM sales workbench without real payment integration.

**Architecture:** Add a tenant-scoped target table, model and mapper, expose tenant endpoints through existing `TenantConsoleController`, reuse `SaasConsoleQueryService` for validation/statistics, then connect the existing Vue2 sales workbench. Keep existing average target breakdown as fallback when a member target is missing.

**Tech Stack:** Spring Boot 2.7, MyBatis-Plus, JUnit 5/Mockito, Vue2, Element UI, Node static tests.

---

### Task 1: Target Persistence And Tenant API

**Files:**
- Create: `backend/saas-admin-api/src/main/java/com/aicode/saas/module/crm/model/MemberSalesTarget.java`
- Create: `backend/saas-admin-api/src/main/java/com/aicode/saas/module/crm/mapper/MemberSalesTargetMapper.java`
- Modify: `backend/saas-admin-api/src/main/resources/db/schema.sql`
- Modify: `backend/saas-admin-api/src/main/java/com/aicode/saas/service/SaasConsoleQueryService.java`
- Modify: `backend/saas-admin-api/src/main/java/com/aicode/saas/api/TenantConsoleController.java`
- Test: `backend/saas-admin-api/src/test/java/com/aicode/saas/SaasConsoleQueryServiceTest.java`
- Test: `backend/saas-admin-api/src/test/java/com/aicode/saas/DatabaseSchemaTest.java`

- [ ] Write failing tests for saving only current-tenant active member targets.
- [ ] Run the targeted Maven tests and confirm failure.
- [ ] Add table/model/mapper and service/controller endpoints.
- [ ] Run targeted tests and confirm pass.
- [ ] Update `plan.md` with round 1 completion and round 2 next content.

### Task 2: Workbench Completion Statistics

**Files:**
- Modify: `backend/saas-admin-api/src/main/java/com/aicode/saas/service/SaasConsoleQueryService.java`
- Test: `backend/saas-admin-api/src/test/java/com/aicode/saas/SaasConsoleQueryServiceTest.java`

- [ ] Write failing tests proving personal targets override average split and missing targets keep the fallback.
- [ ] Run targeted Maven tests and confirm failure.
- [ ] Update `workbenchMemberGoalBreakdown` and boss ranking rows with target fields.
- [ ] Run targeted tests and confirm pass.
- [ ] Update `plan.md` with round 2 completion and round 3 next content.

### Task 3: Frontend Target Maintenance

**Files:**
- Modify: `web-admin/src/api/tenant.js`
- Modify: `web-admin/src/views/SalesWorkbench.vue`
- Test: `web-admin/tests/tenantBossDashboard.test.js`

- [ ] Write failing Node static tests for target API wrappers and workbench UI strings.
- [ ] Run the Node test and confirm failure.
- [ ] Add API wrappers and the workbench target save controls.
- [ ] Run Node test and frontend build.
- [ ] Update `plan.md` with round 3 completion and round 4 next content.

### Task 4: Audit, Warning Summary, And Plan Closure

**Files:**
- Modify: `backend/saas-admin-api/src/main/java/com/aicode/saas/service/SaasConsoleQueryService.java`
- Modify: `web-admin/src/views/SalesWorkbench.vue`
- Modify: `plan.md`

- [ ] Write failing tests for target audit and low-attainment warning summary.
- [ ] Run targeted tests and confirm failure.
- [ ] Add audit writes and warning fields.
- [ ] Run backend targeted tests, frontend static tests, and build.
- [ ] Update `plan.md` final four-round summary.
