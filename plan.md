# 当前任务执行单

## 状态

- 来源：`review-codex.md`
- 当前阶段：评审问题修复目标三。
- 当前领取步骤：`procedure.md` 目标三 3.3「拆分审批与附件相关 Controller」。
- 暂缓范围：Redis 缓存、真实支付、外部审批、外部 IM、邮件、电话、短信、日历、外部 HR 系统、外部组织架构同步、生产部署。

## 本轮目标

新增聚焦的审批和附件 Controller，将审批中心、附件上传下载、附件删除等接口从 `TenantConsoleController` 中迁出，保留 `/api/tenant` 下原 URL、鉴权语义、审计入口和 `ApiResponse` 响应结构。

## 建议执行

1. 盘点 `TenantConsoleController` 中 `/crm/approvals/**` 与 `/crm/{objectType}/{objectId}/attachments/**` 方法及其服务依赖。
2. 先补 Controller 路由测试，覆盖审批列表、通过、驳回、撤回、附件列表、上传、下载和删除路径。
3. 新增审批/附件聚焦 Controller，业务逻辑继续调用 `TenantApprovalService`、`TenantAttachmentService`。
4. 从 `TenantConsoleController` 移除已迁移路径的映射注解，避免 Spring 注册重复路由。
5. 运行审批与附件相关后端测试、前端审批/附件 Node 测试，确认路径和响应结构不变。
6. 完成后更新 `procedure.md` 中 3.3 为 `[x]`，并将 `plan.md` 更新为 3.4。
