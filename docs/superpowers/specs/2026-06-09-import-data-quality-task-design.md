# 导入后数据质量任务设计

## 背景

P0.4 已经完成导入批次、详情、影响范围、回滚预览、受控回滚和可视化字段映射。当前正式导入结果会记录成功、跳过、失败和行级错误，但这些问题仍停留在结果 JSON 中，缺少可持续跟踪的处理状态，也无法从导入中心形成导入后的数据治理闭环。

## 目标

1. 将导入结果中的可识别问题转换为持久化数据质量任务。
2. 任务绑定当前租户、导入任务、对象类型、业务对象或 CSV 行号。
3. 覆盖重复、缺失字段、金额异常、缺少关联客户、未分配负责人五类问题。
4. 支持待处理、已解决、已忽略三种状态，并记录处理人和处理时间。
5. 在导入中心展示问题类型、影响对象、状态和站内跳转上下文。

## 非目标

1. 不自动修复、合并或删除业务数据。
2. 不接入外部 BI、工单、通知或审批系统。
3. 不暴露本地路径、存储键、凭据、令牌、堆栈或跨租户信息。
4. 不改变现有通用数据质量看板的统计口径。

## 数据模型

新增 `crm_import_quality_task`：

| 字段 | 含义 |
| --- | --- |
| `id` | 任务 ID |
| `tenant_id` | 租户 ID |
| `import_job_id` | 导入任务 ID |
| `task_key` | 当前导入任务内的幂等键 |
| `object_type` | 导入对象类型 |
| `object_id` | 已创建或已识别的业务对象 ID，可为空 |
| `line_number` | CSV 行号，可为空 |
| `issue_type` | `duplicate`、`missing_field`、`abnormal_amount`、`missing_relation`、`unassigned_owner` |
| `issue_label` | 前端展示标签 |
| `field_code` | 涉及字段编码，可为空 |
| `issue_summary` | 脱敏后的问题摘要 |
| `status` | `pending`、`resolved`、`ignored` |
| `route_path` | 站内路由或导入行上下文 |
| `created_by_user_id` | 创建任务的导入操作者 |
| `resolved_by_user_id` | 最近处理人 |
| `resolved_at` | 最近处理时间 |
| `created_at` | 创建时间 |
| `updated_at` | 更新时间 |

唯一索引使用 `(tenant_id, import_job_id, task_key)`，避免重复生成。列表索引覆盖导入任务和状态查询。

## 任务生成

正式导入结果落库后，由 `TenantImportExecutionService` 调用数据质量任务服务。任务服务重新按 `tenant_id + import_job_id` 读取已持久化结果，避免依赖前端再次提交原始内容。

问题来源包括根级和 `summary` 下的 `rowErrors`、`failedRecords`、`skippedRecords`，并兼容 `objectResults` 内的同类明细。服务按内容和字段编码分类：

- 重复：包含“重复”“已存在”或 `duplicate`。
- 缺失字段：包含“不能为空”“必填”“缺失”，但不属于客户关联或负责人问题。
- 金额异常：字段为 `amount`、`amountCent` 等金额字段，或原因明确包含金额异常。
- 缺少关联客户：客户编号、客户名称、客户 ID 无法解析或关联。
- 未分配负责人：负责人字段缺失、无效或未分配。

无法识别的问题继续保留在导入详情中，不强行生成错误分类任务。任务摘要经过字段级清理和长度限制，不保存原始文件路径、存储键、凭据或堆栈。

## 状态与权限

所有接口使用 `crm.import.manage` 权限，并从登录态获取租户和操作者：

- `POST /api/tenant/crm/import/jobs/{jobId}/quality-tasks/generate`
- `GET /api/tenant/crm/import/jobs/{jobId}/quality-tasks`
- `PATCH /api/tenant/crm/import/quality-tasks/{taskId}/status`

状态更新只允许 `pending`、`resolved`、`ignored`。更新为已解决或已忽略时记录处理人和时间；重新设为待处理时清空处理信息。服务层始终按租户过滤任务和导入任务。

## 前端交互

导入中心在任务详情下增加“数据质量任务”区域：

1. 正式导入完成后自动刷新任务列表。
2. 支持按状态和问题类型筛选。
3. 展示问题类型、影响对象或行号、脱敏摘要和状态。
4. 提供“标记解决”“忽略”“重新打开”操作。
5. 有业务对象路由时跳转对应站内页面；没有对象 ID 时回到当前导入任务和行号上下文。

## 验证

后端测试覆盖建表、任务分类、幂等、租户隔离、状态流转、敏感字段清理、执行链路和控制器权限。前端测试覆盖 API、任务列表、筛选、状态操作和站内跳转。最终运行后端全量、前端全量测试、前端构建和 `git diff --check`。
