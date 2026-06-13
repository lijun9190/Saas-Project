# 当前 Review 整改执行单

## 状态

- 来源：`review/review.md`、`modify-procedure.md`。
- 当前阶段：R5 附件删除权限修复。
- 当前判定：`No-Go`，R1-R3 已完成，但附件删除和 Cookie 会话 CSRF 边界仍未关闭。
- 下一步待领取：连续执行 R5.1 至 R5.3，完成并验证后统一提交一次代码。
- 后续顺序：R4 CSRF、R6 真实环境证据。

## 下一轮范围

- 将附件删除接口权限从 `crm.follow.manage` 改为 `crm.attachment.delete`。
- 明确上传人、租户管理员和专用删除权限的服务层语义。
- 保留租户、对象和数据范围校验，禁止仅凭附件编号删除。
- 修正控制器测试中的错误权限断言。
- 增加 member 返回 403、owner/admin 成功和跨数据范围拒绝测试。

## 建议文件

- `backend/saas-admin-api/src/main/java/com/aicode/saas/api/TenantApprovalAttachmentController.java`
- `backend/saas-admin-api/src/main/java/com/aicode/saas/service/TenantAttachmentService.java`
- `backend/saas-admin-api/src/main/java/com/aicode/saas/service/RbacPermissionService.java`
- `backend/saas-admin-api/src/test/java/com/aicode/saas/TenantApprovalAttachmentControllerTest.java`
- `backend/saas-admin-api/src/test/java/com/aicode/saas/SaasApiSecurityTest.java`

## 验证命令

- `mvn -f pom.xml -pl backend/saas-admin-api "-Dtest=TenantApprovalAttachmentControllerTest,TenantAttachmentServiceTest,SaasApiSecurityTest" test`
- `mvn -f pom.xml -pl backend/saas-admin-api test`
- `git diff --check`

## 安全门禁

- 不能只修改前端按钮权限，删除权限必须由后端入口兜底。
- 不能绕过附件所属对象的数据范围和租户边界。
- 不能把普通成员已有的跟进管理权限继续当作附件删除权限。
- 不读取或输出真实凭据，不修改 `application.yml` 默认激活的 `dev` profile。
- 提交前检查 `git status`，提交信息必须使用中文。
