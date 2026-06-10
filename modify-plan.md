# 当前安全整改执行单

## 状态

- 来源：`review.md`、`modify-procedure.md`。
- 当前阶段：R3 客户子资源数据范围整改。
- 执行规则：本文件仅保留下一轮待领取任务，已完成记录统一维护在 `modify-procedure.md`。
- 下一步待领取：R3.3 全量扫描客户子资源接口。
- 当前目标：盘点并修复拜访、附件、回访、协作人、合同、报价、活动和客户成功等客户子资源中仅依赖 `tenantId + customerId/objectId` 的读写入口。
- 暂缓范围：统一对象加载入口和完整横向越权回归分别在 R3.4、R3.5 推进。
- 明确忽略：不得修改 `application.yml` 中默认激活 `dev` 的配置。

## 后续待领取步骤

范围：

- 盘点客户子资源控制器、服务和 API wrapper，列出只按租户与对象编号查询或更新的入口。
- 对每个入口明确读取或写入权限，并通过客户数据范围服务加载路径客户及子资源真实归属。
- 子资源查询和更新必须同时限定 `tenant_id`、对象 ID 与已授权客户范围，不能信任前端提交的 customerId。
- 优先覆盖拜访、附件、回访、协作人、合同、报价、活动和客户成功接口，并补充伪造客户与子资源 ID 的回归测试。
- 本步骤完成后，只在 `modify-procedure.md` 勾选 R3.3 并保留一行高信号摘要；再将 `modify-plan.md` 更新为 R3.4。

建议文件：

- `backend/saas-admin-api/src/main/java/com/aicode/saas/api/TenantConsoleController.java`
- `backend/saas-admin-api/src/main/java/com/aicode/saas/service/TenantAttachmentService.java`
- `backend/saas-admin-api/src/main/java/com/aicode/saas/service/TenantVisitPlanService.java`
- `backend/saas-admin-api/src/main/java/com/aicode/saas/service/TenantCustomerSuccessService.java`
- `backend/saas-admin-api/src/test/java/com/aicode/saas/TenantDataScopeRegressionTest.java`
- `backend/saas-admin-api/src/test/java/com/aicode/saas/SaasApiSecurityTest.java`

验证：

- 先建立客户子资源入口清单并为高风险入口补充失败测试。
- 客户子资源与数据范围窄范围测试：`mvn -f pom.xml -pl backend/saas-admin-api "-Dtest=TenantDataScopeServiceTest,TenantDataScopeRegressionTest,SaasApiSecurityTest" test`
- 后端全量测试：`mvn -f pom.xml -pl backend/saas-admin-api test`
- 前端产品行为测试：`cd web-admin && npm run test`
- `git diff --check`
- 确认未修改 `backend/saas-admin-api/src/main/resources/application.yml` 中默认激活 `dev` 的配置。
