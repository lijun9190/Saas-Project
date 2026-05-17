# 订单失败支付与异常订单轻量闭环 Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** 为租户订单补齐失败支付状态、失败回调幂等和 `payment.failed` 审计闭环，并让前端可见失败结果。

**Architecture:** 在现有订单成功支付流程基础上扩展 `failed` 状态和失败原因，新增租户失败支付接口 `POST /api/tenant/billing/orders/{orderNo}/pay-failed`；服务层负责失败状态流转、重复失败幂等、已支付订单失败回调保护和失败审计写入，前端在租户订阅页做最小失败结果展示。

**Tech Stack:** Spring Boot 2.7.x、MyBatis-Plus、Spring Security、Vue2、Element UI、JUnit 5、Mockito

---

### Task 1: 后端失败测试先行

**Files:**
- Modify: `backend/saas-admin-api/src/test/java/com/aicode/saas/SaasConsoleQueryServiceTest.java`
- Modify: `backend/saas-admin-api/src/test/java/com/aicode/saas/SaasApiSecurityTest.java`

- [ ] **Step 1: 写服务层失败测试**
  目标：覆盖 `pending -> failed`、重复失败幂等、已支付订单收到失败回调保持幂等、失败审计写入。

- [ ] **Step 2: 运行定向测试确认失败**
  Run: `mvn -f backend\pom.xml -pl saas-admin-api "-Dtest=SaasConsoleQueryServiceTest#shouldMarkTenantOrderFailedAndWriteAuditLog+shouldIgnoreDuplicateFailedOrderCallback+shouldIgnoreFailedCallbackForPaidOrder,SaasApiSecurityTest#shouldMarkBillingOrderFailed+shouldWriteAuditLogAfterMarkingBillingOrderFailed" test`
  Expected: FAIL，原因是缺少失败状态流转、失败接口或失败审计实现。

- [ ] **Step 3: 写接口层失败测试**
  目标：覆盖 `POST /api/tenant/billing/orders/{orderNo}/pay-failed` 返回状态、失败原因和幂等行为。

- [ ] **Step 4: 再次运行定向测试确认失败原因正确**
  Run: `mvn -f backend\pom.xml -pl saas-admin-api "-Dtest=SaasConsoleQueryServiceTest#shouldMarkTenantOrderFailedAndWriteAuditLog+shouldIgnoreDuplicateFailedOrderCallback+shouldIgnoreFailedCallbackForPaidOrder,SaasApiSecurityTest#shouldMarkBillingOrderFailed+shouldWriteAuditLogAfterMarkingBillingOrderFailed" test`
  Expected: FAIL，且失败集中在功能缺失，不是测试装配问题。

### Task 2: 后端最小实现

**Files:**
- Modify: `backend/saas-admin-api/src/main/java/com/aicode/saas/module/billing/model/Order.java`
- Modify: `backend/saas-admin-api/src/main/java/com/aicode/saas/service/SaasConsoleQueryService.java`
- Modify: `backend/saas-admin-api/src/main/java/com/aicode/saas/api/TenantConsoleController.java`

- [ ] **Step 1: 扩展订单模型**
  目标：增加 `failureReason` 字段和失败状态流转方法，保持支付成功和失败语义分离。

- [ ] **Step 2: 实现失败支付服务逻辑**
  目标：新增失败回调服务方法，覆盖 `pending -> failed`、重复失败幂等和已支付订单失败回调保护。

- [ ] **Step 3: 增加失败支付接口并补审计**
  目标：新增 `POST /api/tenant/billing/orders/{orderNo}/pay-failed`，写 `payment.failed` 审计。

- [ ] **Step 4: 跑定向测试确认转绿**
  Run: `mvn -f backend\pom.xml -pl saas-admin-api "-Dtest=SaasConsoleQueryServiceTest#shouldMarkTenantOrderFailedAndWriteAuditLog+shouldIgnoreDuplicateFailedOrderCallback+shouldIgnoreFailedCallbackForPaidOrder,SaasApiSecurityTest#shouldMarkBillingOrderFailed+shouldWriteAuditLogAfterMarkingBillingOrderFailed" test`
  Expected: PASS

### Task 3: 前端失败结果展示

**Files:**
- Modify: `web-admin/src/api/tenant.js`
- Modify: `web-admin/src/views/BillingCenter.vue`
- Modify: `web-admin/src/views/PlatformOrders.vue`

- [ ] **Step 1: 扩展租户计费 API**
  目标：新增失败支付接口调用方法。

- [ ] **Step 2: 在租户订阅页增加失败结果展示**
  目标：提供最小“模拟支付失败”入口和失败结果展示区。

- [ ] **Step 3: 在平台订单页展示失败状态文案**
  目标：让失败订单在平台运营列表中可见且易读。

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
  目标：同步订单订阅、运营后台与审计日志模块进度和本轮 8 模块总结。

- [ ] **Step 4: 中文提交**
  Run: `git add -A` 后执行中文提交
  Expected: 形成一次准确概括本轮迭代主题的中文 Git 提交
