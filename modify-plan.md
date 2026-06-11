# 当前 Review 整改执行单

## 状态

- 来源：`review/review.md`、`modify-procedure.md`。
- 当前阶段：M2 停用租户外部入口。
- 执行规则：本文件仅保留下一轮待领取任务，已完成记录统一维护在 `modify-procedure.md`。
- 下一步待领取：M2.1 建立外部入口租户状态守卫。
- 当前目标：提供可复用的租户 active 校验，供公开表单、Open CRM API 及后续匿名外部入口统一调用。
- 暂缓范围：M3-M6、产品 P2.3 迭代、生产部署和外部基础设施接入。
- 明确忽略：不得修改 `application.yml` 中默认激活 `dev` 的配置；不得读取或输出凭据、密钥、Token、证书等敏感信息。

## 下一步待领取步骤

范围：

- 复核 `TenantProfileService.ensureTenantActive(...)` 的异常语义和依赖边界，决定复用或提取独立租户状态守卫。
- 守卫必须从租户主表或统一可信服务读取状态，不信任表单、API Key 或请求体状态。
- 为公开线索和 Open CRM API 提供统一调用入口，但本步骤优先建立守卫和单元测试，后续 M2.2、M2.3 分别接入业务入口。
- 明确租户不存在、状态缺失、inactive 和 Mapper 不可用时的拒绝行为。
- 增加 active 放行及各类非 active 状态拒绝测试。
- 完成后将 `modify-procedure.md` 中 M2.1 更新为一行完成摘要，并将本文件推进到 M2.2。

实现约束：

- 新增类、方法和关键状态判断必须添加简洁中文注释。
- 外部入口校验不能依赖 JWT 租户上下文，租户编号只能来自已验证表单或 API Key。
- 错误信息和日志不得包含 API Key、Token、请求体敏感字段或连接信息。
- 不修改产品迭代 `procedure.md`、`plan.md`，不实施 M3 及后续整改。

建议文件：

- `backend/saas-admin-api/src/main/java/com/aicode/saas/service/TenantProfileService.java`
- `backend/saas-admin-api/src/main/java/com/aicode/saas/service/PublicLeadCaptureService.java`
- `backend/saas-admin-api/src/main/java/com/aicode/saas/service/OpenCrmApiService.java`
- `backend/saas-admin-api/src/test/java/com/aicode/saas/`

验证：

- 运行新增租户状态守卫窄范围测试。
- 验证 active 租户放行，inactive、未知租户和组件不可用时拒绝。
- `git diff --check`
- 确认未修改 `backend/saas-admin-api/src/main/resources/application.yml` 中默认激活 `dev` 的配置。
- 确认差异中不包含密码、密钥、Token、证书或其他敏感信息。
