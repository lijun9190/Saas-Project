# 当前任务执行单

## 状态

- 来源：`procedure.md`
- 当前阶段：售后服务与客户成功继续推进。
- 本轮目标：在已完成工单、流转和 SLA 风险基础上，补齐客户回访与满意度。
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

### 2.4 `[ ]` 客户回访与满意度

**目标**
- 支持对客户、合同或工单创建回访记录。
- 回访记录包含满意度、问题摘要、下一步动作和回访人。
- 客户 360 展示满意度趋势和最近回访。

**建议改动**
- 新增客户成功回访记录模型、Mapper、建表脚本和服务层测试。
- 复用客户、合同、工单租户边界校验，避免跨租户创建回访。
- 前端客户详情只展示站内回访记录和满意度，不承诺外部问卷、短信或 IM 触达。

**建议验证**

```powershell
mvn -f pom.xml -pl backend/saas-admin-api "-Dtest=TenantCustomerSuccessServiceTest,TenantCustomerQueryServiceTest,DatabaseSchemaTest" test
node web-admin/tests/tenantCustomerSuccess.test.js
cd web-admin; npm run build
```

## 后续建议

- 完成 `2.4` 后，继续推进 `2.5` 客户成功看板。
- 每完成一个步骤后更新 `procedure.md` 对应勾选状态和一行完成摘要。
- 涉及 Git 提交时提交信息必须使用中文。
