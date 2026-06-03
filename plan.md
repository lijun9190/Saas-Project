# 当前任务执行单

## 状态

- 来源：`review-codex.md`
- 当前阶段：评审问题修复目标三。
- 当前领取步骤：`procedure.md` 目标三 3.5「拆分平台指标与 Boss Dashboard 查询区域」。
- 暂缓范围：Redis 缓存、真实支付、外部审批、外部 IM、邮件、电话、短信、日历、外部 HR 系统、外部组织架构同步、生产部署。

## 本轮目标

将 `PlatformMetricsQueryService` 与 `TenantBossDashboardQueryService` 中趋势、汇总、风险提醒等低耦合查询拆成小型支撑服务，保持平台指标和 Boss Dashboard 响应字段兼容。

## 建议执行

1. 阅读 `PlatformMetricsQueryService`、`TenantBossDashboardQueryService` 和相关测试，找出趋势、汇总、风险提醒的低耦合区域。
2. 先补或收紧平台指标、Boss Dashboard 测试，覆盖响应字段兼容和关键统计口径。
3. 抽出一个小型支撑服务，优先选择重复统计口径或独立趋势计算区域。
4. 运行平台指标和 Boss Dashboard 相关测试。
5. 完成后更新 `procedure.md` 中 3.5 为 `[x]`，并将 `plan.md` 更新为 4.1。
