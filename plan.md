# 当前任务执行单

## 状态

- 来源：`procedure.md`
- 当前阶段：数据导入、迁移与质量治理闭环。
- 本轮目标：领取 `3.1 商机导入`。
- 暂缓范围：外部 ETL、外部数据库直连、外部数据仓库、外部 BI、任意 SQL、任意脚本、真实支付、外部消息、生产部署。

## 本轮目标

1. 支持商机名称、客户、负责人、阶段、金额、预计成交日期、来源和备注导入。
2. 客户必须能通过客户编号或名称唯一关联。
3. 阶段必须来自租户阶段配置，金额字段受权限和格式校验。
4. 导入商机不得绕过销售管道和负责人有效性校验。

## 建议当前领取步骤

### 3.1 商机导入

执行入口：

- 新增 `TenantOpportunityImportServiceTest.java`。
- 新增 `TenantOpportunityImportService.java` 或扩展现有商机导入服务。
- 复用导入模板和通用预检结果结构，补充客户关联、阶段、金额、负责人和销售管道校验。
- 正式导入只创建通过预检的商机，金额和阶段校验必须在后端执行。

验证命令：

```powershell
mvn -f pom.xml -pl backend/saas-admin-api "-Dtest=TenantOpportunityImportServiceTest,TenantOpportunityServiceTest" test
```

## 后续建议

- 完成 `3.1` 后推进 `3.2 合同导入`。
- 之后按 `procedure.md` 顺序推进合同、工单/活动迁移、跨对象依赖、数据质量、回滚和验收收口。
- 若新增 MySQL 脚本变动，任务完成前必须同步应用到本地 `application-dev.yml` 指向的开发数据库并验证。
- 涉及 Git 提交时提交信息必须使用中文。
