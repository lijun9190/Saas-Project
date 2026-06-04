# 当前任务执行单

## 状态

- 来源：`procedure.md`
- 当前阶段：报表导出与经营分析闭环。
- 本轮目标：领取 `1.3 报表中心前端页面`。
- 暂缓范围：外部 BI、Redis 缓存、真实支付、外部消息、邮件推送、第三方报表平台、财务结算、生产部署。

## 本轮目标

1. 新增报表中心页面。
2. 展示销售漏斗、客户健康、续约风险、合同回款、工单 SLA、拜访覆盖率和跟进完成率。
3. 支持筛选、刷新、空状态、加载状态和错误状态。
4. 页面入口遵循现有菜单、路由懒加载和按钮权限风格。
5. 移动端宽度下筛选栏、图表和表格不得遮挡。

## 建议当前领取步骤

### 1.3 报表中心前端页面

执行入口：

- 新增 `web-admin/src/views/TenantReportCenter.vue`。
- 在 `web-admin/src/api/tenant.js` 接入报表中心查询接口。
- 在 `web-admin/src/router/index.js` 增加报表中心懒加载路由和菜单入口。
- 新增 `web-admin/tests/tenantReportCenter.test.js` 覆盖 API、路由、筛选、加载/错误/空状态和移动端结构关键文本。
- 页面第一版复用后端 `GET /api/tenant/crm/reports/center/{reportType}`，不接外部 BI 或第三方图表平台。

验证命令：

```powershell
node web-admin/tests/tenantReportCenter.test.js
cd web-admin && npm run build
```

预期结果：

- 本步骤完成测试编写后，测试应先因页面和 API 尚未实现而失败。
- 实现完成后，测试应证明报表中心入口、查询参数、核心指标展示、状态处理和移动端布局类名稳定存在。

## 后续建议

- 完成 `1.3` 后推进 `1.4 报表明细钻取`。
- 之后按 `procedure.md` 顺序推进安全导出、导出审计、保存视图、经营目标和风险验收。
- 若新增 MySQL 脚本变动，任务完成前必须同步应用到本地 `application-dev.yml` 指向的开发数据库并验证。
- 涉及 Git 提交时提交信息必须使用中文。
