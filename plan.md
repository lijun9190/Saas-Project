# 当前任务执行单

## 状态

- 来源：`outline.md`、`procedure.md`、`docs/superpowers/specs/2026-06-09-tenant-crm-activity-model-design.md`
- 当前阶段：P0.2 统一活动与日程中枢。
- 执行规则：本文件仅保留下一轮待领取任务，已完成记录统一维护在 `procedure.md`。
- 下一步待领取：P0.2.2 新增活动表和补丁脚本。
- 当前目标：按 P0.2.1 设计落地 `crm_activity` 与 `crm_activity_relation` 表结构、索引、幂等补丁脚本和必要的 Java 模型/Mapper，为后续活动查询与写入服务提供可编译的数据访问层。
- 暂缓范围：活动查询服务、活动写入同步、今日行动队列、站内日历、活动模板、重复任务、真实电话、真实邮件、真实短信、外部日历、外部 OA、外部 BI、外部工单和生产部署。
- 明确忽略：不得修改 `application.yml` 中默认激活 `dev` 的配置。

## 后续待领取步骤

范围：

- 在 `schema.sql` 中新增 `crm_activity` 和 `crm_activity_relation`，字段、状态、来源幂等键和索引按 P0.2.1 设计落地。
- 新增受控幂等补丁脚本，使用 `CREATE TABLE IF NOT EXISTS` 和稳定索引定义，避免重复执行失败。
- 新增活动主表和关联表 Java 模型、Mapper 接口，类和方法注释使用中文。
- 增强数据库结构测试，覆盖两张表和关键索引。
- 本步骤完成后，只在 `procedure.md` 勾选 P0.2.2 并保留一行高信号摘要；再将 `plan.md` 更新为 P0.2.3。

验证：

- SQL 结构测试：`mvn -f pom.xml -pl backend/saas-admin-api "-Dtest=DatabaseSchemaTest" test`
- 后端编译/窄范围测试：`mvn -f pom.xml -pl backend/saas-admin-api test`
- `git diff --check`
- 确认未修改 `backend/saas-admin-api/src/main/resources/application.yml` 中默认激活 `dev` 的配置。
