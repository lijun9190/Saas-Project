# 当前任务执行单

## 状态

- 来源：`procedure.md`
- 当前阶段：自动化真实动作执行器。
- 本轮目标：领取 `3.1 商机阶段变化触发兼容回归`。
- 暂缓范围：真实支付、邮件、电话、短信、日历、企微、钉钉、飞书、原生 App、生产部署。

## 本轮目标

1. 保持 `opportunity_stage_changed` 对站内真实动作执行器的兼容触发。
2. 阶段未变化、规则阶段不匹配、管道不匹配时不执行动作。
3. 既有任务重复时只写跳过日志，不重复创建跟进任务。
4. 不接入任何外部通知、支付或生产部署能力。

## 建议当前领取步骤

### 3.1 商机阶段变化触发兼容回归

执行入口：

- 检查 `TenantAutomationExecutionServiceTest` 中商机阶段变化相关用例是否覆盖阶段未变化、阶段不匹配、管道不匹配和重复任务跳过。
- 必要时补充 `TenantOpportunityCommandServiceTest`，确认商机阶段保存入口仍会传入服务端可信的阶段事实并触发自动化执行器。
- 保持旧的 `create_follow_task` 兼容行为，不改变任务来源和重复保护口径。

验证命令：

```powershell
mvn -f pom.xml -pl backend/saas-admin-api "-Dtest=TenantAutomationExecutionServiceTest,TenantOpportunityCommandServiceTest" test
```

## 后续建议

- 完成 `3.1` 后推进 `3.2 新线索创建分配规则回归`。
- 涉及 Git 提交时提交信息必须使用中文。
