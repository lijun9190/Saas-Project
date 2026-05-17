# 平台异常订单处理入口 Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** 为平台订单管理补齐失败订单筛选和“已处理/忽略”人工处理闭环，并写入平台审计日志。

**Architecture:** 在 `billing_order` 主表增加处理状态与处理备注字段，由平台接口提供 `PATCH /api/platform/orders/{orderNo}/handling` 能力；平台订单列表支持按失败状态筛选并对失败订单弹窗处理，处理动作写平台审计。

**Tech Stack:** Spring Boot 2.7.x、MyBatis-Plus、Spring Security、Vue2、Element UI、JUnit 5、Mockito

---

### Task 1: 后端失败测试先行

**Files:**
- Modify: `backend/saas-admin-api/src/test/java/com/aicode/saas/SaasConsoleQueryServiceTest.java`
- Modify: `backend/saas-admin-api/src/test/java/com/aicode/saas/SaasApiSecurityTest.java`

- [ ] **Step 1: 写服务层失败测试**
  目标：覆盖失败订单标记 `resolved`、标记 `ignored`、非法处理状态拦截、空处理备注拦截、非失败订单禁止处理。

- [ ] **Step 2: 运行定向测试确认失败**
  Run: `mvn -f backend\pom.xml -pl saas-admin-api "-Dtest=SaasConsoleQueryServiceTest#shouldUpdateFailedOrderHandlingStatusAndWriteAuditLog+shouldRejectHandlingStatusForNonFailedOrder+shouldRejectBlankHandlingNote,SaasApiSecurityTest#shouldUpdatePlatformOrderHandlingStatus+shouldFilterFailedPlatformOrders" test`
  Expected: FAIL，原因是缺少处理状态字段、平台处理接口或失败订单筛选能力。

- [ ] **Step 3: 写接口层失败测试**
  目标：覆盖平台订单列表 `status=failed` 和 `PATCH /api/platform/orders/{orderNo}/handling` 返回结果及审计写入。

- [ ] **Step 4: 再次运行定向测试确认失败原因正确**
  Run: `mvn -f backend\pom.xml -pl saas-admin-api "-Dtest=SaasConsoleQueryServiceTest#shouldUpdateFailedOrderHandlingStatusAndWriteAuditLog+shouldRejectHandlingStatusForNonFailedOrder+shouldRejectBlankHandlingNote,SaasApiSecurityTest#shouldUpdatePlatformOrderHandlingStatus+shouldFilterFailedPlatformOrders" test`
  Expected: FAIL，且失败集中在功能缺失，不是测试装配问题。

### Task 2: 后端最小实现

**Files:**
- Modify: `backend/saas-admin-api/src/main/resources/db/schema.sql`
- Modify: `backend/saas-admin-api/src/main/java/com/aicode/saas/module/billing/model/Order.java`
- Modify: `backend/saas-admin-api/src/main/java/com/aicode/saas/service/SaasConsoleQueryService.java`
- Modify: `backend/saas-admin-api/src/main/java/com/aicode/saas/api/PlatformConsoleController.java`

- [ ] **Step 1: 扩展订单处理状态字段**
  目标：增加 `handlingStatus`、`handlingNote`、`handledBy`、`handledAt` 字段和领域更新方法。

- [ ] **Step 2: 增加平台订单筛选与处理服务方法**
  目标：平台订单列表支持 `status`、`handlingStatus` 参数，新增失败订单处理方法并校验处理状态和备注。

- [ ] **Step 3: 增加平台处理接口并补审计**
  目标：新增 `PATCH /api/platform/orders/{orderNo}/handling`，写 `order.handling_updated` 审计。

- [ ] **Step 4: 跑定向测试确认转绿**
  Run: `mvn -f backend\pom.xml -pl saas-admin-api "-Dtest=SaasConsoleQueryServiceTest#shouldUpdateFailedOrderHandlingStatusAndWriteAuditLog+shouldRejectHandlingStatusForNonFailedOrder+shouldRejectBlankHandlingNote,SaasApiSecurityTest#shouldUpdatePlatformOrderHandlingStatus+shouldFilterFailedPlatformOrders" test`
  Expected: PASS

### Task 3: 前端失败订单处理页

**Files:**
- Modify: `web-admin/src/api/platform.js`
- Modify: `web-admin/src/views/PlatformOrders.vue`

- [ ] **Step 1: 扩展平台订单 API**
  目标：支持列表筛选参数和订单处理接口调用。

- [ ] **Step 2: 增加失败订单筛选与处理状态列**
  目标：支持一键查看失败订单，并展示处理状态。

- [ ] **Step 3: 增加订单处理弹窗**
  目标：对失败订单可填写“已处理/忽略”和处理备注，提交成功后刷新列表。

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
  目标：同步订单订阅和运营后台模块进度和本轮 8 模块总结。

- [ ] **Step 4: 中文提交**
  Run: `git add -A` 后执行中文提交
  Expected: 形成一次准确概括本轮迭代主题的中文 Git 提交
