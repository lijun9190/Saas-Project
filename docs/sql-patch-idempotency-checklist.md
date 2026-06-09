# SQL Patch 幂等性清单

> 本清单对应 `review.md` 第 14 条和 `procedure.md` 6.1、6.2。扫描对象为 `backend/saas-admin-api/src/main/resources/db/` 下的补丁脚本：`*patch*.sql`、`m1_*.sql`、`m2_*.sql`。6.1 仅做静态扫描；6.2 已对首批高风险脚本补齐幂等保护，并在本地开发库完成重复执行验证。

## 扫描口径

- 高风险：重复执行会触发重复列、重复索引、重复建表或缺失对象错误的直接 DDL。
- 已具备保护：使用 `CREATE TABLE IF NOT EXISTS`、`information_schema` 检查或 `add_column_if_missing` 过程保护的脚本。
- 需复核：重复执行通常不会直接报重复对象，但缺少表、列、过程存在性保护，或存在过程清理细节。
- `schema.sql`、`data.sql` 是基线和种子脚本，不纳入 patch 幂等性分类。

## 当前 patch 执行器策略

- 当前历史 patch 脚本以 MySQL CLI 为受支持执行器，允许使用 `DELIMITER`、临时存储过程、`PREPARE`、`EXECUTE` 和动态 SQL。
- `DELIMITER` 是 MySQL CLI 客户端指令，不是服务端 SQL 语句；Spring JDBC、Flyway 和 Liquibase 不能按当前文本直接稳定执行这些脚本。
- 若后续切换到 Spring JDBC、Flyway 或 Liquibase，含 `DELIMITER`、存储过程和动态 SQL 的 patch 必须先重写或拆分，再纳入版本化迁移。
- 自动化 runner 接入前不得假定本清单中的 CLI 风格脚本可被任意 SQL runner 原样消费；CI 如需演练，应显式使用 MySQL CLI 或等价兼容执行器。

## 6.2 已覆盖的整改前高风险清单

这些脚本在 6.1 扫描时存在直接 `ALTER TABLE ADD COLUMN`、`ADD INDEX`、`DROP INDEX`、未带 `IF NOT EXISTS` 的 `CREATE TABLE`。6.2 已将其改为过程化存在性检查或 `CREATE TABLE IF NOT EXISTS`。

| 脚本 | 起始行 | 风险类型 | 建议 |
| --- | ---: | --- | --- |
| `audit_log_structured_schema_patch.sql` | 2 | `ALTER TABLE ADD COLUMN`、`ADD INDEX` | 按列和索引分别补 `information_schema` 检查 |
| `commercial_plan_entitlement_schema_patch.sql` | 2 | `ALTER TABLE ADD COLUMN`、`ADD INDEX` | 拆分为列存在性检查和索引存在性检查 |
| `commercial_subscription_schema_patch.sql` | 2 | `ALTER TABLE ADD COLUMN` | 补列存在性检查 |
| `crm_advanced_report_relationship_schema_patch.sql` | 3, 80 | `ALTER TABLE ADD COLUMN`、`ADD INDEX` | 拆分两段客户表变更并补检查 |
| `crm_automation_execution_log_action_schema_patch.sql` | 1 | `ALTER TABLE ADD COLUMN`、`ADD INDEX` | 补动作字段和组合索引检查 |
| `crm_automation_rule_structured_schema_patch.sql` | 1 | `ALTER TABLE ADD COLUMN`、`ADD INDEX` | 补规则结构字段和启用索引检查 |
| `crm_contact_decision_chain_schema_patch.sql` | 1 | `ALTER TABLE ADD COLUMN` | 补联系人决策链字段检查 |
| `crm_contract_import_profile_schema_patch.sql` | 1 | `ALTER TABLE ADD COLUMN` | 补合同导入字段检查 |
| `crm_customer_note_soft_delete_schema_patch.sql` | 2 | `ALTER TABLE ADD COLUMN`、`DROP INDEX`、`ADD INDEX` | 先检查旧索引是否存在，再检查新字段和新索引 |
| `crm_customer_owner_transfer_reason_schema_patch.sql` | 2 | `ALTER TABLE ADD COLUMN` | 补转移原因字段检查 |
| `crm_customer_profile_schema_patch.sql` | 1 | `ALTER TABLE ADD COLUMN`、`ADD INDEX` | 补客户画像字段和生命周期索引检查 |
| `crm_extended_governance_schema_patch.sql` | 76 | `ALTER TABLE ADD COLUMN`、`ADD INDEX` | 文件已含列检查过程，但 `tenant_department` 段仍需幂等化 |
| `crm_lead_attribution_schema_patch.sql` | 1 | `ALTER TABLE ADD COLUMN` | 补线索归因字段检查 |
| `crm_lead_import_profile_schema_patch.sql` | 1 | `ALTER TABLE ADD COLUMN` | 补线索导入字段检查 |
| `crm_opportunity_import_profile_schema_patch.sql` | 1 | `ALTER TABLE ADD COLUMN` | 补商机导入字段检查 |
| `crm_renewal_opportunity_source_schema_patch.sql` | 1 | `ALTER TABLE ADD COLUMN`、`ADD INDEX` | 补续约来源字段和来源合同索引检查 |
| `crm_template_report_schema_patch.sql` | 1 | `ALTER TABLE ADD COLUMN`、`ADD INDEX` | 补视图偏好字段和共享索引检查 |
| `crm_tenant_lead_form_schema_patch.sql` | 1 | `CREATE TABLE` 未带 `IF NOT EXISTS` | 改为 `CREATE TABLE IF NOT EXISTS` |
| `crm_tenant_numbering_rule_schema_patch.sql` | 16, 23, 27, 34, 38, 45 | `ALTER TABLE ADD COLUMN`、`ADD UNIQUE KEY` | 按客户、工单、拜访三组拆分列和唯一索引检查 |
| `platform_ops_event_status_schema_patch.sql` | 2 | `ALTER TABLE ADD COLUMN` | 补平台事件处理字段检查 |
| `rbac_role_data_scope_schema_patch.sql` | 1 | `ALTER TABLE ADD COLUMN` | 补角色数据范围字段检查 |
| `report_view_field_config_schema_patch.sql` | 1 | `ALTER TABLE ADD COLUMN` | 补报表视图字段偏好检查 |
| `tenant_department_schema_patch.sql` | 12 | `ALTER TABLE ADD COLUMN`、`ADD INDEX` | 补成员部门字段和部门索引检查 |
| `user_session_version_schema_patch.sql` | 2 | `ALTER TABLE ADD COLUMN`、`ADD INDEX` | 补会话版本字段和会话索引检查 |

## 需复核但不作为首批高风险

| 脚本 | 起始行 | 说明 | 建议 |
| --- | ---: | --- | --- |
| `crm_pool_owner_nullable_schema_patch.sql` | 1, 4 | 直接 `MODIFY COLUMN`，重复执行通常不触发重复对象，但缺少表和列存在性检查 | 6.2 后补稳定检查或纳入迁移工具管理 |
| `crm_opportunity_owner_stage_index_schema_patch.sql` | 6, 28, 31, 42 | 使用过程和 `information_schema.statistics` 判断索引状态，主体逻辑有保护；`DROP PROCEDURE` 未带 `IF EXISTS` | 改为 `DROP PROCEDURE IF EXISTS`，并保留索引重建条件 |
| `crm_handover_review_schema_patch.sql` | 6, 54 | 字段新增通过 `add_column_if_missing` 保护；末尾 `DROP PROCEDURE` 未带 `IF EXISTS` | 改为 `DROP PROCEDURE IF EXISTS` |

## 已具备幂等保护的脚本

以下脚本主要使用 `CREATE TABLE IF NOT EXISTS`，或使用 `add_column_if_missing` 过程检查列存在性，重复执行风险相对低：

- `business_goal_schema_patch.sql`
- `commercial_followup_schema_patch.sql`
- `commercial_limit_exemption_schema_patch.sql`
- `crm_approval_schema_patch.sql`
- `crm_attachment_schema_patch.sql`
- `crm_customer_attachment_schema_patch.sql`
- `crm_customer_business_record_schema_patch.sql`
- `crm_customer_communication_schema_patch.sql`
- `crm_customer_lifecycle_history_schema_patch.sql`
- `crm_customer_success_layout_rule_schema_patch.sql`
- `crm_handover_batch_schema_patch.sql`
- `crm_import_governance_schema_patch.sql`
- `crm_product_quote_contract_schema_patch.sql`
- `crm_renewal_risk_handle_record_schema_patch.sql`
- `crm_sales_process_schema_patch.sql`
- `crm_tenant_business_config_schema_patch.sql`
- `crm_tenant_initialization_history_schema_patch.sql`
- `internal_bill_schema_patch.sql`
- `m1_sales_workbench_schema_patch.sql`
- `m2_security_state_schema_patch.sql`
- `platform_ops_event_schema_patch.sql`
- `platform_pilot_feedback_issue_schema_patch.sql`
- `platform_pilot_regression_checklist_schema_patch.sql`
- `platform_pilot_release_gate_schema_patch.sql`
- `platform_pilot_release_readiness_snapshot_schema_patch.sql`
- `platform_pilot_release_version_schema_patch.sql`
- `platform_pilot_tenant_acceptance_schema_patch.sql`
- `platform_tenant_delivery_status_schema_patch.sql`
- `platform_tenant_ops_note_schema_patch.sql`
- `tenant_notification_schema_patch.sql`

## 6.2 优先幂等化

6.2 已处理“整改前高风险清单”中的脚本，落地方式如下：

- 已在高风险脚本内新增 `add_column_if_missing`、`add_index_if_missing`、`drop_index_if_exists` 或等价 `information_schema` 检查。
- 已将 `crm_tenant_lead_form_schema_patch.sql` 改为 `CREATE TABLE IF NOT EXISTS`。
- 已对旧索引替换和唯一索引新增做存在性检查，避免重复执行触发重复索引错误。
- 已确认 `schema.sql` 覆盖最终结构，`DatabaseSchemaTest` 通过。
- 已在本地开发库对 24 个脚本连续执行两轮，均未因重复列、重复索引或重复建表失败；只读结构校验结果为缺失字段、缺失索引、缺失表均为 0。

## 迁移工具规划

以下内容不在 6.2 中大规模切换，建议作为后续迁移工具规划：

- 引入 Flyway 或 Liquibase 版本表，统一记录已执行版本和校验和。
- 梳理历史补丁的执行顺序、依赖关系和失败重试策略。
- 将基线脚本、种子脚本、只读验收脚本与增量迁移脚本分目录管理。
- 对需要重建索引或修改列属性的脚本增加回滚说明和演练记录。
