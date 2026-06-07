# 当前任务执行单

## 状态

- 来源：`procedure.md`
- 当前阶段：数据导入、迁移与质量治理闭环。
- 本轮目标：领取 `2.4 导入错误报告与重试`。
- 暂缓范围：外部 ETL、外部数据库直连、外部数据仓库、外部 BI、任意 SQL、任意脚本、真实支付、外部消息、生产部署。

## 本轮目标

1. 支持下载导入错误报告，包含行号、字段、错误原因和建议修正方式。
2. 错误报告不得包含敏感配置、堆栈、本地路径或隐藏字段原文。
3. 支持基于失败批次重新上传修正文件并保留关联关系。
4. 错误报告下载写入审计。

## 建议当前领取步骤

### 2.4 导入错误报告与重试

执行入口：

- 新增 `TenantImportErrorReportServiceTest.java`。
- 新增 `TenantImportErrorReportService.java` 或扩展现有导入任务/批次服务。
- 复用预检和导入任务行级错误结构，生成受控 CSV 错误报告。
- 补充错误报告脱敏、重试关联和下载审计。

验证命令：

```powershell
mvn -f pom.xml -pl backend/saas-admin-api "-Dtest=TenantImportErrorReportServiceTest,TenantImportAuditServiceTest" test
node web-admin/tests/tenantImportCenter.test.js
```

## 后续建议

- 完成 `2.4` 后推进 `3.1 商机导入`。
- 之后按 `procedure.md` 顺序推进商机、合同、工单/活动迁移、跨对象依赖、数据质量、回滚和验收收口。
- 若新增 MySQL 脚本变动，任务完成前必须同步应用到本地 `application-dev.yml` 指向的开发数据库并验证。
- 涉及 Git 提交时提交信息必须使用中文。
