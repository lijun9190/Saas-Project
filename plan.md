# 当前任务执行单

## 状态

- 来源：`procedure.md`
- 当前阶段：数据导入、迁移与质量治理闭环。
- 本轮目标：领取 `1.3 文件解析与预检服务`。
- 暂缓范围：外部 ETL、外部数据库直连、外部数据仓库、外部 BI、任意 SQL、任意脚本、真实支付、外部消息、生产部署。

## 本轮目标

1. 支持受控 CSV 文件解析，后续可扩展 Excel。
2. 预检覆盖表头识别、必填校验、类型校验、字典校验、阶段校验、日期格式、手机号和邮箱格式。
3. 预检只生成行级错误和统计摘要，不写业务表。
4. 文件解析异常必须脱敏，不输出本地路径、堆栈或文件内容原文。

## 建议当前领取步骤

### 1.3 文件解析与预检服务

执行入口：

- 新增 `TenantImportPreviewService.java`。
- 新增 `TenantImportPreviewServiceTest.java`。
- 复用 `TenantImportTemplateService` 的字段白名单、字段类型、字典和阶段选项。
- 对 CSV 表头和行内容生成行级错误与统计摘要。

验证命令：

```powershell
mvn -f pom.xml -pl backend/saas-admin-api "-Dtest=TenantImportPreviewServiceTest,TenantImportTemplateServiceTest" test
```

预期结果：

- 测试应先因导入预检服务尚未实现而失败。
- 实现完成后，测试应证明 CSV 解析、字段白名单、必填、类型、字典、阶段和异常脱敏可用。

## 后续建议

- 完成 `1.3` 后推进 `1.4 导入中心前端基线`。
- 之后按 `procedure.md` 顺序推进文件解析预检、客户/联系人/线索导入、商机/合同/工单迁移、数据质量、回滚和验收收口。
- 若新增 MySQL 脚本变动，任务完成前必须同步应用到本地 `application-dev.yml` 指向的开发数据库并验证。
- 涉及 Git 提交时提交信息必须使用中文。
