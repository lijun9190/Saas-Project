# 当前任务执行单

## 状态

- 来源：`outline.md`、`procedure.md`、`docs/superpowers/specs/2026-06-09-tenant-crm-activity-model-design.md`
- 当前阶段：P0.2 统一活动与日程中枢。
- 执行规则：本文件仅保留下一轮待领取任务，已完成记录统一维护在 `procedure.md`。
- 下一步待领取：P0.2.4 打通客户、线索、商机和跟进任务活动归集。
- 当前目标：将客户沟通、线索跟进、商机动作、跟进任务和拜访相关写入同步到 `crm_activity` 与 `crm_activity_relation`，让对象时间线和后续今日行动入口可以读取统一活动数据。
- 暂缓范围：前端今日行动队列、站内日历视图、活动模板、重复任务、历史数据全量回填、真实电话、真实邮件、真实短信、外部日历、外部 OA、外部 BI、外部工单和生产部署。
- 明确忽略：不得修改 `application.yml` 中默认激活 `dev` 的配置。

## 后续待领取步骤

范围：

- 新增或复用统一活动同步服务，按 `source_event_key` 保证同一业务动作重复调用不会生成重复活动。
- 客户沟通写入后同步 `communication` 活动，并关联客户对象。
- 线索跟进写入后同步 `lead_follow` 活动，并关联线索对象；如已有逻辑生成跟进任务，应继续同步任务活动。
- 跟进任务创建、完成、延期、关闭和重开后同步 `follow_task` 活动状态、截止时间和发生时间。
- 商机阶段变化或下一次跟进更新后同步 `opportunity_action` 或 `follow_task` 活动，并关联商机与客户对象。
- 拜访计划、签到或结果已有写入入口时，同步 `visit_plan`、`visit_checkin` 或 `visit_result` 活动，并关联客户或拜访对象。
- 同步写入必须使用登录态租户、已校验对象负责人和服务端操作者，不接受前端提交 `tenantId` 扩大范围。
- 增加后端服务测试，覆盖客户、线索、商机、跟进任务和拜访同步的幂等键、租户隔离、对象关联和状态映射。
- 本步骤完成后，只在 `procedure.md` 勾选 P0.2.4 并保留一行高信号摘要；再将 `plan.md` 更新为 P0.2.5。

验证：

- 后端活动同步窄范围测试：按新增测试类运行 Maven `-Dtest=...`。
- 后端相关命令服务回归：覆盖客户沟通、线索跟进、商机命令、跟进任务命令和拜访服务相关测试。
- 后端模块测试：`mvn -f pom.xml -pl backend/saas-admin-api test`
- `git diff --check`
- 确认未修改 `backend/saas-admin-api/src/main/resources/application.yml` 中默认激活 `dev` 的配置。
