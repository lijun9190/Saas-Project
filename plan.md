# 当前任务执行单

## 状态

- 来源：`procedure.md`
- 当前阶段：报表导出与经营分析闭环。
- 本轮目标：领取 `1.4 报表明细钻取`。
- 暂缓范围：外部 BI、Redis 缓存、真实支付、外部消息、邮件推送、第三方报表平台、财务结算、生产部署。

## 本轮目标

1. 支持指标卡和图表钻取到明细列表。
2. 覆盖高风险客户、临期合同、未解决工单和未跟进客户等核心场景。
3. 明细字段必须与当前用户权限匹配，金额字段按动作权限控制。
4. 明细跳转到客户 360、商机、合同、工单或拜访详情时沿用原有鉴权。

## 建议当前领取步骤

### 1.4 报表明细钻取

执行入口：

- 扩展 `TenantReportCenterService` 的 `detailRows` 结构，补充 `detailType`、`objectType`、`objectId`、`drillReason` 和目标跳转路径。
- 金额类明细继续复用 `crm.metrics.amount.view` 动作权限口径；无权限时前端不得展示未脱敏金额。
- 前端 `TenantReportCenter.vue` 支持点击指标卡、分布行或明细动作进入对应明细上下文。
- 明细跳转仍走现有客户、商机、合同、工单或拜访页面路径，不在前端绕过后端鉴权。

验证命令：

```powershell
mvn -f pom.xml -pl backend/saas-admin-api "-Dtest=TenantReportCenterServiceTest,TenantActionPermissionServiceTest" test
node web-admin/tests/tenantReportCenter.test.js
```

预期结果：

- 本步骤完成测试编写后，测试应先因钻取字段或前端动作尚未实现而失败。
- 实现完成后，测试应证明明细钻取字段、金额权限口径和前端跳转动作稳定存在。

## 后续建议

- 完成 `1.4` 后推进 `2.1 导出权限与字段脱敏`。
- 之后按 `procedure.md` 顺序推进 CSV/Excel 导出、导出审计、保存视图、经营目标和风险验收。
- 若新增 MySQL 脚本变动，任务完成前必须同步应用到本地 `application-dev.yml` 指向的开发数据库并验证。
- 涉及 Git 提交时提交信息必须使用中文。
