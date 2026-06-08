# 当前任务执行单

## 状态

- 来源：`procedure.md`
- 当前阶段：正式商用套餐、订阅权益与内部账单闭环。
- 下一步待领取：`2.2 试用转正式流程`。
- 暂缓范围：真实支付、微信支付、支付宝、Stripe、发票、税务、外部财务、外部合同、邮件、短信、企微、钉钉、飞书、生产部署。

## 后续待领取步骤

### 2.2 试用转正式流程

执行入口：

- 支持从试点验收通过的租户创建正式订阅。
- 转正式时必须选择套餐、订阅周期、开始/结束时间和商务备注。
- 转正式前校验试点门禁、阻塞问题、验收结论和当前租户状态。
- 转正式操作写入平台审计和租户运营历史。

验证命令：

```powershell
mvn -f pom.xml -pl backend/saas-admin-api "-Dtest=CommercialSubscriptionServiceTest,PilotTenantAcceptanceServiceTest,PlatformTenantLifecycleServiceTest" test
```

预期结果：

- 测试应证明只有验收通过且无阻塞问题的试点租户可转正式。
- 转正式记录套餐、订阅周期、商务备注、平台审计和租户运营历史。
- 不产生真实扣费、外部通知或外部商业系统调用。
