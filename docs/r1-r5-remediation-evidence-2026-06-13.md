# Review R1-R5 整改证据

## 结论

- 2026-06-13 已完成 R1-R5 代码整改和自动化等价验证。
- 后端全量测试 1639 项通过、0 失败、7 项按真实环境门禁跳过。
- 前端产品行为测试 90 个测试文件通过。
- 前端生产构建成功，只有既有包体积告警。
- 当前发布判定仍为 `No-Go`：R6.2-R6.4 的真实 MySQL、迁移、恢复和并发证据尚未执行。

## 整改范围

- R1：审批接口专用权限、当前节点审批资格、审批列表可见范围和跨租户拒绝。
- R2：审批、客户、商机、合同核心命令事务回滚，以及事务提交后非关键副作用。
- R3：销售工作台纯查询、显式风险扫描、自动化执行窗口幂等键和原子认领。
- R4：统一 Bearer Token 提取规则，Cookie 认证状态变更请求不能被非 Bearer 或空 Bearer 请求头绕过 CSRF。
- R5：附件删除改用 `crm.attachment.delete`，入口权限与服务层租户、对象、数据范围双重校验。

## 数据库迁移证据

- `V1__baseline_schema.sql`
- `V2__p3_background_task.sql`
- `V3__p3_concurrency_version.sql`
- `V4__central_rate_limit_counter.sql`
- `V5__automation_execution_idempotency.sql`

`V5` 为 R3 自动化执行幂等约束提供版本化迁移；迁移命名、连续版本和结构规则已由自动化测试覆盖。空库初始化、存量升级、重复启动、失败中断和应用回退仍需在一次性隔离 MySQL 中验证。

## 验证记录

- `mvn -f pom.xml -pl backend/saas-admin-api "-Dtest=CookieSessionSecurityTest,TenantApprovalAttachmentControllerTest,TenantAttachmentPermissionServiceTest,TenantConsoleControllerTest" test`
  - 121 项通过，0 失败。
- `mvn -f pom.xml -pl backend/saas-admin-api test`
  - 1639 项通过，0 失败，7 项跳过。
- `npm run test`
  - 90 个产品行为测试文件通过。
- `npm run build`
  - 生产构建成功，保留包体积告警。
- `git diff --check`
  - 通过，仅输出工作区既有行尾转换提示。

## 未关闭门禁

- R6.2：隔离备份恢复、应用启动、结构、核心数据和租户隔离核对。
- R6.3：隔离 MySQL 空库、存量升级、重复启动、失败中断和应用回退。
- R6.4：真实 MySQL 事务回滚、双写竞争、死锁边界和审计一致性。
- R6.5-R6.6：待以上证据完成后更新主清单并重新形成最终发布判定。
