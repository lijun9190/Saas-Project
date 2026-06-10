# P1.4 客户成功与工单运营盘点

## 现有能力

- 客户成功入口：`TenantCustomerSuccess.vue` 已接入客户成功工作台、经营指标、风险处理、交接预览和交接复核；路由为 `/tenant/crm/customer-success`，菜单权限沿用 `crm.customer.manage` 和 `customer.success`。
- 客户健康读模型：`TenantCustomerHealthService` 已聚合客户、合同、商机、工单、拜访、跟进任务和附件元数据，输出健康分、健康等级、续约风险原因和建议动作，并过滤附件存储键。
- 续约风险闭环：`TenantRenewalRiskService` 已支持风险列表、站内自动化动作触发、风险处理状态记录和业务规则默认续约窗口。
- 工单基础流转：`TenantTicketService` 已支持工单创建、状态流转、详情、处理记录、客户 360 工单摘要、编号规则、客户数据范围校验和审计。
- SLA 基础能力：`TenantTicketSlaService` 已按优先级计算首次响应和解决期限，并输出逾期/即将逾期工单风险。
- 权限与审计：工单读写继承客户对象权限；风险处理、回访、交接和状态流转已有站内记录或审计入口。

## P1.4 缺口与本轮改造

- 工单队列与业务时间：补齐 `queueCode`、`firstResponseDueAt`、业务时间日历、工作日工作时段、暂停原因和超时标记，工作台可按队列和状态筛选。
- 工单升级、模板、关闭和复开：补齐升级原因、升级级别、处理模板编码、关闭原因、复开原因、复开次数和处理记录，继续只做站内流转。
- 健康策略配置：新增客户健康策略服务，输出评分规则、风险等级、到期窗口、产品使用信号占位、负责人范围和启停状态；产品使用信号仅占位，不接外部埋点或 BI。
- 续约 playbook：新增续约 playbook 服务，支持风险客户动作清单、批量生成站内待办、客户成功阶段推进、生命周期时间线和审计。
- 客户成功工作台：新增客成阶段、工单状态、工单队列筛选，展示 SLA、升级、复开字段，并提供风险批量处理中和续约动作批量生成入口。
- 权限与安全：新增动作均绑定登录态租户和服务端对象范围；前端不提交 `tenantId`；批量处理逐项调用后端受控接口；页面不承诺外部审批、外部消息、外部工单或生产调度能力。

## 验证入口

- 后端窄测：`TenantTicketSlaServiceTest`、`TenantTicketServiceTest`、`TenantCustomerHealthStrategyServiceTest`、`TenantRenewalPlaybookServiceTest`、`TenantCustomerSuccessWorkbenchServiceTest`。
- 前端行为测试：`tenantCustomerSuccessWorkbench.test.js`、`tenantCustomerSuccess.test.js`、`tenantTickets.test.js`。
- 数据库结构：`schema.sql` 和 `crm_ticket_schema_patch.sql` 已同步工单运营字段和 SLA 业务时间字段。
