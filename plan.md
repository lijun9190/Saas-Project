# 当前任务执行单

## 状态

- 来源：`procedure.md`
- 当前阶段：审批流与关键业务管控继续推进。
- 本轮目标：在已完成审批数据模型、报价审批和合同审批基础上，补齐折扣与金额阈值审批规则。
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

### 1.4 `[ ]` 折扣和金额阈值审批规则

**目标**
- 租户可配置报价折扣阈值、合同金额阈值和审批人角色。
- 超出阈值自动要求审批，未超阈值可直接通过。
- 前端提交报价/合同时展示是否触发审批。

**建议改动**
- 在现有 `TenantApprovalService` 基础上抽出审批规则读取与阈值判断，优先保持单节点审批。
- 报价提交时读取报价总额、折扣或后续规则字段，合同创建时读取合同金额。
- 前端报价和合同交互只展示站内审批触发结果，不承诺外部 OA、邮件或 IM。

**建议验证**

```powershell
mvn -f pom.xml -pl backend/saas-admin-api "-Dtest=TenantApprovalRuleServiceTest,TenantQuoteServiceTest,TenantContractServiceTest" test
node web-admin/tests/tenantQuotes.test.js
node web-admin/tests/tenantContracts.test.js
```

## 后续建议

- 完成 `1.4` 后，继续推进 `1.5` 审批中心页面。
- 每完成一个步骤后更新 `procedure.md` 对应勾选状态和一行完成摘要。
- 涉及 Git 提交时提交信息必须使用中文。
