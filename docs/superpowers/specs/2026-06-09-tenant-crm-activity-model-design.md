# 租户 CRM 统一活动对象模型设计

## 背景

P0.2 要把站内电话记录、会议记录、跟进任务、拜访计划、客户沟通和商机动作归集到统一活动与日程中枢。当前系统已经有多张可复用的业务表，但活动语义分散：

- `crm_customer_communication`：客户沟通记录，包含 `communication_type`、`actor_user_id`、`communicated_at`。
- `crm_lead_follow_record`：线索跟进记录，包含 `follow_type`、`actor_user_id`、`followed_at`。
- `crm_follow_task`：跟进待办，包含 `source_type`、`source_id`、`owner_user_id`、`due_at`、`status`、`completed_at`。
- `crm_visit_plan`：拜访计划，包含 `owner_user_id`、`planned_at`、`visit_status`。
- `crm_visit_checkin` 和 `crm_visit_result`：拜访签到、拜访结果和后续跟进建议。
- `crm_customer_success_visit`：客户成功回访，包含 `target_type`、`target_id`、`visitor_user_id`、`visited_at`。
- `crm_opportunity` 和 `crm_opportunity_stage_history`：商机下一次跟进时间和阶段变化。
- 客户时间线目前由 `TenantCustomerQueryService` 查询时拼装，销售工作台主要读取跟进任务和商机。

统一活动模型需要先解决“同一入口查询今日、逾期、本周、对象时间线”的读模型问题，再逐步承接写入同步。它不接入真实电话、真实邮件、真实短信或外部日历，只沉淀站内 CRM 数据。

## 目标

1. 定义统一活动主表和关联对象表达，覆盖已发生事实和未来待办两类活动。
2. 统一活动类型、负责人、操作者、发生时间、截止时间、状态和优先级字段。
3. 明确客户、线索、商机、合同、工单、拜访计划等对象的关联方式。
4. 明确租户隔离、角色数据范围、对象共享和审计边界。
5. 为 P0.2.2 提供可执行的建表、索引和幂等补丁脚本建议。

## 非目标

1. 本步骤不新增数据库表，不修改 `schema.sql`。
2. 本步骤不改前端页面，不替换现有客户时间线或销售工作台接口。
3. 本步骤不接真实电话、邮件、短信、IM、外部日历、外部 OA 或外部工单。
4. 本步骤不删除现有客户沟通、线索跟进、任务、拜访和客成回访表。
5. 本步骤不实现活动模板、重复任务和日历视图，这些留给 P0.2.5 和 P0.2.6。

## 方案选择

### 方案 A：查询时 union 现有表

直接在服务层把客户沟通、线索跟进、跟进任务、拜访和商机历史 union 成活动列表。实现成本低，但每个查询入口都要重复权限、状态、排序和去重逻辑，也难以支撑后续日历、模板、重复任务和活动筛选。

### 方案 B：新增统一活动主表并由现有写入服务同步

新增 `crm_activity` 和 `crm_activity_relation`。现有表继续保存各自业务事实，新增和状态变化后同步一条统一活动记录。查询、日历和今日行动优先读取统一活动表。该方案兼容现有业务表，索引和权限口径集中，适合 P0 渐进落地。

### 方案 C：用统一活动表替换现有业务表

长期模型更简洁，但会一次性影响客户沟通、线索跟进、任务、拜访、客成和客户时间线，回归范围过大，不适合当前 P0 节奏。

本轮推荐方案 B。

## 活动主表

建议 P0.2.2 新增 `crm_activity`：

| 字段 | 含义 |
| --- | --- |
| `id` | 活动 ID |
| `tenant_id` | 租户 ID，所有读写必须绑定登录态租户 |
| `activity_type` | 活动类型：`communication`、`lead_follow`、`follow_task`、`visit_plan`、`visit_checkin`、`visit_result`、`customer_success_visit`、`opportunity_action`、`manual_note` |
| `channel` | 沟通渠道：`phone`、`email`、`meeting`、`im`、`wechat`、`offline`、`other`，非沟通类可为空 |
| `title` | 列表标题，例如“客户沟通：电话”“跟进线索”“拜访计划” |
| `content` | 活动正文或任务说明 |
| `next_action` | 下一步动作，来自拜访结果、客成回访或手动活动 |
| `primary_object_type` | 主对象类型：`customer`、`lead`、`opportunity`、`contract`、`ticket`、`visit_plan`、`manual` |
| `primary_object_id` | 主对象 ID |
| `customer_id` | 冗余客户 ID，用于客户 360 和客户时间线快速查询 |
| `lead_id` | 冗余线索 ID，用于线索时间线和转化追溯 |
| `opportunity_id` | 冗余商机 ID，用于商机时间线和销售预测入口 |
| `owner_user_id` | 活动负责人，用于今日行动、逾期、本周和数据范围过滤 |
| `actor_user_id` | 实际记录人或操作者 |
| `occurred_at` | 已发生活动时间，例如沟通时间、签到时间、阶段变更时间 |
| `due_at` | 待办或计划截止时间，例如跟进任务截止时间、拜访计划时间 |
| `activity_status` | 统一状态：`pending`、`completed`、`closed`、`cancelled` |
| `priority` | 优先级：`normal`、`medium`、`high`、`urgent` |
| `source_object_type` | 来源表语义，例如 `customer_communication`、`lead_follow_record`、`follow_task`、`visit_plan`、`visit_result` |
| `source_object_id` | 来源业务表 ID |
| `source_event_key` | 来源事件幂等键，用于同一业务动作重复同步保护 |
| `created_by_user_id` | 创建人 |
| `updated_by_user_id` | 最近更新人 |
| `created_at` | 创建时间 |
| `updated_at` | 更新时间 |

`occurred_at` 表示事实已经发生，`due_at` 表示未来要处理。统一排序可在服务层使用 `coalesce(occurred_at, due_at, created_at)`，避免为了兼容 MySQL 版本在表内生成计算列。

## 关联对象表

建议 P0.2.2 新增 `crm_activity_relation`，用于支持一个活动关联多个对象：

| 字段 | 含义 |
| --- | --- |
| `id` | 关联 ID |
| `tenant_id` | 租户 ID |
| `activity_id` | 活动 ID |
| `object_type` | 对象类型：`customer`、`lead`、`opportunity`、`contract`、`ticket`、`visit_plan`、`contact` |
| `object_id` | 对象 ID |
| `relation_role` | 关系角色：`primary`、`customer`、`source`、`context` |
| `created_at` | 创建时间 |

主表保留常用冗余列用于高频筛选，关联表用于对象时间线和后续扩展。示例：一条客成回访活动的主对象可为 `contract`，同时关联 `customer`；一条拜访结果活动主对象为 `visit_plan`，同时关联 `customer`，并可通过后续跟进任务关联 `follow_task` 来源。

## 状态映射

| 来源 | 活动类型 | 状态 | 时间映射 | 负责人映射 |
| --- | --- | --- | --- | --- |
| 客户沟通 | `communication` | `completed` | `occurred_at = communicated_at` | 客户负责人优先，缺失时用 `actor_user_id` |
| 线索跟进记录 | `lead_follow` | `completed` | `occurred_at = followed_at` | 线索负责人优先，缺失时用 `actor_user_id` |
| 跟进任务 | `follow_task` | `pending/completed/closed` | `due_at = due_at`，完成后 `occurred_at = completed_at` | `owner_user_id` |
| 拜访计划 | `visit_plan` | `pending/completed/cancelled` | `due_at = planned_at` | `owner_user_id` |
| 拜访签到 | `visit_checkin` | `completed` | `occurred_at = checked_in_at` | 拜访计划负责人优先，缺失时用 `actor_user_id` |
| 拜访结果 | `visit_result` | `completed` | `occurred_at = created_at`，后续动作可带 `due_at = next_follow_at` | `owner_user_id` |
| 客成回访 | `customer_success_visit` | `completed` | `occurred_at = visited_at` | `visitor_user_id` |
| 商机阶段变化 | `opportunity_action` | `completed` | `occurred_at = changed_at` | 商机负责人 |
| 商机下一次跟进 | `follow_task` | `pending` | `due_at = next_follow_at` | 商机负责人 |

拜访计划的 `checked_in` 可映射为 `pending`，直到拜访结果完成后再同步为 `completed`。这避免“已签到但未沉淀结果”的计划从今日行动中过早消失。

## 数据范围

1. 所有活动读写先绑定 `tenant_id`，不接受前端提交 `tenantId`。
2. 今日、逾期、本周和负责人筛选默认使用 `CrmDataScopeResolver.readableOwnerUserIds` 收敛 `owner_user_id`。
3. 客户、线索、商机等对象时间线必须先复用对应对象的读取守卫，再查询该对象关联活动。
4. 客户协作人可见范围沿用 `ObjectSharing` 机制：客户详情能读到的协作客户，其活动时间线也可读；但团队级活动列表仍按负责人范围收敛。
5. 普通成员创建活动时负责人默认当前用户；若活动来自客户、线索或商机，负责人必须继承已校验对象或已校验任务，不接受前端任意指定。
6. 部门主管和租户管理员不通过前端筛选扩大权限，服务端始终按角色数据范围计算可见负责人集合。

## 写入同步

P0.2.3 建议新增 `TenantActivitySyncService`，由现有写入服务调用：

1. 客户沟通创建后，同步 `communication` 活动。
2. 线索跟进记录创建后，同步 `lead_follow` 活动；如果生成下次跟进任务，再同步或更新对应 `follow_task` 活动。
3. 跟进任务创建、完成、延期、关闭、重开后，同步 `follow_task` 活动状态和时间。
4. 拜访计划创建后，同步 `visit_plan` 活动；签到后新增 `visit_checkin` 活动；结果提交后新增 `visit_result` 活动并更新计划活动状态。
5. 客成回访创建后，同步 `customer_success_visit` 活动。
6. 商机阶段变更和 `nextFollowAt` 自动任务同步后，分别同步 `opportunity_action` 和 `follow_task` 活动。

同步必须使用 `source_event_key` 做幂等保护。建议格式为：

- `customer_communication:{id}`
- `lead_follow_record:{id}`
- `follow_task:{id}`
- `visit_plan:{id}:plan`
- `visit_checkin:{id}`
- `visit_result:{id}`
- `customer_success_visit:{id}`
- `opportunity_stage_history:{id}`

## 查询服务

P0.2.3 建议新增 `TenantActivityService`：

1. `tenantActivities(tenantId, currentUserId, roleCode, filters)`：支持 `today`、`overdue`、`week`、`pending`、`completed`、`ownerUserId`、`objectType`、`objectId`、`activityType`。
2. `tenantObjectActivities(tenantId, currentUserId, roleCode, objectType, objectId)`：先校验对象可读，再按 `crm_activity_relation` 查询对象时间线。
3. `createManualActivity(...)`：为后续 P0.2.6 模板和重复任务预留，但本轮只定义模型。

今日行动条件建议为 `activity_status = pending` 且 `due_at < 明日零点`。逾期条件建议为 `activity_status = pending` 且 `due_at < 今日零点`。本周条件建议使用当前自然周或未来七天，P0.2.5 页面实现时再固定展示口径。

## P0.2.2 建表建议

`schema.sql` 中新增主表索引：

- `uk_tenant_activity_source_event (tenant_id, source_event_key)`：同步幂等保护。
- `idx_tenant_owner_status_due (tenant_id, owner_user_id, activity_status, due_at)`：今日、逾期、负责人筛选。
- `idx_tenant_owner_occurred (tenant_id, owner_user_id, occurred_at)`：已完成活动列表。
- `idx_tenant_primary_object (tenant_id, primary_object_type, primary_object_id)`：主对象查询。
- `idx_tenant_customer_time (tenant_id, customer_id, occurred_at, due_at)`：客户 360 时间线。
- `idx_tenant_lead_time (tenant_id, lead_id, occurred_at, due_at)`：线索时间线。
- `idx_tenant_opportunity_time (tenant_id, opportunity_id, occurred_at, due_at)`：商机时间线。

`crm_activity_relation` 建议索引：

- `idx_tenant_activity_relation (tenant_id, activity_id)`：活动详情读取关联对象。
- `idx_tenant_object_activity (tenant_id, object_type, object_id, activity_id)`：对象时间线。
- `uk_tenant_activity_object_role (tenant_id, activity_id, object_type, object_id, relation_role)`：避免重复关联。

补丁脚本建议新增 `backend/saas-admin-api/src/main/resources/db/patches/20260609_crm_activity_tables.sql`，使用 `CREATE TABLE IF NOT EXISTS` 和受控索引定义；同时同步更新 `schema.sql`，并补充 `DatabaseSchemaTest` 覆盖主表、关联表和关键索引。

## 迁移策略

1. P0.2.2 只建表和索引，不迁移历史数据。
2. P0.2.3 新写入开始同步活动表，并提供活动查询服务。
3. P0.2.4 将客户、线索、商机、跟进任务和拜访的新增写入接入同步，并可按需补一段受控历史回填。
4. P0.2.5 今日行动队列和日历视图读取 `crm_activity`，不再直接拼接多个业务表。
5. 旧客户时间线在 P0.2.4 之后逐步切换为 `tenantObjectActivities`，切换前保留原查询逻辑作为回退路径。

## 验证设计

1. P0.2.2：运行 `DatabaseSchemaTest`，验证两张表和关键索引存在；确认 `application.yml` 无差异。
2. P0.2.3：补 `TenantActivityServiceTest`，覆盖普通成员、部门主管、租户管理员的今日、逾期、本周和对象时间线可见范围。
3. P0.2.4：补写入同步测试，覆盖客户沟通、线索跟进、跟进任务、拜访计划、拜访签到、拜访结果、客成回访和商机阶段变化。
4. P0.2.5：补前端行为测试，确认日历和今日行动队列只消费站内活动接口，不出现真实电话、邮件、短信或外部日历承诺。

## 风险与约束

1. 活动表是读模型和日程中枢，不替代业务事实表；旧表仍是各业务域的权威来源。
2. `source_event_key` 必须稳定，否则重复同步会污染今日行动和客户时间线。
3. 对象时间线不能只按 `customer_id` 粗过滤，仍要先做对象读取守卫，避免协作对象和负责人范围串数。
4. 已发生事实默认 `completed`，未来计划默认 `pending`；状态映射必须统一，否则今日行动和逾期统计会失真。
5. 活动正文、附件元数据和审计明细不得输出密码、Token、证书、连接串、本地绝对路径或 `storageKey`。
