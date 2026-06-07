# 当前任务执行单

## 状态

- 来源：`procedure.md`
- 当前阶段：数据导入、迁移与质量治理闭环。
- 本轮目标：领取 `2.1 客户导入预检与去重`。
- 暂缓范围：外部 ETL、外部数据库直连、外部数据仓库、外部 BI、任意 SQL、任意脚本、真实支付、外部消息、生产部署。

## 本轮目标

1. 支持客户名称、等级、来源、负责人、生命周期、手机号、邮箱、地址和备注等字段导入。
2. 去重规则第一版按客户名称、手机号、邮箱和租户范围判断。
3. 支持预检重复提示，正式导入默认跳过重复，后续可扩展更新策略。
4. 客户导入必须沿用租户字典、字段必填和负责人有效性校验。

## 建议当前领取步骤

### 2.1 客户导入预检与去重

执行入口：

- 新增 `TenantCustomerImportServiceTest.java`。
- 新增 `TenantCustomerImportService.java`。
- 复用导入模板和预检结果结构，补充客户维度去重与负责人校验。
- 正式导入第一版默认跳过重复客户并返回导入摘要。

验证命令：

```powershell
mvn -f pom.xml -pl backend/saas-admin-api "-Dtest=TenantCustomerImportServiceTest,TenantCustomerQueryServiceTest" test
```

## 后续建议

- 完成 `2.1` 后推进 `2.2 联系人导入与客户关联`。
- 之后按 `procedure.md` 顺序推进联系人/线索导入、商机/合同/工单迁移、数据质量、回滚和验收收口。
- 若新增 MySQL 脚本变动，任务完成前必须同步应用到本地 `application-dev.yml` 指向的开发数据库并验证。
- 涉及 Git 提交时提交信息必须使用中文。
