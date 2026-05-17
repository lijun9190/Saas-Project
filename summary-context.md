# 新会话上下文摘要

本文件用于让新会话快速接续当前 SaaS 项目迭代工作。

## 项目位置

- 工作目录：`D:\Dev\AiCode\Saas-Project`
- 后端模块：`backend/saas-admin-api`
- 前端模块：`web-admin`
- 进度事实来源：`plan.md`

## 项目级规则

- Git 提交信息必须使用中文。
- 不主动启动前端或后端服务，除非用户明确要求。
- 不主动读取 `.env`、`.env.local`、`credentials`、`secrets` 等敏感文件。
- 批量删除、强制覆盖、Git reset/rebase/cherry-pick、强推、数据库删除/清空等危险操作必须先征得用户确认。
- 每轮功能迭代完成后必须更新 `plan.md`，末尾总结需按 8 个模块说明进度、验证、未完成事项和下一步。
- 后端新增类、方法、关键业务逻辑需要中文注释。
- 租户后台接口必须以 JWT/服务端登录态中的 `tenantId` 为准，不信任前端传入的 `tenantId`。
- 平台后台接口位于 `/api/platform/**`，普通租户用户不得访问。

## 常用验证命令

后端全量测试：

```powershell
mvn -f backend\pom.xml -pl saas-admin-api test
```

前端构建：

```powershell
cd web-admin
npm run build
```

注意：当前环境中 `shell_command` 有时会报 `CreateProcessAsUserW failed: 1312`。可改用 `node_repl` 的 `child_process.spawnSync(..., { shell: true })` 执行 Maven 命令。

## 最近完成的迭代

### 1. CRM 接入套餐客户容量校验

改动目标：把已存在的 `PlanEntitlementService` 接入 CRM 写入入口，避免套餐客户容量限制只停留在独立服务层。

主要行为：

- `SaasConsoleQueryService#createTenantLead` 在新增线索前调用 `PlanEntitlementService.ensureCustomerCapacity`。
- `SaasConsoleQueryService#convertTenantLead` 在线索转客户前调用 `PlanEntitlementService.ensureCustomerCapacity`。
- 客户容量已满时返回统一业务错误：`客户容量已达套餐上限`。
- 容量已满时不会写入 `crm_lead`、`crm_customer`，也不会更新原线索转化状态。

相关测试：

- `SaasApiSecurityTest#shouldRejectLeadCreationWhenCustomerLimitReached`
- `SaasApiSecurityTest#shouldRejectLeadConversionWhenCustomerLimitReached`

当轮后端全量验证通过：`36` 个测试，`0` 失败。

### 2. 成员邀请真实写入与成员容量校验

改动目标：把租户成员邀请从请求回显升级为真实成员关系写入，并接入套餐成员容量限制。

主要行为：

- `POST /api/tenant/members`
- `TenantConsoleController#inviteMember`
- `SaasConsoleQueryService#inviteTenantMember`
- 只允许邀请已注册且 `active` 的用户账号。
- 写入 `tenant_member`。
- 租户编号来自 JWT 登录态，忽略前端伪造的 `tenantId`。
- 接入 `PlanEntitlementService.ensureMemberCapacity`。
- 成员容量已满时返回统一业务错误：`成员数量已达套餐上限`。
- 角色白名单：`owner`、`admin`、`member`。

相关测试：

- `SaasApiSecurityTest#shouldInviteExistingUserFromCurrentTenantAndPersistMember`
- `SaasApiSecurityTest#shouldRejectMemberInviteWhenMemberLimitReached`

当轮后端全量验证通过：`38` 个测试，`0` 失败。

### 3. 成员启停用与角色调整真实更新

改动目标：适度加大迭代幅度，但仍限定在成员模块内，把成员启停用和角色调整一并从演示回显升级为真实更新。

主要行为：

- `PATCH /api/tenant/members/{memberId}/status`
- `SaasConsoleQueryService#updateTenantMemberStatus`
- 按 `tenant_id` + `id` 查询成员，避免跨租户修改。
- 真实更新 `tenant_member.status`。
- 状态白名单：`active`、`inactive`。

- `PATCH /api/tenant/members/{memberId}/role`
- `SaasConsoleQueryService#updateTenantMemberRole`
- 按 `tenant_id` + `id` 查询成员，避免跨租户修改。
- 真实更新 `tenant_member.role_code`。
- 角色白名单复用：`owner`、`admin`、`member`。

实体补充：

- `TenantMember#changeStatus(String status)`
- `TenantMember#changeRole(String roleCode)`

相关测试：

- `SaasApiSecurityTest#shouldUpdateTenantMemberStatusWithinCurrentTenant`
- `SaasApiSecurityTest#shouldUpdateTenantMemberRoleWithinCurrentTenant`

最终后端全量验证通过：

```text
Tests run: 40, Failures: 0, Errors: 0, Skipped: 0
```

## 最近主要改动文件

- `backend/saas-admin-api/src/main/java/com/aicode/saas/api/TenantConsoleController.java`
- `backend/saas-admin-api/src/main/java/com/aicode/saas/service/SaasConsoleQueryService.java`
- `backend/saas-admin-api/src/main/java/com/aicode/saas/module/tenant/model/TenantMember.java`
- `backend/saas-admin-api/src/test/java/com/aicode/saas/SaasApiSecurityTest.java`
- `plan.md`

## 当前 `plan.md` 状态

- 总体完成度：约 `50%`
- 成员与权限：约 `40%`
- 套餐权益：约 `50%`
- `plan.md` 末尾已追加：
  - `## 本轮迭代总结：CRM 接入套餐客户容量校验`
  - `## 本轮迭代总结：成员邀请真实写入与容量校验`
  - `## 本轮迭代总结：成员启停用与角色调整真实更新`

## 可继续推进的下一步

建议优先选择小而完整的切口：

1. 成员管理关键动作审计：邀请、启用、停用、角色调整写入 `audit_log`。
2. RBAC 雏形：新增角色、权限、角色权限关系表和服务层测试。
3. CRM 完整 CRUD：线索编辑、删除、分配真实落库。
4. 订阅订单增强：异常订单处理、支付成功审计、续费或到期状态流转。
5. 平台运营增强：平台手动调整套餐写入订阅表并记录审计日志。

## 当前注意事项

- 当前未提交、未推送、未启动服务。
- 本摘要未包含敏感信息。
- 本地 Git 状态可能显示大量未跟踪文件，这是当前仓库初始化/索引状态导致的，不要擅自执行清理或重置。
