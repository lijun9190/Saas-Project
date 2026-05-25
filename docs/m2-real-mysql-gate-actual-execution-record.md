# M2 真实库门禁实际执行记录

> 用途：记录 M2 真实 MySQL 门禁在用户确认的非生产测试库上的实际执行结果。本记录只保存脱敏环境代号、测试类、用例数量和结论，不记录真实账号、数据库连接串、密码、Token、生产地址、完整 SQL、客户资料、联系人、订单明细或请求头。

## 执行基本信息

| 字段 | 记录 |
| --- | --- |
| 执行时间 | 2026-05-25 23:26 本地时间 |
| 非生产测试库确认 | 用户确认该库为个人开发测试库，可写入测试数据并允许自动回滚或清理本轮测试数据 |
| 执行环境代号 | `local-test-mysql` |
| 参数来源 | 用户本地安全配置和项目 datasource 回退配置；执行记录不保存真实值 |
| 执行命令类别 | Maven 真实 MySQL 集成测试门禁 |
| 执行结论 | 通过 |
| 失败阶段 | 不适用，未失败 |
| 未执行原因 | 不适用，已实际执行 |
| 复跑计划 | 后续修改租户隔离、CRM 导入导出、CRM 设置、支付回调幂等或平台审计逻辑后重新执行 |
| 风险回填 | `M2-RISK-001` 可由未关闭更新为待复核；关闭仍需放行判定记录确认 |

## 测试结果摘要

| 测试类 | 用例数 | 失败 | 错误 | 跳过 | 结论 |
| --- | --- | --- | --- | --- | --- |
| `RealMysqlCrmImportExportIsolationIntegrationTest` | 5 | 0 | 0 | 0 | 通过 |
| `RealMysqlCrmSettingsIntegrationTest` | 2 | 0 | 0 | 0 | 通过 |
| `RealMysqlMemberIsolationIntegrationTest` | 3 | 0 | 0 | 0 | 通过 |
| `RealMysqlPaymentCallbackIdempotencyIntegrationTest` | 3 | 0 | 0 | 0 | 通过 |
| `RealMysqlPlatformCrossTenantAuditIntegrationTest` | 3 | 0 | 0 | 0 | 通过 |
| `RealMysqlTenantIsolationIntegrationTest` | 6 | 0 | 0 | 0 | 通过 |

## Maven 汇总

- `Tests run: 22`
- `Failures: 0`
- `Errors: 0`
- `Skipped: 0`
- `BUILD SUCCESS`

## 覆盖结论

- 租户隔离：真实 MySQL 门禁通过。
- 成员隔离：真实 MySQL 门禁通过。
- CRM 导入导出租户边界：真实 MySQL 门禁通过。
- CRM 设置持久化和冲突识别：真实 MySQL 门禁通过。
- Mock 支付回调幂等：真实 MySQL 门禁通过。
- 平台跨租户审计和异常订单处理历史：真实 MySQL 门禁通过。

## 敏感信息禁止项

- 不得记录真实账号、真实手机号、真实邮箱、真实企业名、客户资料、联系人或订单明细。
- 不得记录连接串、数据库地址、数据库用户名、数据库密码或完整 SQL。
- 不得记录 Token、Cookie、Authorization 请求头、私钥、证书或 API Key。
- 不得记录生产环境地址、生产库名称、生产业务编号或可反查真实客户的信息。

## 下一步优先项

1. 将 `M2-RISK-001` 更新为待复核，等待最终放行判定记录确认是否关闭。
2. 继续复核平台审计缺口和备份恢复实际演练风险。
3. 若后续修改真实库门禁覆盖的核心逻辑，必须重新执行本门禁。
