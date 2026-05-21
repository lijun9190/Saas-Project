# Lead Quality Closeout Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** 收口线索导入基础清洗、重复跳过统计和浏览器本地筛选恢复，减少明显脏线索进入当前租户线索池。

**Architecture:** 后端继续复用 `SaasConsoleQueryService#importTenantLeads` 与现有 CSV 导入入口，在解析结果上补清洗统计和当前租户同名判断；前端继续在 `TenantLeads.vue` 内消费导入结果并通过 `localStorage` 保存现有筛选条件。实现不新增导入预检、合并规则或后端筛选方案。

**Tech Stack:** Spring Boot 2.7.x, MyBatis-Plus, JUnit 5, Mockito, Vue2, Element UI, Node assertion tests.

---

## File Map

- `backend/saas-admin-api/src/test/java/com/aicode/saas/SaasConsoleQueryServiceTest.java`  
  覆盖导入清洗、当前租户重名跳过和导入结果统计。
- `backend/saas-admin-api/src/main/java/com/aicode/saas/service/SaasConsoleQueryService.java`  
  承载线索 CSV 清洗、同批去重、当前租户已有重名判断和响应统计。
- `backend/saas-admin-api/src/test/java/com/aicode/saas/SaasApiSecurityTest.java`  
  保持导入接口租户边界回归，必要时补响应统计断言。
- `web-admin/tests/tenantLeadActions.test.js`  
  覆盖线索页导入结果提示与筛选本地保存的源码契约。
- `web-admin/src/api/tenant.js`  
  复用现有线索导入 API，若页面尚未接入则补函数导出。
- `web-admin/src/views/TenantLeads.vue`  
  展示导入清洗统计，并保存/恢复/清除最近筛选。
- `plan.md`  
  同步本轮完成事实、验证结果、未完成项和下一步。

### Task 1: Backend Import Cleaning Contract

**Files:**
- Modify: `backend/saas-admin-api/src/test/java/com/aicode/saas/SaasConsoleQueryServiceTest.java`
- Modify: `backend/saas-admin-api/src/main/java/com/aicode/saas/service/SaasConsoleQueryService.java`

- [ ] **Step 1: Write failing backend tests for cleaning and skip stats**

Add tests next to `shouldImportTenantLeadsFromCsvWithinCurrentTenantAndWriteAuditLog()`:

```java
@Test
@SuppressWarnings("unchecked")
void shouldCleanLeadImportRowsAndReturnSkipSummary() {
    // stub leadMapper.selectList(...) with no current-tenant duplicates
    Map<String, Object> result = service.importTenantLeads(88L, 10L, map(
            "content", "name,source\n  未来线索  ,  官网表单  \n\n未来线索,展会\n,活动\n"
    ));

    assertEquals(1, result.get("count"));
    assertEquals(2, result.get("skippedCount"));
    assertEquals(1, ((Map<String, Object>) result.get("skipReasons")).get("duplicateInFile"));
    assertEquals(1, ((Map<String, Object>) result.get("skipReasons")).get("invalidRow"));
    verify(leadMapper).insert(argThat(lead ->
            "未来线索".equals(lead.getName()) && "官网表单".equals(lead.getSource())));
}
```

```java
@Test
@SuppressWarnings("unchecked")
void shouldSkipCurrentTenantDuplicateLeadNamesDuringImport() {
    when(leadMapper.selectList(any(QueryWrapper.class))).thenReturn(Arrays.asList(
            new Lead(301L, 88L, "北辰线索", "官网表单", 10L),
            new Lead(401L, 99L, "其他租户线索", "官网表单", 10L)
    ));

    Map<String, Object> result = service.importTenantLeads(88L, 10L, map(
            "content", "name,source\n北辰线索,展会\n其他租户线索,活动\n"
    ));

    assertEquals(1, result.get("count"));
    assertEquals(1, result.get("skippedCount"));
    assertEquals(1, ((Map<String, Object>) result.get("skipReasons")).get("existingName"));
}
```

- [ ] **Step 2: Run backend test to verify RED**

Run:

```powershell
mvn -f backend\pom.xml -pl saas-admin-api "-Dtest=SaasConsoleQueryServiceTest" test
```

Expected: FAIL because current import rejects blank required names, has no skip statistics, and does not skip current-tenant existing duplicate names.

- [ ] **Step 3: Implement minimal import cleaning result**

Use a small private result shape inside `SaasConsoleQueryService` so parsing can return cleaned rows and counters:

```java
private Map<String, Object> leadImportResult(Long tenantId, List<Lead> leads,
                                             int invalidRowCount, int duplicateInFileCount,
                                             int existingNameCount) {
    int skippedCount = invalidRowCount + duplicateInFileCount + existingNameCount;
    return row(
            "tenantId", tenantId,
            "count", leads.size(),
            "skippedCount", skippedCount,
            "skipReasons", row(
                    "invalidRow", invalidRowCount,
                    "duplicateInFile", duplicateInFileCount,
                    "existingName", existingNameCount
            )
    );
}
```

Keep import behavior scoped:

```java
String name = optionalCsvColumn(columns, headerIndexes.get("name"));
String source = optionalCsvColumn(columns, headerIndexes.get("source"));
if (optionalString(name).isEmpty() || optionalString(source).isEmpty()) {
    invalidRowCount++;
    continue;
}
String cleanedName = optionalString(name);
String cleanedSource = optionalString(source);
if (!importNames.add(cleanedName)) {
    duplicateInFileCount++;
    continue;
}
```

Before inserts, load current-tenant lead names with `tenantQueryFactory.tenantLeads(tenantId)` or existing tenant-scoped query pattern, then skip names already present for the current tenant only.

- [ ] **Step 4: Run backend test to verify GREEN**

Run:

```powershell
mvn -f backend\pom.xml -pl saas-admin-api "-Dtest=SaasConsoleQueryServiceTest" test
```

Expected: PASS.

### Task 2: Import API Boundary Regression

**Files:**
- Modify: `backend/saas-admin-api/src/test/java/com/aicode/saas/SaasApiSecurityTest.java`
- Modify: `backend/saas-admin-api/src/main/java/com/aicode/saas/service/SaasConsoleQueryService.java`

- [ ] **Step 1: Write failing or strengthening API assertions**

Extend the existing `/api/tenant/crm/leads/import` security test so response stats stay visible while tenant binding remains server-side:

```java
mockMvc.perform(post("/api/tenant/crm/leads/import")
        .header("Authorization", "Bearer " + token)
        .contentType(MediaType.APPLICATION_JSON)
        .content("{\"tenantId\":999,\"content\":\"name,source\\n导入线索,官网表单\\n\"}"))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.data.tenantId").value(1))
        .andExpect(jsonPath("$.data.count").value(1))
        .andExpect(jsonPath("$.data.skippedCount").value(0));
```

- [ ] **Step 2: Run API test**

Run:

```powershell
mvn -f backend\pom.xml -pl saas-admin-api "-Dtest=SaasApiSecurityTest" test
```

Expected: PASS after Task 1 or FAIL only if response mapping omitted the new stats.

- [ ] **Step 3: Keep response and audit detail consistent**

Ensure import still audits imported count and returns skip reasons without leaking cross-tenant duplicate existence:

```java
writeTenantAuditLog(tenantId, actorUserId, "lead.imported",
        "导入线索 " + importRows.size() + " 条，跳过 " + skippedCount + " 条");
```

- [ ] **Step 4: Re-run focused API test**

Run:

```powershell
mvn -f backend\pom.xml -pl saas-admin-api "-Dtest=SaasApiSecurityTest" test
```

Expected: PASS.

### Task 3: Frontend Import Result and Filter Persistence

**Files:**
- Modify: `web-admin/tests/tenantLeadActions.test.js`
- Modify: `web-admin/src/api/tenant.js`
- Modify: `web-admin/src/views/TenantLeads.vue`

- [ ] **Step 1: Write failing frontend source-contract tests**

Add assertions to `tenantLeadActions.test.js`:

```javascript
assert(leadSource.includes('LEAD_FILTER_STORAGE_KEY'))
assert(leadSource.includes('restoreLeadFilters'))
assert(leadSource.includes('saveLeadFilters'))
assert(leadSource.includes('clearSavedLeadFilters'))
assert(leadSource.includes('skippedCount'))
assert(leadSource.includes('导入成功'))
```

If the page lacks a lead import API import, assert the API module exposes:

```javascript
assert.strictEqual(typeof api.importTenantLeads, 'function')
```

- [ ] **Step 2: Run frontend test to verify RED**

Run:

```powershell
node web-admin\tests\tenantLeadActions.test.js
```

Expected: FAIL until the page exposes import result handling and filter persistence helpers.

- [ ] **Step 3: Implement minimal API and page behavior**

Add API helper if absent:

```javascript
export function importTenantLeads(content) {
  return request.post('/api/tenant/crm/leads/import', { content })
}
```

Persist only the existing filter surface:

```javascript
const LEAD_FILTER_STORAGE_KEY = 'tenant-leads:last-filters'

saveLeadFilters() {
  window.localStorage.setItem(LEAD_FILTER_STORAGE_KEY, JSON.stringify({
    leadViewScope: this.leadViewScope,
    filters: this.filters
  }))
},
restoreLeadFilters() {
  const saved = JSON.parse(window.localStorage.getItem(LEAD_FILTER_STORAGE_KEY) || 'null')
  if (saved && saved.filters) {
    this.leadViewScope = saved.leadViewScope || 'team'
    this.filters = Object.assign({}, this.filters, saved.filters)
  }
}
```

Call save on search, restore before first fetch, and clear storage when clearing the filter state. When import succeeds, show a message like:

```javascript
const skippedCount = Number(result.skippedCount || 0)
this.$message.success(skippedCount
  ? `导入成功 ${result.count} 条，跳过 ${skippedCount} 条`
  : `导入成功 ${result.count} 条`)
```

- [ ] **Step 4: Run frontend test to verify GREEN**

Run:

```powershell
node web-admin\tests\tenantLeadActions.test.js
```

Expected: PASS.

### Task 4: Verification and Plan Update

**Files:**
- Modify: `plan.md`

- [ ] **Step 1: Run unified verification**

Run:

```powershell
mvn -f backend\pom.xml -pl saas-admin-api "-Dtest=SaasConsoleQueryServiceTest,SaasApiSecurityTest,DatabaseSchemaTest" test
node web-admin\tests\tenantLeadActions.test.js
npm run build
```

Expected: backend target tests pass, frontend lead test passes, frontend build passes or only reports existing build warnings.

- [ ] **Step 2: Update plan facts**

Update `plan.md`:

- Mark line-quality import cleaning and browser recent-filter restore as completed.
- Keep duplicate merge, import precheck and backend filter presets in未完成/下一步.
- Overwrite the latest 8-module iteration summary with this round's actual changes and verification result.
- State explicitly that services were not started and real MySQL integration was not run.

- [ ] **Step 3: Check diff and commit**

Run:

```powershell
git diff --check
git status --short
git add backend\saas-admin-api\src\main\java\com\aicode\saas\service\SaasConsoleQueryService.java backend\saas-admin-api\src\test\java\com\aicode\saas\SaasConsoleQueryServiceTest.java backend\saas-admin-api\src\test\java\com\aicode\saas\SaasApiSecurityTest.java web-admin\src\api\tenant.js web-admin\src\views\TenantLeads.vue web-admin\tests\tenantLeadActions.test.js plan.md
git commit -m "功能：收口线索导入质量处理"
```

Expected: one Chinese implementation commit with only this round's backend, frontend, test and plan changes.
