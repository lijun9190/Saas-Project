# 当前任务执行单

## 状态

- 来源：`review-codex.md`
- 当前阶段：评审问题修复目标三。
- 当前领取步骤：`procedure.md` 目标三 3.4「拆分 TenantCustomerQueryService 高频查询区域」。
- 暂缓范围：Redis 缓存、真实支付、外部审批、外部 IM、邮件、电话、短信、日历、外部 HR 系统、外部组织架构同步、生产部署。

## 本轮目标

将客户列表筛选、客户详情聚合、客户归属/协作范围查询从 `TenantCustomerQueryService` 中拆成较小服务或内部协作类，优先减少重复数据范围判断，并保持客户列表、详情、协作可见性、公海查询行为不变。

## 建议执行

1. 阅读 `TenantCustomerQueryService` 中客户列表、分页、详情、时间线和可见范围相关方法。
2. 先补或收紧客户查询测试，覆盖普通成员负责人范围、共享客户可见性、客户详情聚合和公海查询。
3. 抽出聚焦支撑类，优先选择客户可见范围/协作对象范围或客户详情聚合中重复度最高的部分。
4. 运行 `TenantCustomerQueryServiceTest`、客户 Controller 测试和前端 `tenantCustomers.test.js`。
5. 完成后更新 `procedure.md` 中 3.4 为 `[x]`，并将 `plan.md` 更新为 3.5。
