# P1.3 配置中心业务化盘点

## 范围

本盘点覆盖租户侧配置中心在 P1.3 需要业务化的入口：阶段配置、字段显示、表单规则、编号规则、业务规则、配置历史和恢复默认。目标是让租户管理员通过业务表单完成常用配置，不直接面对数据库字段、任意 SQL、脚本或松散 JSON。

## 现有入口

| 配置类型 | 后端入口 | 服务 | 前端入口 | 当前状态 |
| --- | --- | --- | --- | --- |
| 配置元数据 | `/api/tenant/crm/business-config-metadata` | `TenantBusinessConfigMetadataService` | `TenantBusinessConfig.vue` 业务化配置总览 | 已输出分组、控件类型、影响范围、权限和安全边界。 |
| 阶段配置 | `/api/tenant/crm/stage-configs` | `TenantStageConfigService` | 阶段配置页签 | 已按阶段组和阶段类型白名单维护，默认阶段停用受依赖保护。 |
| 字段显示 | `/api/tenant/crm/field-configs/list-fields` | `TenantFieldConfigService` | 字段显示页签 | 已按对象字段白名单保存显隐和排序，不支持动态数据库字段。 |
| 表单规则 | `/api/tenant/crm/field-rules` | `TenantFieldRuleService` | 表单规则区块 | 已按对象字段白名单保存 required、readonly、visibility，关键字段不可隐藏或降级。 |
| 编号规则 | `/api/tenant/crm/numbering-rules` | `TenantNumberingRuleService` | 编号规则页签 | 已限制客户、合同、工单、拜访计划对象，校验前缀、日期片段和序列位数。 |
| 业务规则 | `/api/tenant/crm/business-rules` | `TenantBusinessRuleConfigService` | 业务规则页签 | 已维护公海、续约、客户沉睡、附件大小和经营目标周期等受控阈值。 |
| 配置历史 | `/api/tenant/crm/config-history` | `TenantConfigHistoryService` | 配置历史弹窗 | 已按租户、分类和配置键查询，敏感内容脱敏。 |
| 恢复默认 | `/api/tenant/crm/business-configs/restore-default` | `TenantConfigHistoryService` | 恢复默认按钮 | 已删除当前租户覆盖并写入历史与审计，不修改平台默认模板。 |

## 白名单与安全边界

- 阶段组白名单：商机阶段、客户生命周期、工单状态、合同状态。
- 阶段类型白名单：open、won、lost、closed。
- 字段显示白名单：客户、线索、商机、合同、工单的受控业务字段。
- 表单规则白名单：customer、lead、opportunity、contract、ticket 对象字段，规则类型限制为 required、readonly、visibility。
- 编号对象白名单：customer、contract、ticket、visit_plan。
- 业务规则白名单：公海回收、公海保留、公海领取、历史负责人保护、续约提醒、客户沉睡、附件大小、经营目标周期。
- 明确禁止：任意 SQL、低代码脚本、动态数据库字段、外部系统触达、任意配置键写入。

## 审计、历史和影响范围

- 配置中心控制器统一使用登录态租户，前端不提交租户编号作为边界。
- 查看元数据、配置和历史使用 `crm.config.view`。
- 保存阶段、字段、编号和业务规则使用 `crm.config.manage`。
- 恢复默认使用 `crm.config.restore`。
- 业务配置保存和恢复默认会写入结构化历史；配置历史服务会脱敏包含 password、secret、token、credential、密钥、密码的内容。
- 元数据和配置影响预览会说明“影响后续配置读取、规则计算或新建记录，不改写历史业务记录”。

## 改造结论

- P1.3.1：盘点已完成，配置键、JSON 输入和字段编码入口均已映射为业务化改造项。
- P1.3.2：已建立业务化元数据服务，前端可根据元数据展示分组、控件类型、影响范围和权限。
- P1.3.3：阶段配置已具备业务表单、启停、排序和影响范围展示。
- P1.3.4：字段显示与必填规则已具备白名单、显隐、排序、必填、只读和关键字段保护。
- P1.3.5：编号规则和业务规则已具备受控对象、数值范围、枚举范围和业务阈值维护。
- P1.3.6：配置历史和恢复默认已具备租户边界、操作者、变更摘要、影响范围和恢复入口。
- P1.3.7：后端已明确禁止任意 SQL、动态数据库字段和低代码脚本，接口权限和服务白名单形成双层校验。
