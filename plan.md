# 当前任务执行单

## 状态

- 来源：`procedure.md`
- 当前阶段：报表导出与经营分析闭环。
- 本轮目标：报表导出与经营分析闭环已完成。
- 暂缓范围：外部 BI、Redis 缓存、真实支付、外部消息、邮件推送、第三方报表平台、财务结算、生产部署。

## 本轮目标

1. 已完成 3.5 经营目标前端页面。
2. 已完成 4.1 报表口径文档和手工验收脚本更新。
3. 已完成 4.2 风险登记更新。
4. 已完成 4.3 后端全量测试和前端构建收口。

## 建议当前领取步骤

### 全部完成

当前执行单覆盖的报表导出与经营分析闭环任务已完成，无下一轮待领取步骤。

已完成范围：

- 统一报表中心与指标口径。
- 安全导出与审计闭环。
- 可保存筛选视图与经营目标。
- 报表口径文档、风险登记和全量收口。

最终验证命令：

```powershell
mvn -f pom.xml -pl backend/saas-admin-api "-Dtest=TenantReportCenterServiceTest,TenantReportExportServiceTest,TenantReportViewServiceTest,TenantBusinessGoalServiceTest,TenantBusinessGoalProgressServiceTest" test
mvn -f pom.xml -pl backend/saas-admin-api test
node web-admin/tests/tenantReportCenter.test.js
node web-admin/tests/tenantReportExport.test.js
node web-admin/tests/tenantBusinessGoals.test.js
node web-admin/tests/realCrmManualAcceptanceScript.test.js
node web-admin/tests/realCrmRiskRegister.test.js
cd web-admin && npm run build
```

## 后续建议

- 暂无下一步；如继续新一轮，请先在 `procedure.md` 追加新的目标或明确新的领取范围。
- 若新增 MySQL 脚本变动，任务完成前必须同步应用到本地 `application-dev.yml` 指向的开发数据库并验证。
- 涉及 Git 提交时提交信息必须使用中文。
