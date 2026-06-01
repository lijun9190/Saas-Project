# 当前任务执行单

## 状态

- 来源：`procedure.md`
- 当前阶段：移动外勤与拜访管理继续推进。
- 本轮目标：在已完成拜访计划和签到基础上，补齐拜访结果、客户反馈、下一步动作和后续跟进。
- 暂缓范围：真实支付、邮件、电话、短信、日历、企微、钉钉、飞书、原生 App、生产部署。

## 八大目标

1. 审批流与关键业务管控。
2. 售后服务与客户成功。
3. 开放 API 与内部集成底座。
4. 高级报表与自定义分析。
5. 对象配置、页面布局与业务模板。
6. 客户关系网络与集团客户。
7. 移动外勤与拜访管理。
8. 准商业稳定性与验收收口。

## 建议当前领取步骤

### 7.3 `[ ]` 拜访结果和下一步动作

**目标**
- 拜访完成时填写结果、客户反馈、下一步动作和下次跟进时间。
- 可自动创建跟进任务或商机。
- 拜访结果进入客户 360 和成员过程统计。

**建议改动**
- 新增拜访结果模型、服务和接口，绑定拜访计划、客户、负责人和结果字段。
- 拜访完成后可选生成客户跟进任务，避免移动端结果只停留在拜访记录。
- 客户详情和工作台补充拜访结果摘要，保持租户和负责人可见范围。

**建议验证**

```powershell
mvn -f pom.xml -pl backend/saas-admin-api "-Dtest=TenantVisitResultServiceTest,TenantFollowTaskCommandServiceTest,TenantBossDashboardQueryServiceTest,TenantCustomerQueryServiceTest,DatabaseSchemaTest" test
node web-admin/tests/tenantVisitManagement.test.js
cd web-admin; npm run build
```

## 后续建议

- 完成 `7.3` 后，继续推进 `7.4` 附近客户和路线清单。
- 每完成一个步骤后更新 `procedure.md` 对应勾选状态和一行完成摘要。
- 涉及 Git 提交时提交信息必须使用中文。
