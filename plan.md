# 当前任务执行单

## 状态

- 来源：`procedure.md`
- 当前阶段：数据导入、迁移与质量治理闭环。
- 本轮目标：领取 `1.2 导入模板与字段映射`。
- 暂缓范围：外部 ETL、外部数据库直连、外部数据仓库、外部 BI、任意 SQL、任意脚本、真实支付、外部消息、生产部署。

## 本轮目标

1. 为客户、联系人、线索、商机、合同、工单、拜访和跟进记录定义受控导入模板。
2. 模板字段包含字段编码、显示名称、是否必填、数据类型、字典来源、示例值和说明。
3. 字段映射只允许映射到后端白名单字段，不接受任意字段名。
4. 模板规则应读取租户业务配置中心的字典、阶段和必填规则。

## 建议当前领取步骤

### 1.2 导入模板与字段映射

执行入口：

- 新增 `TenantImportTemplateService.java`。
- 新增 `TenantImportTemplateServiceTest.java`。
- 复用租户业务配置中心已有字典、阶段和字段配置服务。
- 对导入字段白名单、必填规则和字典来源做服务端校验。

验证命令：

```powershell
mvn -f pom.xml -pl backend/saas-admin-api "-Dtest=TenantImportTemplateServiceTest,TenantDictionaryConfigServiceTest,TenantFieldConfigServiceTest" test
```

预期结果：

- 测试应先因导入模板服务尚未实现而失败。
- 实现完成后，测试应证明受控模板、字段白名单、必填规则和租户配置读取可用。

## 后续建议

- 完成 `1.2` 后推进 `1.3 文件解析与预检服务`。
- 之后按 `procedure.md` 顺序推进文件解析预检、客户/联系人/线索导入、商机/合同/工单迁移、数据质量、回滚和验收收口。
- 若新增 MySQL 脚本变动，任务完成前必须同步应用到本地 `application-dev.yml` 指向的开发数据库并验证。
- 涉及 Git 提交时提交信息必须使用中文。
