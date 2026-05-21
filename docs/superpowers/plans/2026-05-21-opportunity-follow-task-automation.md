# 商机跟进任务自动生成 Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** 让商机 `nextFollowAt` 在服务端自动维护一条当前待完成跟进任务，并在改期、清空和成交流失时同步收口。

**Architecture:** 复用现有商机写入入口和 `crm_follow_task` 任务模型，在 `SaasConsoleQueryService` 内增加只面向商机来源 pending 任务的同步逻辑。安全边界继续以租户范围查询和已校验商机归属为准，测试先覆盖创建、改期和关闭路径，再更新 `plan.md` 记录本轮真实完成度。

**Tech Stack:** Spring Boot 2.7.x, MyBatis-Plus, JUnit 5, Mockito, Maven, Markdown

---

## File Map

- Modify `backend/saas-admin-api/src/test/java/com/aicode/saas/SaasApiSecurityTest.java`
  - 为商机自动生成跟进任务补安全与行为测试。
- Modify `backend/saas-admin-api/src/main/java/com/aicode/saas/module/crm/model/FollowTask.java`
  - 为已有 pending 任务提供更新截止时间能力，保持状态与更新时间一致。
- Modify `backend/saas-admin-api/src/main/java/com/aicode/saas/service/SaasConsoleQueryService.java`
  - 在商机创建、编辑和阶段变更入口同步商机来源的 pending 跟进任务。
- Modify `plan.md`
  - 更新跟进任务模块、当前 P0 和八模块本轮总结。

### Task 1: 创建商机时生成自动待办

**Files:**
- Modify: `backend/saas-admin-api/src/test/java/com/aicode/saas/SaasApiSecurityTest.java`
- Modify: `backend/saas-admin-api/src/main/java/com/aicode/saas/service/SaasConsoleQueryService.java`

- [ ] **Step 1: Write the failing security test**

Add a test near the existing opportunity creation tests:

```java
/**
 * 验证商机创建时的下次跟进时间会沉淀为当前租户内的待办任务，租户和负责人都继承已校验商机。
 */
@Test
void shouldCreateOpportunityFollowTaskFromNextFollowAt() throws Exception {
    Customer customer = new Customer(901L, 1L, "年度客户", "direct", 10L);
    when(customerMapper.selectOne(any(QueryWrapper.class))).thenReturn(customer);
    doAnswer(invocation -> {
        Opportunity opportunity = invocation.getArgument(0);
        ReflectionTestUtils.setField(opportunity, "id", 801L);
        return 1;
    }).when(opportunityMapper).insert(any(Opportunity.class));

    mockMvc.perform(post("/api/tenant/crm/opportunities")
                    .header(HttpHeaders.AUTHORIZATION, tenantBearerToken())
                    .contentType(MediaType.APPLICATION_JSON)
                    .content("{\"customerId\":901,\"name\":\"年度采购\",\"amountCent\":880000,\"stage\":\"proposal\",\"expectedCloseDate\":\"2026-06-30\",\"nextFollowAt\":\"2026-05-24T15:00:00\"}"))
            .andExpect(status().isOk());

    ArgumentCaptor<FollowTask> taskCaptor = ArgumentCaptor.forClass(FollowTask.class);
    verify(followTaskMapper).insert(taskCaptor.capture());
    FollowTask task = taskCaptor.getValue();
    assertEquals(1L, task.getTenantId());
    assertEquals(10L, task.getOwnerUserId());
    assertEquals("opportunity", task.getSourceType());
    assertEquals(801L, task.getSourceId());
    assertEquals(LocalDateTime.of(2026, 5, 24, 15, 0), task.getDueAt());
    assertEquals("pending", task.getStatus());
}
```

- [ ] **Step 2: Run the focused test and verify RED**

Run:

```powershell
mvn -f backend\pom.xml -pl saas-admin-api "-Dtest=SaasApiSecurityTest#shouldCreateOpportunityFollowTaskFromNextFollowAt" test
```

Expected: FAIL because creating an opportunity does not yet insert a follow task.

- [ ] **Step 3: Implement the minimal create path**

In `SaasConsoleQueryService`, add a private helper that creates a task when an open opportunity has `nextFollowAt`:

```java
/**
 * 为仍需跟进的商机创建自动待办，任务归属完全继承已校验的商机数据。
 */
private void createOpportunityFollowTaskIfNeeded(Opportunity opportunity) {
    if (!"open".equals(opportunity.getStatus()) || opportunity.getNextFollowAt() == null) {
        return;
    }
    FollowTask task = new FollowTask(null, opportunity.getTenantId(), opportunity.getOwnerUserId(),
            "opportunity", opportunity.getId(), "跟进商机：" + opportunity.getName(),
            "商机下次跟进时间自动生成", opportunity.getNextFollowAt());
    requireFollowTaskMapper().insert(task);
}
```

Call it immediately after `requireOpportunityMapper().insert(opportunity);` in `createTenantOpportunity`.

- [ ] **Step 4: Run the focused test and verify GREEN**

Run:

```powershell
mvn -f backend\pom.xml -pl saas-admin-api "-Dtest=SaasApiSecurityTest#shouldCreateOpportunityFollowTaskFromNextFollowAt" test
```

Expected: PASS.

### Task 2: 编辑商机同步 pending 待办

**Files:**
- Modify: `backend/saas-admin-api/src/test/java/com/aicode/saas/SaasApiSecurityTest.java`
- Modify: `backend/saas-admin-api/src/main/java/com/aicode/saas/module/crm/model/FollowTask.java`
- Modify: `backend/saas-admin-api/src/main/java/com/aicode/saas/service/SaasConsoleQueryService.java`

- [ ] **Step 1: Write failing tests for reschedule and history preservation**

Add these tests near the existing opportunity edit tests:

```java
/**
 * 验证商机改期时会同步当前待完成任务，不让工作台继续展示旧截止时间。
 */
@Test
void shouldReschedulePendingOpportunityFollowTaskWhenOpportunityChanges() throws Exception {
    Opportunity opportunity = new Opportunity(801L, 1L, 901L, "年度采购", 10L,
            880000, "proposal", LocalDate.of(2026, 6, 30), LocalDateTime.of(2026, 5, 24, 15, 0));
    FollowTask task = new FollowTask(701L, 1L, 10L, "opportunity", 801L,
            "跟进商机：年度采购", "商机下次跟进时间自动生成", LocalDateTime.of(2026, 5, 24, 15, 0));
    when(opportunityMapper.selectOne(any(QueryWrapper.class))).thenReturn(opportunity);
    when(followTaskMapper.selectOne(any(QueryWrapper.class))).thenReturn(task);

    mockMvc.perform(patch("/api/tenant/crm/opportunities/801")
                    .header(HttpHeaders.AUTHORIZATION, tenantBearerToken())
                    .contentType(MediaType.APPLICATION_JSON)
                    .content("{\"name\":\"年度采购\",\"amountCent\":880000,\"stage\":\"proposal\",\"expectedCloseDate\":\"2026-06-30\",\"nextFollowAt\":\"2026-05-26T10:30:00\"}"))
            .andExpect(status().isOk());

    verify(followTaskMapper).updateById(argThat(updated ->
            Long.valueOf(701L).equals(updated.getId())
                    && LocalDateTime.of(2026, 5, 26, 10, 30).equals(updated.getDueAt())
                    && "pending".equals(updated.getStatus())));
}

/**
 * 验证商机已有完成历史时，新的跟进计划补建待办而不是改写已完成任务。
 */
@Test
void shouldCreateNewOpportunityFollowTaskWhenOnlyCompletedHistoryExists() throws Exception {
    Opportunity opportunity = new Opportunity(801L, 1L, 901L, "年度采购", 10L,
            880000, "proposal", LocalDate.of(2026, 6, 30), LocalDateTime.of(2026, 5, 24, 15, 0));
    when(opportunityMapper.selectOne(any(QueryWrapper.class))).thenReturn(opportunity);
    when(followTaskMapper.selectOne(any(QueryWrapper.class))).thenReturn(null);

    mockMvc.perform(patch("/api/tenant/crm/opportunities/801")
                    .header(HttpHeaders.AUTHORIZATION, tenantBearerToken())
                    .contentType(MediaType.APPLICATION_JSON)
                    .content("{\"name\":\"年度采购\",\"amountCent\":880000,\"stage\":\"proposal\",\"expectedCloseDate\":\"2026-06-30\",\"nextFollowAt\":\"2026-05-27T09:00:00\"}"))
            .andExpect(status().isOk());

    verify(followTaskMapper).insert(argThat(created ->
            "opportunity".equals(created.getSourceType())
                    && Long.valueOf(801L).equals(created.getSourceId())
                    && LocalDateTime.of(2026, 5, 27, 9, 0).equals(created.getDueAt())));
}
```

- [ ] **Step 2: Run focused tests and verify RED**

Run:

```powershell
mvn -f backend\pom.xml -pl saas-admin-api "-Dtest=SaasApiSecurityTest#shouldReschedulePendingOpportunityFollowTaskWhenOpportunityChanges+shouldCreateNewOpportunityFollowTaskWhenOnlyCompletedHistoryExists" test
```

Expected: FAIL because follow tasks are not yet queried or updated during opportunity edit.

- [ ] **Step 3: Add the minimal pending task reschedule model behavior**

In `FollowTask`, add:

```java
/**
 * 同步自动任务的新截止时间，保持 pending 状态用于今日待办继续追踪。
 */
public void reschedule(LocalDateTime dueAt, LocalDateTime updatedAt) {
    this.status = "pending";
    this.dueAt = dueAt;
    this.updatedAt = updatedAt;
}
```

- [ ] **Step 4: Add upsert sync logic for opportunity edits**

In `SaasConsoleQueryService`, add helpers that only select the current pending task:

```java
/**
 * 同步商机当前待完成任务，避免改期后工作台继续展示旧计划。
 */
private void syncOpportunityFollowTask(Opportunity opportunity) {
    FollowTask pendingTask = pendingOpportunityFollowTask(opportunity);
    if (!"open".equals(opportunity.getStatus()) || opportunity.getNextFollowAt() == null) {
        closePendingOpportunityFollowTask(pendingTask);
        return;
    }
    if (pendingTask == null) {
        createOpportunityFollowTaskIfNeeded(opportunity);
        return;
    }
    pendingTask.reschedule(opportunity.getNextFollowAt(), LocalDateTime.now());
    requireFollowTaskMapper().updateById(pendingTask);
}

/**
 * 读取当前租户商机关联的待完成任务，自动化同步不得触碰历史状态任务。
 */
private FollowTask pendingOpportunityFollowTask(Opportunity opportunity) {
    return requireFollowTaskMapper().selectOne(tenantScope(opportunity.getTenantId()).followTaskQuery()
            .eq("source_type", "opportunity")
            .eq("source_id", opportunity.getId())
            .eq("status", "pending"));
}
```

Call `syncOpportunityFollowTask(opportunity);` after `requireOpportunityMapper().updateById(opportunity);` in the opportunity edit path.

- [ ] **Step 5: Run focused tests and verify GREEN**

Run:

```powershell
mvn -f backend\pom.xml -pl saas-admin-api "-Dtest=SaasApiSecurityTest#shouldReschedulePendingOpportunityFollowTaskWhenOpportunityChanges+shouldCreateNewOpportunityFollowTaskWhenOnlyCompletedHistoryExists" test
```

Expected: PASS.

### Task 3: 清空计划或成交流失时关闭 pending 待办

**Files:**
- Modify: `backend/saas-admin-api/src/test/java/com/aicode/saas/SaasApiSecurityTest.java`
- Modify: `backend/saas-admin-api/src/main/java/com/aicode/saas/service/SaasConsoleQueryService.java`

- [ ] **Step 1: Write failing tests for close paths**

Add these tests near the opportunity stage and edit tests:

```java
/**
 * 验证商机清空下次跟进时间后关闭当前待办，避免无效任务继续进入逾期列表。
 */
@Test
void shouldClosePendingOpportunityFollowTaskWhenNextFollowAtCleared() throws Exception {
    Opportunity opportunity = new Opportunity(801L, 1L, 901L, "年度采购", 10L,
            880000, "proposal", LocalDate.of(2026, 6, 30), LocalDateTime.of(2026, 5, 24, 15, 0));
    FollowTask task = new FollowTask(701L, 1L, 10L, "opportunity", 801L,
            "跟进商机：年度采购", "商机下次跟进时间自动生成", LocalDateTime.of(2026, 5, 24, 15, 0));
    when(opportunityMapper.selectOne(any(QueryWrapper.class))).thenReturn(opportunity);
    when(followTaskMapper.selectOne(any(QueryWrapper.class))).thenReturn(task);

    mockMvc.perform(patch("/api/tenant/crm/opportunities/801")
                    .header(HttpHeaders.AUTHORIZATION, tenantBearerToken())
                    .contentType(MediaType.APPLICATION_JSON)
                    .content("{\"name\":\"年度采购\",\"amountCent\":880000,\"stage\":\"proposal\",\"expectedCloseDate\":\"2026-06-30\"}"))
            .andExpect(status().isOk());

    verify(followTaskMapper).updateById(argThat(updated ->
            Long.valueOf(701L).equals(updated.getId()) && "closed".equals(updated.getStatus())));
}

/**
 * 验证商机赢单后关闭当前待办，销售工作台不再提示继续推进已成交商机。
 */
@Test
void shouldClosePendingOpportunityFollowTaskWhenOpportunityWon() throws Exception {
    Opportunity opportunity = new Opportunity(801L, 1L, 901L, "年度采购", 10L,
            880000, "proposal", LocalDate.of(2026, 6, 30), LocalDateTime.of(2026, 5, 24, 15, 0));
    FollowTask task = new FollowTask(701L, 1L, 10L, "opportunity", 801L,
            "跟进商机：年度采购", "商机下次跟进时间自动生成", LocalDateTime.of(2026, 5, 24, 15, 0));
    when(opportunityMapper.selectOne(any(QueryWrapper.class))).thenReturn(opportunity);
    when(followTaskMapper.selectOne(any(QueryWrapper.class))).thenReturn(task);

    mockMvc.perform(patch("/api/tenant/crm/opportunities/801/stage")
                    .header(HttpHeaders.AUTHORIZATION, tenantBearerToken())
                    .contentType(MediaType.APPLICATION_JSON)
                    .content("{\"stage\":\"won\"}"))
            .andExpect(status().isOk());

    verify(followTaskMapper).updateById(argThat(updated ->
            Long.valueOf(701L).equals(updated.getId()) && "closed".equals(updated.getStatus())));
}
```

- [ ] **Step 2: Run focused tests and verify RED**

Run:

```powershell
mvn -f backend\pom.xml -pl saas-admin-api "-Dtest=SaasApiSecurityTest#shouldClosePendingOpportunityFollowTaskWhenNextFollowAtCleared+shouldClosePendingOpportunityFollowTaskWhenOpportunityWon" test
```

Expected: FAIL because clearing or closing opportunity progress does not yet close its pending task.

- [ ] **Step 3: Complete close helper and stage hook**

Add:

```java
/**
 * 关闭商机当前待办，不影响已完成和已关闭的历史记录。
 */
private void closePendingOpportunityFollowTask(FollowTask pendingTask) {
    if (pendingTask == null) {
        return;
    }
    pendingTask.close(LocalDateTime.now());
    requireFollowTaskMapper().updateById(pendingTask);
}
```

Call `syncOpportunityFollowTask(opportunity);` after stage update in `changeTenantOpportunityStage`.

- [ ] **Step 4: Run focused tests and verify GREEN**

Run:

```powershell
mvn -f backend\pom.xml -pl saas-admin-api "-Dtest=SaasApiSecurityTest#shouldClosePendingOpportunityFollowTaskWhenNextFollowAtCleared+shouldClosePendingOpportunityFollowTaskWhenOpportunityWon" test
```

Expected: PASS.

### Task 4: 回归验证并更新迭代计划

**Files:**
- Modify: `plan.md`

- [ ] **Step 1: Run backend regression for opportunity and task behavior**

Run:

```powershell
mvn -f backend\pom.xml -pl saas-admin-api "-Dtest=SaasApiSecurityTest,SaasConsoleQueryServiceTest" test
```

Expected: PASS.

- [ ] **Step 2: Update `plan.md` with exact iteration facts**

Update the follow task section to record the new automatic opportunity task sync:

```markdown
- `[已完成]` 商机创建和编辑会基于 `nextFollowAt` 自动维护商机来源待办，清空计划或商机赢单/输单时关闭当前未完成任务。
- `[部分完成]` 商机跟进任务自动生成已接通，但线索阶段变化和更细自动化规则仍未覆盖。
```

Update the P0 list to mark task automation as completed for this商机切口, and replace the eight-module iteration summary with this round's actual completion and verification notes.

- [ ] **Step 3: Inspect final diff**

Run:

```powershell
git diff -- backend\saas-admin-api\src\test\java\com\aicode\saas\SaasApiSecurityTest.java backend\saas-admin-api\src\main\java\com\aicode\saas\module\crm\model\FollowTask.java backend\saas-admin-api\src\main\java\com\aicode\saas\service\SaasConsoleQueryService.java plan.md
```

Expected: only the automatic opportunity follow task sync, tests, and plan updates appear.

