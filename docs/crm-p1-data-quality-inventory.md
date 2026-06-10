# P1.5 数据质量工作台盘点

## 现有能力

- 导入治理：导入中心已支持预检、正式导入、批次详情、错误报告、重试、回滚预览、受控回滚和导入后质量任务。
- 导入质量任务：`TenantImportQualityTaskService` 已能从正式导入结果生成重复、缺失字段、金额异常、缺少关联客户和未分配负责人任务，并做摘要脱敏和幂等保护。
- 数据质量仪表盘：`TenantDataQualityService` 已能统计重复线索、重复客户、缺联系人客户、长期未跟进、无负责人对象和无下次跟进商机。
- 重复检测：现有重复检测只输出候选、原因、建议和影响范围，不自动删除或合并。
- 前端入口：报表中心已有数据质量指标卡片，导入中心已有导入质量任务处理区。

## P1.5 缺口与本轮改造

- 统一治理任务模型：新增 `crm_data_quality_task`，承载规则编码、影响对象、建议动作、处理状态、处理记录、来源批次和租户索引。
- 扫描生成服务：新增数据质量扫描服务，按重复线索、缺联系人、异常金额、缺少关联客户、长期无活动生成任务，并通过任务键避免重复生成。
- 独立工作台：新增租户侧数据质量工作台，集中展示治理项、影响范围、建议动作、处理记录和对象跳转入口。
- 受控治理动作：支持标记已处理、忽略、分配负责人和安全合并预览；不自动删除、不自动合并、不覆盖业务对象字段。
- 导入联动：导入质量任务可同步进入统一数据质量工作台，保留导入任务、行号和脱敏问题摘要。
- 权限和安全：普通成员按负责人范围收敛；任务处理写审计；错误摘要脱敏本地路径、存储键和敏感键值。

## 验证入口

- 后端窄测：`TenantDataQualityTaskServiceTest`、`TenantDataQualityScanServiceTest`、`TenantImportQualityTaskServiceTest`、`TenantDataQualityServiceTest`。
- 前端行为测试：`tenantDataQuality.test.js`、`tenantImportCenter.test.js`、`tenantImportGovernance.test.js`。
- 数据库结构：`schema.sql` 和 `crm_data_quality_task_schema_patch.sql` 已同步统一治理任务表。
