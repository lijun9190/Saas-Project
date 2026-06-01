# 当前任务执行单

## 状态

- 来源：`procedure.md`
- 当前阶段：客户关系网络与集团客户继续推进。
- 本轮目标：在已完成客户层级、客户关系图谱和联系人关系网络基础上，补齐集团客户汇总。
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

### 6.4 `[ ]` 集团客户汇总

**目标**
- 集团视图汇总下属客户的商机、合同、工单、回访和续约风险。
- 支持从集团客户跳转到子客户明细。
- 报表支持集团维度统计。

**建议改动**
- 新增集团客户汇总服务，复用客户层级关系和现有商机、合同、工单、回访数据源。
- 客户详情页增加集团汇总卡片，子客户条目可跳转到客户详情。
- 报表中心增加集团维度入口，避免绕过现有租户和负责人可见范围。

**建议验证**

```powershell
mvn -f pom.xml -pl backend/saas-admin-api "-Dtest=TenantCustomerGroupReportServiceTest,TenantCustomerQueryServiceTest,TenantPivotReportServiceTest,DatabaseSchemaTest" test
node web-admin/tests/tenantCustomerRelationships.test.js
node web-admin/tests/tenantReports.test.js
cd web-admin; npm run build
```

## 后续建议

- 完成 `6.4` 后，继续推进 `6.5` 客户关系导入导出。
- 每完成一个步骤后更新 `procedure.md` 对应勾选状态和一行完成摘要。
- 涉及 Git 提交时提交信息必须使用中文。
