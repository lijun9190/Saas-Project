# 导入后数据质量任务 Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** 将正式导入结果中的可识别问题沉淀为可筛选、可处理、可追踪的数据质量任务，并在导入中心形成站内闭环。

**Architecture:** 新增租户隔离的数据质量任务表和服务，由正式导入执行服务在结果落库后幂等生成任务。控制器提供生成、列表和状态更新接口，前端导入中心展示任务并提供受控状态流转和站内上下文跳转。

**Tech Stack:** Spring Boot 2.7, MyBatis-Plus, MySQL, JUnit 5/Mockito, Vue 2, Element UI, Node static tests.

---

### Task 1: Schema And Model

**Files:**
- Modify: `backend/saas-admin-api/src/main/resources/db/schema.sql`
- Create: `backend/saas-admin-api/src/main/resources/db/crm_import_quality_task_schema_patch.sql`
- Create: `backend/saas-admin-api/src/main/java/com/aicode/saas/module/crm/model/TenantImportQualityTask.java`
- Create: `backend/saas-admin-api/src/main/java/com/aicode/saas/module/crm/mapper/TenantImportQualityTaskMapper.java`
- Modify: `backend/saas-admin-api/src/test/java/com/aicode/saas/DatabaseSchemaTest.java`

- [ ] 先补失败测试，验证任务表租户、导入任务、幂等键、问题类型、状态、处理人和关键索引。
- [ ] 运行 `DatabaseSchemaTest`，确认测试因缺少任务表失败。
- [ ] 新增建表定义、幂等补丁、模型和 Mapper，类与方法添加中文注释。
- [ ] 再次运行 `DatabaseSchemaTest`，确认通过。

### Task 2: Quality Task Service

**Files:**
- Create: `backend/saas-admin-api/src/main/java/com/aicode/saas/service/TenantImportQualityTaskService.java`
- Create: `backend/saas-admin-api/src/test/java/com/aicode/saas/TenantImportQualityTaskServiceTest.java`

- [ ] 先补失败测试，覆盖五类问题、未知问题跳过、任务幂等、租户隔离、敏感字段清理和状态流转。
- [ ] 运行服务测试，确认因缺少实现失败。
- [ ] 实现结果读取、分类、脱敏、幂等写入、列表和状态更新。
- [ ] 再次运行服务测试，确认通过。

### Task 3: Execution And API Integration

**Files:**
- Modify: `backend/saas-admin-api/src/main/java/com/aicode/saas/service/TenantImportExecutionService.java`
- Modify: `backend/saas-admin-api/src/main/java/com/aicode/saas/api/TenantConsoleController.java`
- Modify: `backend/saas-admin-api/src/test/java/com/aicode/saas/TenantImportExecutionServiceTest.java`
- Modify: `backend/saas-admin-api/src/test/java/com/aicode/saas/TenantConsoleControllerTest.java`

- [ ] 先补失败测试，验证正式结果落库后生成任务，生成失败不覆盖原始导入异常，并验证三个接口都受 `crm.import.manage` 保护。
- [ ] 运行专项测试，确认缺少集成点和接口时失败。
- [ ] 注入任务服务，完成自动生成、手动补生成、列表和状态更新接口。
- [ ] 再次运行专项测试，确认通过。

### Task 4: Import Center UI

**Files:**
- Modify: `web-admin/src/api/tenant.js`
- Modify: `web-admin/src/views/TenantImportCenter.vue`
- Modify: `web-admin/tests/tenantImportCenter.test.js`

- [ ] 先补失败测试，验证 API 包装、筛选、任务列表、状态操作和站内跳转。
- [ ] 运行 `node web-admin/tests/tenantImportCenter.test.js`，确认失败。
- [ ] 实现数据质量任务区域和交互，不展示敏感字段。
- [ ] 再次运行前端专项测试，确认通过。

### Task 5: Verification And Closeout

**Files:**
- Modify: `procedure.md`
- Modify: `plan.md`

- [ ] 运行 P0.4.7 后端专项测试和前端专项测试。
- [ ] 运行后端全量测试、前端全量测试和前端生产构建。
- [ ] 运行 `git diff --check` 并确认 `application.yml` 仍为 `spring.profiles.active: dev`。
- [ ] 在 `procedure.md` 将 P0.4.7 勾选并保留一行高信号摘要。
- [ ] 将 `plan.md` 更新为 P0.4.8。
- [ ] 检查 `git status`，只暂存 P0.4.7 和文档文件。
- [ ] 使用中文提交信息统一提交并暂停。
