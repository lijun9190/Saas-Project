# R6 Tenant Isolation Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** 为高风险 CRM 表建立框架级租户隔离，并保留平台跨租户运营、公开入口和调度任务的显式受控能力。

**Architecture:** 先用清单区分租户表、平台表、公共表和跨租户路径，再通过请求过滤器把可信登录租户写入线程上下文。MyBatis-Plus `TenantLineInnerInterceptor` 仅灰度保护首批 CRM 表；平台、公开入口和调度任务必须通过带原因的显式绕过或指定租户作用域运行，并记录最小化审计。服务层继续保留对象级数据范围校验，拦截器只提供跨租户漏条件的纵深防御。

**Tech Stack:** Java 8、Spring Boot 2.7、Spring Security、MyBatis-Plus、MySQL、JUnit 5、Mockito

---

### Task 1: 租户资产与风险清单

**Files:**
- Create: `docs/tenant-isolation-inventory.md`
- Modify: `modify-procedure.md`
- Modify: `modify-plan.md`

- [ ] **Step 1: 盘点实体与 Mapper**

运行：

```powershell
rg -n "@TableName\(" backend/saas-admin-api/src/main/java/com/aicode/saas/module
rg -n "\.(selectById|updateById|deleteById)\(" backend/saas-admin-api/src/main/java/com/aicode/saas
rg -n "@Scheduled" backend/saas-admin-api/src/main/java/com/aicode/saas
```

预期：得到租户表、平台表、公共表、177 处直接按 ID 操作和 4 类调度入口的可追踪清单。

- [ ] **Step 2: 写入分类和灰度边界**

清单必须明确首批表为 `crm_customer`、`crm_lead`、`crm_ticket`，并记录平台统计、公开线索、开放 API、演示种子和调度任务的上下文来源。

### Task 2: 租户 SQL 上下文

**Files:**
- Create: `backend/saas-admin-api/src/main/java/com/aicode/saas/security/TenantSqlContext.java`
- Test: `backend/saas-admin-api/src/test/java/com/aicode/saas/TenantSqlContextTest.java`

- [ ] **Step 1: 写失败测试**

测试覆盖租户作用域嵌套恢复、无上下文拒绝、带原因的平台绕过和作用域关闭后清理。

- [ ] **Step 2: 运行失败测试**

```bash
mvn -f pom.xml -pl backend/saas-admin-api "-Dtest=TenantSqlContextTest" test
```

预期：因 `TenantSqlContext` 尚不存在而编译失败。

- [ ] **Step 3: 实现最小线程上下文**

上下文提供 `openTenant(Long)`、`openBypass(String)`、`requireTenantId()`、`isBypassed()` 和 `currentBypassReason()`，作用域实现 `AutoCloseable` 并恢复上一层状态。

- [ ] **Step 4: 运行测试**

预期：`TenantSqlContextTest` 全部通过。

### Task 3: 请求传播与灰度拦截器

**Files:**
- Create: `backend/saas-admin-api/src/main/java/com/aicode/saas/security/TenantSqlContextFilter.java`
- Modify: `backend/saas-admin-api/src/main/java/com/aicode/saas/security/SecurityConfig.java`
- Modify: `backend/saas-admin-api/src/main/java/com/aicode/saas/config/MybatisPlusConfig.java`
- Test: `backend/saas-admin-api/src/test/java/com/aicode/saas/TenantSqlContextFilterTest.java`
- Test: `backend/saas-admin-api/src/test/java/com/aicode/saas/MybatisPlusConfigTest.java`

- [ ] **Step 1: 写失败测试**

测试要求租户 JWT 请求写入上下文并在请求后清理，平台请求进入显式平台绕过；MyBatis 插件顺序为租户拦截器在分页拦截器之前，且只处理首批 CRM 表。

- [ ] **Step 2: 运行失败测试**

预期：过滤器和租户拦截器断言失败。

- [ ] **Step 3: 实现过滤器和 Handler**

租户身份来源只能是 `LoginUser.tenantId`；平台身份使用固定原因 `platform-request` 进入绕过；匿名公开接口不自动绕过，必须由业务服务显式建立作用域。

- [ ] **Step 4: 运行测试**

预期：过滤器和 MyBatis 配置测试通过。

### Task 4: 显式平台与非 JWT 路径

**Files:**
- Create: `backend/saas-admin-api/src/main/java/com/aicode/saas/service/TenantSqlScopeExecutor.java`
- Modify: `backend/saas-admin-api/src/main/java/com/aicode/saas/service/OpenCrmApiService.java`
- Modify: `backend/saas-admin-api/src/main/java/com/aicode/saas/service/PublicLeadCaptureService.java`
- Modify: `backend/saas-admin-api/src/main/java/com/aicode/saas/service/DemoTenantSeedService.java`
- Test: `backend/saas-admin-api/src/test/java/com/aicode/saas/TenantSqlScopeExecutorTest.java`
- Test: `backend/saas-admin-api/src/test/java/com/aicode/saas/OpenCrmApiControllerTest.java`

- [ ] **Step 1: 写失败测试**

测试要求开放 API 在读取 API Key 后以该 Key 租户执行 CRM SQL，公开线索按表单所属租户执行，平台/种子绕过必须携带非空原因。

- [ ] **Step 2: 实现作用域执行器**

执行器包装 `Supplier<T>` 和 `Runnable`，在 `finally` 中恢复上下文；平台绕过写入结构化日志，只记录原因，不记录业务数据。

- [ ] **Step 3: 运行测试**

预期：非 JWT 路径上下文测试通过。

### Task 5: 收敛首批按 ID 操作

**Files:**
- Modify: `backend/saas-admin-api/src/main/java/com/aicode/saas/service/TenantBulkOperationService.java`
- Modify: `backend/saas-admin-api/src/main/java/com/aicode/saas/service/TenantCustomerHierarchyService.java`
- Test: `backend/saas-admin-api/src/test/java/com/aicode/saas/TenantBulkOperationServiceTest.java`
- Test: `backend/saas-admin-api/src/test/java/com/aicode/saas/TenantCustomerHierarchyServiceTest.java`

- [ ] **Step 1: 写跨租户失败测试**

测试伪造其他租户 customer/lead ID 时不允许读取或更新，并断言查询和更新条件同时包含 `tenant_id` 与对象 ID。

- [ ] **Step 2: 改为带租户条件的查询更新**

使用 `QueryWrapper` / `UpdateWrapper` 替换 `selectById` 和 `updateById`，影响行数非 1 时拒绝。

- [ ] **Step 3: 运行测试**

预期：首批高风险服务回归通过。

### Task 6: 隔离回归与收口

**Files:**
- Create: `backend/saas-admin-api/src/test/java/com/aicode/saas/RealMysqlTenantInterceptorIsolationIntegrationTest.java`
- Modify: `modify-procedure.md`
- Modify: `modify-plan.md`

- [ ] **Step 1: 增加真实 MySQL 回归**

覆盖租户查询、按 ID 查询、批量更新、平台显式绕过和无上下文拒绝。测试数据库未显式配置时按仓库既有规则跳过。

- [ ] **Step 2: 执行验证**

```bash
mvn -f pom.xml -pl backend/saas-admin-api "-Dtest=TenantSqlContextTest,TenantSqlContextFilterTest,MybatisPlusConfigTest,TenantBulkOperationServiceTest,TenantCustomerHierarchyServiceTest" test
mvn -f pom.xml -pl backend/saas-admin-api test
cd web-admin && npm run test
cd web-admin && npm run build
git diff --check
```

预期：后端和前端测试通过，生产构建仅允许既有包体积告警。

- [ ] **Step 3: 更新整改记录并提交**

将 R6.1-R6.5 勾选为完成，`modify-plan.md` 推进到 R7.1，确认 `git status` 后使用中文提交信息：

```bash
git commit -m "修复：完成租户隔离纵深防御整改"
```
