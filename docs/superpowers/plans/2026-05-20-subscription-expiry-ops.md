# Platform Subscription Expiry Ops Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** Build a platform subscription-expiry operations workbench with filtered queues, CSV export, and audited manual reminder records.

**Architecture:** Reuse `SaasConsoleQueryService` for platform aggregation and `PlatformConsoleController` for REST endpoints. Frontend adds one Vue2 Element UI page wired through `web-admin/src/api/platform.js`, router, and sidebar.

**Tech Stack:** Spring Boot 2.7.x, MyBatis-Plus, JUnit 5, Mockito, Vue2, Vue Router, Element UI, Node-based frontend source tests.

---

## File Structure

- Modify `backend/saas-admin-api/src/main/java/com/aicode/saas/service/SaasConsoleQueryService.java`: add subscription expiry list, export, reminder audit helpers.
- Modify `backend/saas-admin-api/src/main/java/com/aicode/saas/api/PlatformConsoleController.java`: add three `/api/platform/subscription-expiries` endpoints.
- Modify `backend/saas-admin-api/src/test/java/com/aicode/saas/SaasConsoleQueryServiceTest.java`: add service tests for filtering, export, and reminder audit.
- Modify `backend/saas-admin-api/src/test/java/com/aicode/saas/SaasApiSecurityTest.java`: add platform API coverage.
- Modify `web-admin/src/api/platform.js`: add API methods.
- Modify `web-admin/src/router/index.js`: register page route.
- Modify `web-admin/src/App.vue`: add sidebar menu item.
- Create `web-admin/src/views/PlatformSubscriptionExpiries.vue`: build workbench page.
- Create `web-admin/tests/platformSubscriptionExpiries.test.js`: add frontend source tests.
- Modify `plan.md`: update progress and latest iteration summary after verification.

## Tasks

### Task 1: Backend Service Tests

- [ ] Add failing tests in `SaasConsoleQueryServiceTest`:
  - `shouldListPlatformSubscriptionExpiriesWithDefaultActionableStatuses`
  - `shouldFilterPlatformSubscriptionExpiriesByStatusPlanAndKeyword`
  - `shouldExportPlatformSubscriptionExpiriesAsSafeCsv`
  - `shouldRecordPlatformSubscriptionExpiryReminderAudit`
- [ ] Run:
  - `mvn -f backend\pom.xml -pl saas-admin-api "-Dtest=SaasConsoleQueryServiceTest#shouldListPlatformSubscriptionExpiriesWithDefaultActionableStatuses" test`
  - Expected first result: compilation failure or assertion failure because methods do not exist.

### Task 2: Backend Service Implementation

- [ ] Add `platformSubscriptionExpiries(String expiryStatus, String planCode, String keyword)`.
- [ ] Add `exportPlatformSubscriptionExpiries(String expiryStatus, String planCode, String keyword)`.
- [ ] Add `recordSubscriptionExpiryReminder(Long actorUserId, Long tenantId, Map<String, Object> body)`.
- [ ] Keep comments in Chinese for new public methods and key filtering/audit logic.
- [ ] Run:
  - `mvn -f backend\pom.xml -pl saas-admin-api "-Dtest=SaasConsoleQueryServiceTest" test`
  - Expected result: all service tests pass.

### Task 3: Backend API Tests And Controller

- [ ] Add failing API tests in `SaasApiSecurityTest` for platform list and reminder endpoints.
- [ ] Add controller methods in `PlatformConsoleController`.
- [ ] Run:
  - `mvn -f backend\pom.xml -pl saas-admin-api "-Dtest=SaasConsoleQueryServiceTest,SaasApiSecurityTest" test`
  - Expected result after implementation: all selected tests pass.

### Task 4: Frontend API, Route, Menu, Page Tests

- [ ] Create `web-admin/tests/platformSubscriptionExpiries.test.js` with assertions for:
  - API methods and endpoint paths.
  - `/platform/subscription-expiries` route and sidebar label `订阅到期`.
  - Page includes status, plan, keyword filters, export, reminder dialog, and no sensitive field names.
- [ ] Run:
  - `node web-admin\tests\platformSubscriptionExpiries.test.js`
  - Expected first result: failure because page and API methods do not exist.

### Task 5: Frontend Implementation

- [ ] Add API methods in `web-admin/src/api/platform.js`.
- [ ] Register route in `web-admin/src/router/index.js`.
- [ ] Add menu item in `web-admin/src/App.vue`.
- [ ] Create `web-admin/src/views/PlatformSubscriptionExpiries.vue` with table, filters, export, reminder dialog, loading states, and empty states.
- [ ] Run:
  - `node web-admin\tests\platformSubscriptionExpiries.test.js`
  - Expected result: all frontend source tests pass.

### Task 6: Verification, Plan Update, Commit

- [ ] Run:
  - `mvn -f backend\pom.xml -pl saas-admin-api test`
  - `node web-admin\tests\platformSubscriptionExpiries.test.js`
  - `npm run build` from `web-admin`
- [ ] Update `plan.md` with progress, completed items, incomplete items, next steps, and latest 8-module iteration summary.
- [ ] Commit with a Chinese message, for example:
  - `功能：新增订阅到期运营工作台`

