# CRM 文件资料与本地存储闭环执行步骤

> 本文件覆盖上一轮自动化真实动作执行器目标，用于推进 CRM 文件资料、业务凭证和本地存储能力。本轮先使用本地存储 provider，不接入 MinIO、阿里云 OSS、S3 或其他外部对象存储；代码设计保留 provider 抽象，后续可迁移到 OSS/MinIO。

## 执行原则

- 每个步骤都必须产出可运行、可测试、可回退的增量能力。
- 后端能力必须优先补服务层测试，先看到失败测试，再实现生产代码。
- 新增或修改的类、方法和关键业务逻辑必须添加简洁中文注释，说明业务意图或实现原因。
- 文件路径必须由后端生成，前端不能传入磁盘路径或决定租户目录。
- 数据库只保存相对 `storageKey`，不得保存绝对磁盘路径。
- 下载必须先走后端鉴权，再读取文件返回；不得把上传目录作为静态目录直接暴露。
- 数据库结构改动必须同步更新 `backend/saas-admin-api/src/main/resources/db/schema.sql`，必要时新增受控补丁脚本。
- 已完成任务必须整体精简为一行高信号结果，可简要保留关键验收状态；不继续保留范围、建议文件、详细验证命令等执行展开内容。
- 连续执行多轮任务时，必须在本次连续执行范围全部完成并验证后统一提交一次代码；不允许每完成一轮就提交一次。
- 如只执行单轮任务，则该轮完成并验证后再提交；提交前必须确认 `git status`，提交信息必须使用中文。
- 不主动读取 `.env`、凭据、密钥、Token 或证书文件。
- 涉及 Git 提交时，提交信息必须使用中文。
- 本轮不接入真实支付，不实现外部文件预览服务，不接入 MinIO、阿里云 OSS、S3 或其他公有云对象存储。

## 存储边界

- 默认 provider：`local`。
- 根目录配置：`SAAS_STORAGE_ROOT`，未配置时使用应用工作目录下的 `data/uploads`。
- 存储键格式：`tenant/{tenantId}/{objectType}/{objectId}/{yyyy}/{MM}/{uuid}-{safeFileName}`。
- 本地 provider 必须校验最终路径仍位于根目录下，防止路径穿越。
- 业务层只通过存储抽象读写文件，不能直接拼接磁盘路径。

## 通用验证命令

- 文件存储后端窄范围测试：`mvn -f pom.xml -pl backend/saas-admin-api "-Dtest=TenantFileStorageServiceTest,TenantAttachmentServiceTest" test`
- 附件相关后端窄范围测试：`mvn -f pom.xml -pl backend/saas-admin-api "-Dtest=TenantCustomerAttachmentServiceTest,TenantContractAttachmentServiceTest,TenantTicketAttachmentServiceTest,TenantVisitAttachmentServiceTest" test`
- 后端全量测试：`mvn -f pom.xml -pl backend/saas-admin-api test`
- 前端构建：`cd web-admin && npm run build`

---

## 已完成任务

- 自动化真实动作执行器：已完成动作契约、站内真实动作、触发接入、幂等保护、日志解释和风险验收更新，覆盖自动化 1.1-4.3。
- 本次连续执行三轮已完成：1.1、1.2、1.3。

---

## 目标一：文件存储抽象与本地 provider

目标：先建立不绑定云厂商的文件存储抽象，并用本地磁盘 provider 满足当前准商业试用。

### 1.1 `[x]` 存储配置与目录规范

已完成：新增 local 存储配置、环境变量根目录覆盖、统一 storageKey 生成和默认上传目录 Git 忽略；验证 `TenantFileStorageServiceTest` 通过。

### 1.2 `[x]` 本地文件写入、读取和删除服务

已完成：新增文件存储接口和本地 provider，支持相对 storageKey 写入、读取、存在性检查和受控物理删除；验证 `TenantFileStorageServiceTest` 通过。

### 1.3 `[x]` 文件名清洗、路径穿越防护、大小和类型校验

已完成：上传前校验文件名、路径边界、大小、扩展名和 MIME 白名单，错误信息不暴露本机绝对路径；验证 `TenantFileStorageServiceTest` 通过。

---

## 目标二：附件业务模型升级

目标：把现有“附件元数据”升级为客户、合同、工单和拜访场景可用的真实文件上传下载能力。

### 2.1 `[ ]` 统一附件元数据字段

范围：

- 统一附件表字段口径：租户、对象类型、对象 ID、文件名、内容类型、大小、`storageKey`、上传人、软删除状态、创建时间。
- 保留当前客户附件数据兼容路径，必要时新增通用附件表和迁移脚本。
- 所有附件返回值不得包含本地绝对路径。

建议文件：

- `backend/saas-admin-api/src/main/resources/db/schema.sql`
- `backend/saas-admin-api/src/main/resources/db/*attachment*_schema_patch.sql`
- `backend/saas-admin-api/src/main/java/com/aicode/saas/module/crm/model`

验证：

- `mvn -f pom.xml -pl backend/saas-admin-api "-Dtest=DatabaseSchemaTest,TenantAttachmentServiceTest" test`

### 2.2 `[ ]` 客户附件真实上传下载

范围：

- 客户附件从只保存元数据改为支持真实文件上传、列表、下载和软删除。
- 上传和下载都必须复用客户数据范围校验，普通成员只能访问本人可读客户。
- 客户 360 汇总展示真实附件数量和最近附件。

建议文件：

- `TenantCustomerAttachmentService.java`
- `TenantConsoleController.java`
- `TenantCustomers.vue`

验证：

- `mvn -f pom.xml -pl backend/saas-admin-api "-Dtest=TenantCustomerAttachmentServiceTest,TenantCustomerQueryServiceTest" test`
- `node web-admin/tests/tenantCustomerAttachments.test.js`

### 2.3 `[ ]` 合同附件

范围：

- 合同支持上传合同正文、补充协议和签署凭证。
- 附件读取权限沿用合同所属客户的数据范围。
- 合同作废或终止不自动删除附件，只保留业务证据。

验证：

- `mvn -f pom.xml -pl backend/saas-admin-api "-Dtest=TenantContractAttachmentServiceTest,TenantContractServiceTest" test`

### 2.4 `[ ]` 工单附件

范围：

- 工单支持上传问题截图、处理凭证和关闭证明。
- 附件读取权限沿用工单所属客户的数据范围。
- 工单状态变化不自动删除附件。

验证：

- `mvn -f pom.xml -pl backend/saas-admin-api "-Dtest=TenantTicketAttachmentServiceTest,TenantTicketServiceTest" test`

### 2.5 `[ ]` 拜访签到和拜访结果附件

范围：

- 拜访签到和拜访结果支持真实附件上传，替换当前仅保存附件元数据的口径。
- 附件读取权限沿用拜访计划和客户的数据范围。
- 移动端离线草稿不得保存文件内容，只保存待上传提示或本地临时选择状态。

验证：

- `mvn -f pom.xml -pl backend/saas-admin-api "-Dtest=TenantVisitAttachmentServiceTest,TenantVisitCheckinServiceTest,TenantVisitResultServiceTest" test`
- `node web-admin/tests/tenantVisitManagement.test.js`

---

## 目标三：权限、审计和清理

目标：补齐真实文件能力必须具备的访问控制、审计和治理能力。

### 3.1 `[ ]` 下载鉴权

范围：

- 下载入口必须根据租户、对象类型、对象 ID 和当前用户角色做服务端鉴权。
- 文件不存在、无权访问和已删除附件必须返回稳定业务错误。
- 不提供匿名公开下载 URL。

验证：

- `mvn -f pom.xml -pl backend/saas-admin-api "-Dtest=TenantAttachmentPermissionServiceTest" test`

### 3.2 `[ ]` 上传、下载和删除审计

范围：

- 上传、下载和删除附件都写入审计日志。
- 审计详情只记录文件名、大小、对象类型、对象 ID 和附件 ID，不记录绝对路径。
- 下载失败和越权访问按风险等级记录。

验证：

- `mvn -f pom.xml -pl backend/saas-admin-api "-Dtest=TenantAttachmentAuditServiceTest,ConsoleAuditDetailSanitizerTest" test`

### 3.3 `[ ]` 软删除与物理文件清理策略

范围：

- 业务删除默认只软删除附件元数据。
- 新增受控清理服务，清理已软删除且超过保留期的物理文件。
- 清理服务必须校验路径边界，不能删除根目录外文件。

验证：

- `mvn -f pom.xml -pl backend/saas-admin-api "-Dtest=TenantAttachmentCleanupServiceTest" test`

### 3.4 `[ ]` 租户容量和单文件限制

范围：

- 单文件大小按配置限制。
- 租户总容量按已保存且未删除附件统计。
- 超限时拒绝上传并返回明确错误。
- 容量统计不读取真实文件内容，只使用数据库元数据。

验证：

- `mvn -f pom.xml -pl backend/saas-admin-api "-Dtest=TenantAttachmentQuotaServiceTest" test`

---

## 目标四：前端接入与验收

目标：让销售、客服和客户成功可以在页面上真实上传、下载和管理业务资料。

### 4.1 `[ ]` 客户 360 资料区上传下载

范围：

- 客户详情资料区支持选择文件、上传、列表、下载和删除。
- 上传状态、失败原因和空状态清晰展示。
- 不展示本地绝对路径或 `storageKey`。

验证：

- `node web-admin/tests/tenantCustomerAttachments.test.js`
- `cd web-admin && npm run build`

### 4.2 `[ ]` 合同、工单和拜访资料入口

范围：

- 合同详情、工单详情、拜访签到或结果区域接入附件列表和上传入口。
- 页面复用统一附件组件或统一行为函数，避免重复实现上传下载逻辑。
- 移动端宽度下按钮和文件名不得遮挡主流程。

验证：

- `node web-admin/tests/tenantTickets.test.js`
- `node web-admin/tests/tenantVisitManagement.test.js`
- `cd web-admin && npm run build`

### 4.3 `[ ]` 风险登记和手工验收脚本更新

范围：

- 风险登记新增本地文件路径泄露、路径穿越、越权下载、容量失控和物理删除误删风险。
- 手工验收脚本覆盖客户、合同、工单和拜访附件上传下载删除。
- 文档明确本轮只使用本地存储，不承诺 MinIO、OSS、S3 或外部预览服务。

建议文件：

- `docs/real-crm-risk-register.md`
- `docs/real-crm-manual-acceptance-script.md`

验证：

- `node web-admin/tests/realCrmRiskRegister.test.js`
- `node web-admin/tests/realCrmManualAcceptanceScript.test.js`

### 4.4 `[ ]` 后端全量测试和前端构建收口

范围：

- 跑文件资料相关后端窄测。
- 跑后端全量测试。
- 跑前端构建。
- 完成后将本轮完成项精简写入“已完成任务”，并将 `plan.md` 更新到下一轮待领取步骤或全部完成状态。

验证：

- `mvn -f pom.xml -pl backend/saas-admin-api "-Dtest=TenantFileStorageServiceTest,TenantAttachmentServiceTest,TenantCustomerAttachmentServiceTest" test`
- `mvn -f pom.xml -pl backend/saas-admin-api test`
- `cd web-admin && npm run build`
