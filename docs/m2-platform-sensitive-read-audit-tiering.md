# M2 平台高敏只读入口审计分层清单

> 本清单用于 M2 稳定公开商用前约束平台只读入口的审计策略。清单只记录入口、敏感等级、审计动作建议和升级条件，不记录数据库密码、连接串、Token、真实客户数据、完整 SQL、完整请求头、完整支付凭证、私钥或证书内容。

## 1. 分层目标

- 平台只读入口仍可能暴露跨租户经营状态、收入、健康告警和订阅风险，不能只依赖平台角色校验和人工口头约定。
- 分层后优先保障高风险钻取、导出和异常详情可追溯，避免对低风险首页聚合指标写入过多噪声审计。
- 所有审计详情只允许记录操作者、入口名称、目标对象编号、筛选条件摘要和统计数量，不写真实客户资料、精确排障明细或敏感凭证。

## 2. 分层口径

| 分层 | 含义 | 当前放行策略 | 升级条件 |
| --- | --- | --- | --- |
| P1 必须写审计 | 平台账号查看单一租户、单一订单、异常详情、导出结果或可定位具体企业风险的入口。 | 已有入口必须写平台审计；新入口上线前必须补测试或真实库验证。 | 涉及导出、钻取、异常详情、单租户详情、单订单详情、用户操作历史详情时保持 P1。 |
| P2 策略登记 | 平台账号查看跨租户聚合、健康状态、租户列表或到期列表，当前主要用于运营观察。 | 必须登记入口、敏感等级、脱敏边界和拟定审计动作；开放更多角色或增加导出/钻取时升级为 P1。 | 增加导出、批量下载、按敏感维度筛选、异常详情、客户级明细或非管理员角色访问时升级为 P1。 |
| P3 角色校验 | 平台字典、低敏配置或已由其他 P1/P2 入口汇总展示的辅助只读数据。 | 后端平台角色校验必须存在，暂不单独写访问审计。 | 一旦包含租户经营、支付、健康告警、登录日志或用户隐私字段，至少升级为 P2。 |

## 3. 平台只读入口分层

| 平台入口 | 当前接口 | 敏感等级 | 当前审计或策略 | 下一步 |
| --- | --- | --- | --- | --- |
| 平台租户详情 | `GET /api/platform/tenants/{tenantId}` | P1 必须写审计 | 已写 `tenant.detail_viewed`，只记录平台查看租户编号。 | 保留真实 MySQL 平台跨租户审计回归。 |
| 平台订单详情 | `GET /api/platform/orders/{orderNo}` | P1 必须写审计 | 已写 `order.detail_viewed`，不记录支付流水、失败原因或回调明细。 | 保留订单详情审计脱敏回归。 |
| 平台用户操作历史 | `GET /api/platform/users/{userId}/operation-history` | P1 必须写审计 | 查看已写 `platform.user_operation_history_viewed`，导出已写 `platform.user_operation_history_exported`，只记录目标用户、脱敏筛选摘要和数量。 | 保留用户操作历史查看、导出审计脱敏回归。 |
| 登录日志导出 | `GET /api/platform/login-logs/export` | P1 必须写审计 | 已写 `platform.login_logs_exported`，审计只记录脱敏筛选摘要和导出数量。 | 后续保留登录日志导出脱敏和平台审计回归。 |
| 生产健康检查 | `GET /api/platform/health` | P1 必须写审计 | 已写 `platform.health_viewed`，只记录整体状态、数据库状态、订阅到期任务状态和告警数量。 | 保留健康检查查看审计脱敏回归；若增加异常详情或排障下载，继续按 P1 补充更细审计。 |
| 生产健康告警活跃摘要 | `/api/platform/health` 中的 `healthAlerts` | P2 策略登记 | 当前只返回活跃告警摘要，不记录数据库连接串、SQL、密码或 Token。 | 告警导出、排障详情或批量下载时升级为 P1。 |
| 生产健康告警操作 | `PATCH /api/platform/health/alerts/{alertId}` | P1 必须写审计 | 确认已写 `platform.health_alert_acknowledged`，关闭已写 `platform.health_alert_closed`，只记录告警编号、来源、级别、操作类型和脱敏摘要。 | 后续接入持久化告警表、导出或排障详情时继续补更细审计。 |
| 平台概览统计 | `GET /api/platform/overview` | P1 必须写审计 | 已写 `platform.overview_viewed`，只记录租户数、订单数、线索数和聚合列表长度。 | 保留概览查看审计脱敏回归；增加收入钻取或租户钻取时继续补更细审计。 |
| 平台概览导出 | `GET /api/platform/overview/export` | P1 必须写审计 | 已写 `platform.overview_exported`，只记录租户数、订单数、收入维度数量和趋势分桶天数。 | 增加订单明细、租户明细或客户级明细导出时继续补更细审计。 |
| 平台租户健康度摘要 | `GET /api/platform/tenant-health/summary` | P1 必须写审计 | 已写 `platform.tenant_health_summary_viewed`，只记录租户总数、最近活跃租户数、风险租户数、待跟进租户数和分桶数量。 | 增加租户钻取、联系人字段或客户级明细时继续补更细审计。 |
| 平台租户健康度导出 | `GET /api/platform/tenant-health/export` | P1 必须写审计 | 已写 `platform.tenant_health_summary_exported`，只记录租户总数、最近活跃租户数、风险租户数、待跟进租户数和分桶数量。 | 增加订单明细、联系人字段或客户级明细导出时继续补更细审计。 |
| 平台使用趋势摘要 | `GET /api/platform/usage-trend/summary` | P1 必须写审计 | 已写 `platform.usage_trend_summary_viewed`，只记录趋势天数、最近 7 天线索数、客户数、增长租户数、沉默租户数和分桶数量。 | 增加租户钻取、联系人字段、客户级明细或来源细分时继续补更细审计。 |
| 平台使用趋势导出 | `GET /api/platform/usage-trend/export` | P1 必须写审计 | 已写 `platform.usage_trend_summary_exported`，只记录趋势天数、趋势分桶数量、租户分桶数量和聚合数量。 | 增加客户级明细、来源细分或负责人维度导出时继续补更细审计。 |
| 平台留存摘要 | `GET /api/platform/retention/summary` | P1 必须写审计 | 已写 `platform.retention_summary_viewed`，只记录最近 7 天区间、前 7 天区间、活跃租户数、连续活跃租户数、回流风险租户数和分桶数量。 | 增加联系人字段、客户级明细或活跃明细时继续补更细审计。 |
| 平台留存导出 | `GET /api/platform/retention/export` | P1 必须写审计 | 已写 `platform.retention_summary_exported`，只记录日期区间、导出数量、连续活跃租户数和回流风险租户数。 | 增加客户级明细、负责人维度或活跃明细导出时继续补更细审计。 |
| 单租户留存钻取 | `GET /api/platform/retention/tenants/{tenantId}` | P1 必须写审计 | 已写 `platform.tenant_retention_detail_viewed`，只记录目标租户编号、日期区间、留存状态、枚举原因和聚合活跃数量。 | 增加活跃明细、客户级明细、导出或负责人维度时继续补更细审计。 |
| 平台租户列表 | `GET /api/platform/tenants` | P1 必须写审计 | 已写 `platform.tenant_list_viewed`，只记录返回数量、启停状态数量和付费套餐数量。 | 保留租户列表查看审计脱敏回归；增加导出、批量筛选、精确联系人字段或异常详情时继续补更细审计。 |
| 订阅到期列表 | `GET /api/platform/subscription-expiries` | P1 必须写审计 | 查看已写 `platform.subscription_expiry_list_viewed`，导出已写 `platform.subscription_expiry_list_exported`，只记录脱敏筛选摘要、返回数量和到期状态数量。 | 租户钻取、批量提醒失败详情或客户级明细时继续按 P1 补更细审计。 |
| 支付对账汇总 | `GET /api/platform/payment-reconciliation/summary` | P1 必须写审计 | 已写 `platform.payment_reconciliation_summary_viewed`，只记录回调总数、异常数量和状态聚合数量。 | 接入真实账单文件、导出、单笔异常详情或第三方流水明细时继续补更细审计。 |
| 平台套餐列表 | `GET /api/platform/plans` | P3 角色校验 | 属于平台配置只读入口，后端平台角色校验仍必须存在。 | 变更套餐权益走写操作审计，列表本身暂不新增查看审计。 |
| 权限字典读取 | `GET /api/platform/rbac/permissions` | P3 角色校验 | 权限字典只读，变更权限和角色已由写操作审计覆盖。 | 若新增权限导出或角色差异钻取，升级为 P2。 |

## 4. P1 审计详情模板

- 单对象查看：`平台查看{对象类型} {脱敏对象编号} 详情`。
- 导出入口：`平台导出{入口名称}，筛选={脱敏筛选摘要}，数量={行数}`。
- 异常详情：`平台查看{异常类型}详情，目标={脱敏对象编号}，状态={状态码或枚举}`。
- 只记录编号、枚举、数量和日期范围，不记录完整请求头、真实 IP 精确定位、支付凭证、客户联系方式或错误堆栈。

## 5. P2 观察项

| 观察项 | 拟定动作 | 升级触发 |
| --- | --- | --- |
| 生产健康告警导出 | `platform.health_alert_exported` | 告警沉淀为持久化列表、批量下载或排障详情。 |

## 6. 敏感信息边界

- 不得记录数据库密码。
- 不得记录连接串。
- 不得记录 Token。
- 不得记录真实客户数据。
- 不得记录完整 SQL。
- 不得记录完整请求头、完整支付凭证、私钥、证书内容、真实生产访问地址或精确定位 IP。
- 审计详情、测试断言、文档清单和执行记录必须脱敏后再进入仓库。

## 7. 本轮结论

- 本轮先完成高敏只读入口审计分层和自动化守卫，不直接给所有只读入口批量写审计。
- 已有 P1 查看审计继续保留：`tenant.detail_viewed`、`order.detail_viewed`。
- 订阅到期列表查看和导出、登录日志导出、平台用户操作历史、生产健康检查、生产健康告警操作、平台概览统计、平台概览导出、平台租户健康度摘要、平台租户健康度导出、平台使用趋势摘要、平台使用趋势导出、平台留存摘要、平台留存导出、单租户留存钻取、平台租户列表和支付对账汇总已升级为 P1 审计，分别使用 `platform.subscription_expiry_list_viewed`、`platform.subscription_expiry_list_exported`、`platform.login_logs_exported`、`platform.user_operation_history_viewed`、`platform.user_operation_history_exported`、`platform.health_viewed`、`platform.health_alert_acknowledged`、`platform.health_alert_closed`、`platform.overview_viewed`、`platform.overview_exported`、`platform.tenant_health_summary_viewed`、`platform.tenant_health_summary_exported`、`platform.usage_trend_summary_viewed`、`platform.usage_trend_summary_exported`、`platform.retention_summary_viewed`、`platform.retention_summary_exported`、`platform.tenant_retention_detail_viewed`、`platform.tenant_list_viewed`、`platform.payment_reconciliation_summary_viewed`。
- 支付对账汇总查看审计只记录回调总数、异常数量和状态聚合数量；后续一旦接入真实账单文件、导出或单笔异常详情，必须继续补更细审计。
