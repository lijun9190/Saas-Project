# 当前任务执行单

## 状态

- 来源：`procedure.md`
- 当前阶段：自动化真实动作执行器。
- 本轮目标：领取 `4.3 后端相关测试与前端构建收口`。
- 暂缓范围：真实支付、邮件、电话、短信、日历、企微、钉钉、飞书、原生 App、生产部署。

## 本轮目标

1. 跑自动化执行器相关后端窄测。
2. 跑后端全量测试。
3. 跑前端构建，确认自动化页面未被接口变更破坏。
4. 完成后将 `procedure.md` 和 `plan.md` 更新为下一轮待领取步骤或全部完成状态。

## 建议当前领取步骤

### 4.3 后端相关测试与前端构建收口

执行入口：

- 先运行自动化执行器、自动化服务和条件服务相关后端窄测。
- 再运行后端全量测试，若失败需区分本轮改动与既有环境或配置问题。
- 最后运行前端构建。

验证命令：

```powershell
mvn -f pom.xml -pl backend/saas-admin-api "-Dtest=TenantAutomationExecutionServiceTest,TenantAutomationServiceTest,TenantAutomationConditionServiceTest" test
mvn -f pom.xml -pl backend/saas-admin-api test
cd web-admin && npm run build
```

## 后续建议

- 完成 `4.3` 后按 `procedure.md` 判断是否进入全部完成状态。
- 涉及 Git 提交时提交信息必须使用中文。
