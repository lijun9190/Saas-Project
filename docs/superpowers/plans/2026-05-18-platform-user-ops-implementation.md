# 平台用户运营轻量闭环 Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** 为平台运营后台补齐用户状态筛选、姓名/邮箱搜索和批量启停用闭环，并写入平台审计日志。

**Architecture:** 继续复用现有平台用户列表与单个状态更新能力，在 `GET /api/platform/users` 上补 `status` 与 `keyword` 查询参数，在服务层新增批量状态更新能力并提供 `PATCH /api/platform/users/status` 接口；前端在平台用户页增加筛选栏、搜索框、表格多选和批量操作按钮。

**Tech Stack:** Spring Boot 2.7.x、MyBatis-Plus、Spring Security、Vue2、Vue Router、Element UI、JUnit 5、Mockito

---

### Task 1: 后端失败测试先行

**Files:**
- Modify: `backend/saas-admin-api/src/test/java/com/aicode/saas/SaasConsoleQueryServiceTest.java`
- Modify: `backend/saas-admin-api/src/test/java/com/aicode/saas/SaasApiSecurityTest.java`

- [ ] **Step 1: 写服务层失败测试**
  目标：覆盖平台用户列表按 `status` 筛选、按 `keyword` 搜索、批量状态更新、空 `userIds` 拦截和非法状态拦截。

- [ ] **Step 2: 运行定向测试确认失败**
  Run: `mvn -f backend\pom.xml -pl saas-admin-api "-Dtest=SaasConsoleQueryServiceTest#shouldFilterPlatformUsersByStatus+shouldSearchPlatformUsersByKeyword+shouldUpdatePlatformUsersStatusInBatch+shouldRejectEmptyPlatformUserIdsForBatchStatusUpdate,SaasApiSecurityTest#shouldFilterPlatformUsersByStatusAndKeyword+shouldUpdatePlatformUsersStatusInBatch" test`
  Expected: FAIL，原因是现有列表接口不支持筛选/搜索或缺少批量状态更新实现。

- [ ] **Step 3: 写接口层失败测试**
  目标：覆盖 `GET /api/platform/users` 查询参数生效，`PATCH /api/platform/users/status` 返回批量更新结果并写审计。

- [ ] **Step 4: 再次运行定向测试确认失败原因正确**
  Run: `mvn -f backend\pom.xml -pl saas-admin-api "-Dtest=SaasConsoleQueryServiceTest#shouldFilterPlatformUsersByStatus+shouldSearchPlatformUsersByKeyword+shouldUpdatePlatformUsersStatusInBatch+shouldRejectEmptyPlatformUserIdsForBatchStatusUpdate,SaasApiSecurityTest#shouldFilterPlatformUsersByStatusAndKeyword+shouldUpdatePlatformUsersStatusInBatch" test`
  Expected: FAIL，且失败集中在功能缺失，不是测试装配或断言错误。

### Task 2: 后端最小实现

**Files:**
- Modify: `backend/saas-admin-api/src/main/java/com/aicode/saas/service/SaasConsoleQueryService.java`
- Modify: `backend/saas-admin-api/src/main/java/com/aicode/saas/api/PlatformConsoleController.java`

- [ ] **Step 1: 扩展平台用户列表查询**
  目标：让 `platformUsers` 支持 `status` 与 `keyword` 参数，并保持演示数据和真实查询行为一致。

- [ ] **Step 2: 增加平台用户批量状态更新能力**
  目标：新增服务层批量启停用方法，校验 `userIds` 和 `status`，逐个更新用户状态。

- [ ] **Step 3: 增加批量接口并补审计**
  目标：新增 `PATCH /api/platform/users/status` 接口，并写 `user.status_changed_batch` 审计日志。

- [ ] **Step 4: 跑定向测试确认转绿**
  Run: `mvn -f backend\pom.xml -pl saas-admin-api "-Dtest=SaasConsoleQueryServiceTest#shouldFilterPlatformUsersByStatus+shouldSearchPlatformUsersByKeyword+shouldUpdatePlatformUsersStatusInBatch+shouldRejectEmptyPlatformUserIdsForBatchStatusUpdate,SaasApiSecurityTest#shouldFilterPlatformUsersByStatusAndKeyword+shouldUpdatePlatformUsersStatusInBatch" test`
  Expected: PASS

### Task 3: 前端平台用户运营页

**Files:**
- Modify: `web-admin/src/api/platform.js`
- Modify: `web-admin/src/views/PlatformUsers.vue`

- [ ] **Step 1: 扩展平台用户 API**
  目标：让 `fetchPlatformUsers` 支持查询参数，并新增批量状态更新方法。

- [ ] **Step 2: 增加筛选、搜索和多选表格交互**
  目标：加入状态筛选、关键字搜索、查询与重置按钮、多选列。

- [ ] **Step 3: 增加批量启用和批量停用操作**
  目标：未选中时禁用按钮，操作成功后刷新列表并清空选中项。

### Task 4: 全量验证与进度同步

**Files:**
- Modify: `plan.md`

- [ ] **Step 1: 运行后端全量测试**
  Run: `mvn -f backend\pom.xml -pl saas-admin-api test`
  Expected: PASS

- [ ] **Step 2: 运行前端构建**
  Run: `npm run build`
  Workdir: `web-admin`
  Expected: PASS

- [ ] **Step 3: 更新 `plan.md`**
  目标：同步用户账号、运营后台与审计日志模块进度和本轮 8 模块总结。

- [ ] **Step 4: 中文提交**
  Run: `git add -A` 后执行中文提交
  Expected: 形成一次准确概括本轮迭代主题的中文 Git 提交
