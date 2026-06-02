# 当前任务执行单

## 状态

- 来源：`procedure.md`
- 当前阶段：客户成功与续约经营闭环。
- 本轮目标：领取 `4.3 风险登记和手工验收脚本更新`。
- 暂缓范围：真实支付、邮件、电话、短信、日历、企微、钉钉、飞书、外部 BI、外部客户成功平台、生产部署。

## 本轮目标

1. 风险登记新增健康分误判、续约重复提醒、越权查看客户风险、风险金额口径不一致和自动化重复创建待办风险。
2. 手工验收脚本覆盖健康度、续约预警、客户成功工作台、交接清单和经营指标。
3. 明确本轮不承诺外部沟通集成、外部 BI、真实支付或生产部署。

## 建议当前领取步骤

### 4.3 风险登记和手工验收脚本更新

执行入口：

- 更新 `docs/real-crm-risk-register.md`。
- 更新 `docs/real-crm-manual-acceptance-script.md`。
- 不把未执行的外部集成、真实支付或生产部署写成已完成。

验证命令：

```powershell
node web-admin/tests/realCrmRiskRegister.test.js
node web-admin/tests/realCrmManualAcceptanceScript.test.js
```

## 后续建议

- 完成 `4.3` 后推进 `4.4 后端全量测试和前端构建收口`。
- 涉及 Git 提交时提交信息必须使用中文。
