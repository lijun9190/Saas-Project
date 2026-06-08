# 当前任务执行单

## 状态

- 来源：`procedure.md`
- 当前阶段：正式商用套餐、订阅权益与内部账单闭环。
- 下一步待领取：`2.1 租户订阅模型`。
- 暂缓范围：真实支付、微信支付、支付宝、Stripe、发票、税务、外部财务、外部合同、邮件、短信、企微、钉钉、飞书、生产部署。

## 后续待领取步骤

### 2.1 租户订阅模型

执行入口：

- 新增租户订阅模型，记录租户、套餐、订阅状态、开始时间、结束时间、试用标记、续费提醒时间和备注。
- 状态支持试用中、待转正式、正式、暂停、到期、取消和归档。
- 状态变更必须记录历史、操作人、原因和时间。
- 订阅状态不触发真实扣费或外部通知。

建议文件：

- `CommercialSubscriptionService.java`
- `CommercialSubscriptionServiceTest.java`

验证命令：

```powershell
mvn -f pom.xml -pl backend/saas-admin-api "-Dtest=CommercialSubscriptionServiceTest,PlatformTenantLifecycleServiceTest" test
```

预期结果：

- 测试应证明租户订阅模型、状态枚举、历史记录和平台审计可用。
- 不产生真实扣费、外部通知或外部商业系统调用。
