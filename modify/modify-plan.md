# 当前 Review 整改执行单

## 状态

- 来源：2026-06-13 Codex 与 Claude 最终复核共识、`modify-procedure.md`。
- 已完成范围：M1 平台细粒度 RBAC、M2 停用租户外部入口、M3 生产安全门禁、M4 租户隔离扩面、M5 并发与限流、M6 低优先级维护、M7 匿名入口租户作用域修复。
- 当前阶段：M8 真实模式演示回落清理。
- 当前判定：`No-Go`，真实模式仍可能以固定演示集合掩盖空库或依赖故障。
- 下一步待领取：连续执行 M8.1 至 M8.5，完成并验证后统一提交一次代码。
- 独立边界：产品迭代继续由 `procedure.md` 和 `plan.md` 管理；真实数据库、恢复、迁移和并发演练在 M13 统一执行。

## 本轮范围

- 全量盘点业务服务中的固定演示集合、演示订单号、固定成员和固定 CRM 对象。
- 修复 `TenantMemberService`，真实查询为空时返回空集合，必需 Mapper 缺失时明确失败。
- 修复 `TenantLeadService`，删除真实列表查询的固定线索回落并保持分页与数据范围语义。
- 修复 `PlatformOrderQueryService`，真实订单为空时返回空集合，演示数据仅由显式 demo 模式或种子提供。
- 调整既有测试并补充 real 模式空库、依赖缺失和 demo 模式独立可用回归。

## 建议文件

- `backend/saas-admin-api/src/main/java/com/aicode/saas/service/TenantMemberService.java`
- `backend/saas-admin-api/src/main/java/com/aicode/saas/service/TenantLeadService.java`
- `backend/saas-admin-api/src/main/java/com/aicode/saas/service/PlatformOrderQueryService.java`
- `backend/saas-admin-api/src/test/java/com/aicode/saas/RuntimeModeIsolationTest.java`
- `backend/saas-admin-api/src/test/java/com/aicode/saas/TenantMemberServiceTest.java`
- `backend/saas-admin-api/src/test/java/com/aicode/saas/TenantLeadServiceTest.java`
- `backend/saas-admin-api/src/test/java/com/aicode/saas/PlatformOrderQueryServiceTest.java`

## 验证命令

- `mvn -f pom.xml -pl backend/saas-admin-api "-Dtest=RuntimeModeIsolationTest,TenantMemberServiceTest,TenantLeadServiceTest,PlatformOrderQueryServiceTest" test`
- `mvn -f pom.xml -pl backend/saas-admin-api test`
- `git diff --check`

## 安全门禁

- 不允许真实模式查询空结果时回落到固定成员、线索、订单或 CRM 对象。
- 不读取或输出密码、Token、连接串、证书及其他敏感配置。
- 不修改 `application.yml` 中默认激活 `dev` 的配置。
- 本轮不连接、创建、清空、恢复或迁移任何数据库。
- 提交前检查 `git status`，提交信息必须使用中文。
