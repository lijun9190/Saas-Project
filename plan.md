# 当前任务执行单

## 状态

- 来源：`procedure.md`
- 当前阶段：数据导入、迁移与质量治理闭环。
- 本轮目标：领取 `2.3 线索导入与分配规则兼容`。
- 暂缓范围：外部 ETL、外部数据库直连、外部数据仓库、外部 BI、任意 SQL、任意脚本、真实支付、外部消息、生产部署。

## 本轮目标

1. 支持线索姓名、公司、来源、手机号、邮箱、负责人和备注导入。
2. 负责人为空时可按租户线索分配规则处理，或预检提示需要选择分配策略。
3. 导入线索不得绕过重复线索校验和租户数据范围。
4. 导入触发自动化时必须保留幂等保护。

## 建议当前领取步骤

### 2.3 线索导入与分配规则兼容

执行入口：

- 新增或扩展 `TenantLeadImportServiceTest.java`。
- 新增 `TenantLeadImportService.java` 或扩展现有线索导入服务。
- 复用导入模板和通用预检结果结构，补充线索重复、负责人/分配策略和自动化幂等保护。
- 正式导入只创建通过预检的线索，负责人为空时按受控分配策略处理。

验证命令：

```powershell
mvn -f pom.xml -pl backend/saas-admin-api "-Dtest=TenantLeadImportServiceTest,TenantLeadAssignmentServiceTest,TenantAutomationExecutionServiceTest" test
```

## 后续建议

- 完成 `2.3` 后推进 `2.4 导入错误报告与重试`。
- 之后按 `procedure.md` 顺序推进导入错误报告、商机/合同/工单迁移、数据质量、回滚和验收收口。
- 若新增 MySQL 脚本变动，任务完成前必须同步应用到本地 `application-dev.yml` 指向的开发数据库并验证。
- 涉及 Git 提交时提交信息必须使用中文。
