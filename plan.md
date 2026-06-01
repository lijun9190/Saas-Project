# 当前任务执行单

## 状态

- 来源：`procedure.md`
- 当前阶段：对象配置、页面布局与业务模板继续推进。
- 本轮目标：在已完成对象布局和字段规则基础上，补齐行业模板。
- 暂缓范围：真实支付、邮件、电话、短信、日历、企微、钉钉、飞书、原生 App、生产部署。

## 八大目标

1. 审批流与关键业务管控。
2. 售后服务与客户成功。
3. 开放 API 与内部集成底座。
4. 高级报表与自定义分析。
5. 对象配置、页面布局与业务模板。
6. 客户关系网络与集团客户。
7. 移动外勤与拜访管理。
8. 准商业稳定性与验收收口。

## 建议当前领取步骤

### 5.3 `[ ]` 行业模板

**目标**
- 预置通用销售、B2B 服务、渠道销售、售后服务四类模板。
- 模板包含字段、布局、销售阶段、工单类型、自动化规则示例。
- 租户可一键套用模板，套用动作写入审计。

**建议改动**
- 新增行业模板模型、Mapper、建表脚本和服务层测试。
- 模板套用时复用对象布局、字段规则、销售流程、工单类型和自动化规则的现有服务边界。
- CRM 配置页只展示站内模板套用能力，不承诺外部系统集成。

**建议验证**

```powershell
mvn -f pom.xml -pl backend/saas-admin-api "-Dtest=TenantIndustryTemplateServiceTest,DemoTenantSeedServiceTest,DatabaseSchemaTest" test
node web-admin/tests/tenantCrmConfiguration.test.js
cd web-admin; npm run build
```

## 后续建议

- 完成 `5.3` 后，继续推进 `5.4` 列表视图配置增强。
- 每完成一个步骤后更新 `procedure.md` 对应勾选状态和一行完成摘要。
- 涉及 Git 提交时提交信息必须使用中文。
