# 当前任务执行单

## 状态

- 来源：`procedure.md`
- 当前阶段：真实 CRM 高频能力增强规划已重置。
- 本轮目标：在不接真实支付、不接真实外部沟通系统的前提下，把项目从“轻量 CRM 可试用/可演示”推进到“不接支付的准商业 CRM”。
- 暂缓范围：邮件、电话、日历、企微、钉钉、飞书等外部沟通集成；真实支付和生产部署。

## 八大目标

1. 客户 360 与客户生命周期。
2. 产品、报价与合同闭环。
3. 销售漏斗、预测与过程管理深化。
4. 报表中心图表化与钻取。
5. 数据迁移、导入与数据质量治理。
6. 自动化规则与提醒频控增强。
7. 组织权限、协作与审计深化。
8. 前端体验、移动适配与发布验收。

## 建议当前领取步骤

### 6.5 `[ ]` 自动化试运行和影响预估

**目标**
- 每条规则保存前支持试运行，返回预计命中对象数、预计动作数和跳过原因。
- 试运行不写业务数据，只写必要的脱敏操作审计。
- 前端规则编辑页展示试运行结果。

**建议改动**
- `backend/saas-admin-api/src/main/java/com/aicode/saas/service/TenantAutomationService.java`
- `backend/saas-admin-api/src/main/java/com/aicode/saas/service/TenantAutomationExecutionService.java`
- `web-admin/src/views/TenantAutomationRules.vue`

**建议验证**

```powershell
mvn -f pom.xml -pl backend/saas-admin-api "-Dtest=TenantAutomationServiceTest,TenantAutomationExecutionServiceTest" test
node web-admin/tests/tenantAutomationRules.test.js
cd web-admin && npm run build
```

## 后续建议

- 优先按 `procedure.md` 从目标一开始推进，先补客户经营深度，再进入报价合同和数据迁移。
- 每完成一个步骤后更新 `procedure.md` 对应勾选状态和完成摘要。
- 涉及 Git 提交时提交信息必须使用中文。
