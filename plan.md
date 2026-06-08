# 当前任务执行单

## 状态

- 来源：`procedure.md`
- 当前阶段：正式商用套餐、订阅权益与内部账单闭环。
- 下一步待领取：`3.2 用量超限拦截`。
- 暂缓范围：真实支付、微信支付、支付宝、Stripe、发票、税务、外部财务、外部合同、邮件、短信、企微、钉钉、飞书、生产部署。

## 后续待领取步骤

### 3.2 用量超限拦截

执行入口：

- 在成员创建、客户创建、附件上传、自动化规则创建、导出和导入入口接入限额判断。
- 超限时返回模块、当前用量、限制值和升级建议。
- 超限不影响已有数据读取。
- 平台管理员可设置短期豁免，豁免必须记录原因和有效期。

验证命令：

```powershell
mvn -f pom.xml -pl backend/saas-admin-api "-Dtest=CommercialLimitGuardServiceTest,TenantMemberServiceTest,TenantAttachmentQuotaServiceTest,TenantReportExportServiceTest,TenantImportJobServiceTest" test
```

预期结果：

- 成员、客户、附件、自动化规则、导出和导入入口均执行后端限额保护。
- 超限响应包含模块、当前用量、限制值和升级建议。
- 平台短期豁免具备原因、有效期和审计记录。
