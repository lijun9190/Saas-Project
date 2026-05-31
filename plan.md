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

### 8.4 `[ ]` 空状态、引导和演示数据升级

**目标**
- 关键页面补真实业务空状态和下一步动作入口。
- 三类演示租户补产品、报价、合同、生命周期、报表和数据质量样例。
- 不在文案中承诺真实支付或真实外部消息能力。

**建议改动**
- `web-admin/src/views/SalesWorkbench.vue`
- `web-admin/src/views/TenantCustomers.vue`
- `web-admin/src/views/TenantLeads.vue`
- `web-admin/src/views/TenantOpportunities.vue`
- `backend/saas-admin-api/src/main/resources/db/seed.sql`

**建议验证**

```powershell
node web-admin/tests/tenantEmptyStates.test.js
cd web-admin && npm run build
```

## 后续建议

- 优先按 `procedure.md` 从目标一开始推进，先补客户经营深度，再进入报价合同和数据迁移。
- 每完成一个步骤后更新 `procedure.md` 对应勾选状态和完成摘要。
- 涉及 Git 提交时提交信息必须使用中文。
