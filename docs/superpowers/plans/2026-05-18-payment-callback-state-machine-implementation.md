# 支付回调记录与订单状态流转增强 Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** 为支付成功和失败回调补齐回调记录表、统一状态流转规则和更清晰的幂等留痕能力。

**Architecture:** 新增 `billing_payment_callback` 表、模型和 Mapper，支付成功/失败接口都先判定状态流转结果，再写回调记录，最后仅在允许变更主状态时更新订单和订阅；重复回调和被拒绝的回调不改主状态，但保留回调留痕。

**Tech Stack:** Spring Boot 2.7.x、MyBatis-Plus、Spring Security、Vue2、Element UI、JUnit 5、Mockito

---

### Task 1: 后端失败测试先行

**Files:**
- Modify: `backend/saas-admin-api/src/test/java/com/aicode/saas/SaasConsoleQueryServiceTest.java`
- Modify: `backend/saas-admin-api/src/test/java/com/aicode/saas/SaasApiSecurityTest.java`

- [ ] **Step 1: 写服务层失败测试**
  目标：覆盖 `failed -> paid`、`paid -> failed` 被拒绝、重复成功/失败写回调记录但不改主状态。

- [ ] **Step 2: 运行定向测试确认失败**
  Run: `mvn -f backend\pom.xml -pl saas-admin-api "-Dtest=SaasConsoleQueryServiceTest#shouldWritePaymentCallbackAndActivateSubscriptionWhenFailedOrderLaterSucceeds+shouldWriteRejectedCallbackRecordWhenPaidOrderReceivesFailedCallback+shouldWriteIdempotentCallbackRecordForDuplicatePaidOrder,SaasApiSecurityTest#shouldPreservePaidOrderWhenFailureCallbackArrivesLater" test`
  Expected: FAIL，原因是缺少回调记录模型、Mapper 或统一状态机处理。

- [ ] **Step 3: 写接口层失败测试**
  目标：覆盖成功/失败接口的处理结果和回调记录行为。

- [ ] **Step 4: 再次运行定向测试确认失败原因正确**
  Run: `mvn -f backend\pom.xml -pl saas-admin-api "-Dtest=SaasConsoleQueryServiceTest#shouldWritePaymentCallbackAndActivateSubscriptionWhenFailedOrderLaterSucceeds+shouldWriteRejectedCallbackRecordWhenPaidOrderReceivesFailedCallback+shouldWriteIdempotentCallbackRecordForDuplicatePaidOrder,SaasApiSecurityTest#shouldPreservePaidOrderWhenFailureCallbackArrivesLater" test`
  Expected: FAIL，且失败集中在功能缺失，不是测试装配问题。

### Task 2: 后端最小实现

**Files:**
- Modify: `backend/saas-admin-api/src/main/resources/db/schema.sql`
- Add: `backend/saas-admin-api/src/main/java/com/aicode/saas/module/billing/model/PaymentCallbackRecord.java`
- Add: `backend/saas-admin-api/src/main/java/com/aicode/saas/module/billing/mapper/PaymentCallbackRecordMapper.java`
- Modify: `backend/saas-admin-api/src/main/java/com/aicode/saas/service/SaasConsoleQueryService.java`

- [ ] **Step 1: 新增支付回调记录表和模型**
  目标：保存订单号、租户、回调状态、渠道流水号、失败原因、回调来源和处理结果。

- [ ] **Step 2: 实现统一状态流转判断**
  目标：明确 `pending -> paid`、`pending -> failed`、`failed -> paid`、`paid -> failed` 和重复回调语义。

- [ ] **Step 3: 成功与失败回调统一写记录**
  目标：先写回调记录，再按状态机结果决定是否更新订单和订阅。

- [ ] **Step 4: 跑定向测试确认转绿**
  Run: `mvn -f backend\pom.xml -pl saas-admin-api "-Dtest=SaasConsoleQueryServiceTest#shouldWritePaymentCallbackAndActivateSubscriptionWhenFailedOrderLaterSucceeds+shouldWriteRejectedCallbackRecordWhenPaidOrderReceivesFailedCallback+shouldWriteIdempotentCallbackRecordForDuplicatePaidOrder,SaasApiSecurityTest#shouldPreservePaidOrderWhenFailureCallbackArrivesLater" test`
  Expected: PASS

### Task 3: 最小展示适配

**Files:**
- Modify: `backend/saas-admin-api/src/main/java/com/aicode/saas/service/SaasConsoleQueryService.java`
- Modify: `web-admin/src/views/PlatformOrders.vue`

- [ ] **Step 1: 让平台订单列表继续输出必要主状态字段**
  目标：保证失败后补成功或被拒绝回调后，平台订单列表状态仍可正确展示。

- [ ] **Step 2: 前端只做必要展示适配**
  目标：不做新页面，只确保既有失败/成功文案仍适配增强后的主状态结果。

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
  目标：同步订单订阅与运营后台模块进度和本轮 8 模块总结。

- [ ] **Step 4: 中文提交**
  Run: `git add -A` 后执行中文提交
  Expected: 形成一次准确概括本轮迭代主题的中文 Git 提交
