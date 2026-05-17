# 企业资料维护闭环 Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** 为租户后台补齐真实企业资料维护闭环，支持基础资料真实落库、前端编辑保存、租户隔离校验和测试验证。

**Architecture:** 继续复用现有 `PATCH /api/tenant/current` 入口，在 `tenant` 主表中扩展资料字段，由服务层统一完成登录态租户范围校验、字段校验和审计写入；前端新增独立“企业设置”页，复用当前租户查询接口回填资料并调用更新接口保存。

**Tech Stack:** Spring Boot 2.7.x、MyBatis-Plus、Spring Security、Vue2、Vue Router、Vuex、Element UI、JUnit 5、Mockito

---

### Task 1: 后端失败测试先行

**Files:**
- Modify: `backend/saas-admin-api/src/test/java/com/aicode/saas/SaasConsoleQueryServiceTest.java`
- Modify: `backend/saas-admin-api/src/test/java/com/aicode/saas/SaasApiSecurityTest.java`

- [ ] **Step 1: 写服务层失败测试**
  目标：补充企业资料完整更新、联系邮箱校验失败两个用例，断言返回字段和审计详情。

- [ ] **Step 2: 运行定向测试确认失败**
  Run: `mvn -f backend\pom.xml -pl saas-admin-api "-Dtest=SaasConsoleQueryServiceTest#shouldUpdateCurrentTenantProfileWithExtendedFields+shouldRejectInvalidTenantContactEmail,SaasApiSecurityTest#shouldUpdateCurrentTenantProfileWithExtendedFields" test`
  Expected: FAIL，原因是 `Tenant` 模型和服务层尚不支持扩展字段或邮箱校验。

- [ ] **Step 3: 写接口层失败测试**
  目标：断言 `PATCH /api/tenant/current` 忽略前端 `tenantId`，并返回扩展资料字段。

- [ ] **Step 4: 再次运行定向测试确认失败原因正确**
  Run: `mvn -f backend\pom.xml -pl saas-admin-api "-Dtest=SaasConsoleQueryServiceTest#shouldUpdateCurrentTenantProfileWithExtendedFields+shouldRejectInvalidTenantContactEmail,SaasApiSecurityTest#shouldUpdateCurrentTenantProfileWithExtendedFields" test`
  Expected: FAIL，且失败集中在缺少扩展字段实现，不是测试拼写或装配错误。

### Task 2: 后端最小实现

**Files:**
- Modify: `backend/saas-admin-api/src/main/resources/db/schema.sql`
- Modify: `backend/saas-admin-api/src/main/java/com/aicode/saas/module/tenant/model/Tenant.java`
- Modify: `backend/saas-admin-api/src/main/java/com/aicode/saas/service/SaasConsoleQueryService.java`
- Modify: `backend/saas-admin-api/src/main/java/com/aicode/saas/api/TenantConsoleController.java`

- [ ] **Step 1: 扩展 `tenant` 表结构定义**
  目标：新增 `industry`、`company_size`、`contact_name`、`contact_phone`、`contact_email`、`address` 字段，保持兼容性。

- [ ] **Step 2: 扩展 `Tenant` 模型**
  目标：增加字段、getter 和中文注释，补统一资料更新方法，避免服务层散落 set 逻辑。

- [ ] **Step 3: 实现服务层资料更新与返回映射**
  目标：从请求体读取扩展字段，执行名称必填和邮箱格式校验，更新当前租户资料并写审计。

- [ ] **Step 4: 跑定向测试确认转绿**
  Run: `mvn -f backend\pom.xml -pl saas-admin-api "-Dtest=SaasConsoleQueryServiceTest#shouldUpdateCurrentTenantProfileWithExtendedFields+shouldRejectInvalidTenantContactEmail,SaasApiSecurityTest#shouldUpdateCurrentTenantProfileWithExtendedFields" test`
  Expected: PASS

### Task 3: 前端企业设置页面

**Files:**
- Modify: `web-admin/src/api/tenant.js`
- Modify: `web-admin/src/router/index.js`
- Modify: `web-admin/src/App.vue`
- Modify: `web-admin/src/views/Dashboard.vue`
- Create: `web-admin/src/views/TenantSettings.vue`

- [ ] **Step 1: 增加前端 API 方法**
  目标：新增 `updateTenantCurrent(payload)`，继续保留 `fetchTenantCurrent()`。

- [ ] **Step 2: 新增租户后台企业设置页**
  目标：实现资料表单、加载态、提交态、必填与邮箱格式校验、保存成功提示。

- [ ] **Step 3: 增加路由和菜单入口**
  目标：注册 `/tenant/settings` 路由，并在租户后台菜单增加“企业设置”。

- [ ] **Step 4: 同步工作台展示**
  目标：资料保存后再次进入工作台时能读取最新企业名称，不引入新的全局状态复杂度。

### Task 4: 全量验证与进度同步

**Files:**
- Modify: `plan.md`

- [ ] **Step 1: 运行后端全量测试**
  Run: `mvn -f backend\pom.xml -pl saas-admin-api test`
  Expected: PASS，全量后端测试通过。

- [ ] **Step 2: 运行前端构建**
  Run: `npm run build`
  Workdir: `web-admin`
  Expected: PASS，前端构建通过。

- [ ] **Step 3: 更新 `plan.md`**
  目标：更新企业租户模块进度、已完成/未完成/下一步，并追加本轮 8 模块迭代总结和验证情况。
