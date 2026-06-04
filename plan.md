# 当前任务执行单

## 状态

- 来源：`procedure.md`
- 当前阶段：报表导出与经营分析闭环。
- 本轮目标：领取 `2.2 CSV 或 Excel 导出服务`。
- 暂缓范围：外部 BI、Redis 缓存、真实支付、外部消息、邮件推送、第三方报表平台、财务结算、生产部署。

## 本轮目标

1. 第一版实现 CSV 或 Excel 之一，优先选择项目现有依赖可支持的方案。
2. 导出内容包含报表名称、筛选条件摘要、导出时间、导出人和明细数据。
3. 大数据量第一版设置最大导出行数，超限返回明确错误。
4. 导出文件不得包含本地绝对路径、`storageKey`、Token、密钥或敏感配置。

## 建议当前领取步骤

### 2.2 CSV 或 Excel 导出服务

执行入口：

- 扩展 `TenantReportExportService` 或新增协作方法，优先复用项目现有 `ConsoleCsvExporter` 生成 CSV。
- 明细数据必须先通过 `TenantReportExportPermissionService` 清洗字段，再写入导出内容。
- 导出内容必须包含报表名称、筛选条件摘要、导出时间、导出人、指标口径和明细行。
- 第一版设置最大导出行数，超限时返回明确业务错误。
- 文件内容不得包含本地绝对路径、`storageKey`、Token、密钥或敏感配置。

验证命令：

```powershell
mvn -f pom.xml -pl backend/saas-admin-api "-Dtest=TenantReportExportServiceTest,TenantReportExportPermissionServiceTest" test
```

预期结果：

- 本步骤完成测试编写后，测试应先因明细 CSV 导出或行数限制尚未实现而失败。
- 实现完成后，测试应证明导出元数据、明细内容、行数限制和敏感字段阻断稳定存在。

## 后续建议

- 完成 `2.2` 后推进 `2.3 导出任务记录与审计`。
- 之后按 `procedure.md` 顺序推进保存视图、经营目标和风险验收。
- 若新增 MySQL 脚本变动，任务完成前必须同步应用到本地 `application-dev.yml` 指向的开发数据库并验证。
- 涉及 Git 提交时提交信息必须使用中文。
