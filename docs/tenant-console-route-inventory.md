# TenantConsoleController 路由分组盘点

## 盘点结论

- `TenantConsoleController` 统一挂载在 `/api/tenant`，当前承担租户资料、成员组织、CRM、报表、自动化、开发者和计费等入口。
- 前端 `web-admin/src/api/tenant.js` 直接调用这些后端路径，后续 Controller 拆分必须保留 URL、HTTP 方法、请求参数、响应 `ApiResponse` 结构和鉴权语义。
- 后端已有大量领域 Service 测试，Controller 拆分优先做薄入口迁移，不重写业务逻辑；迁移后通过服务测试和聚焦 Controller 路由测试兜底。

## 路由领域分组

| 领域 | 路由范围 | 当前主要服务 | 覆盖证据 |
| --- | --- | --- | --- |
| 租户资料与权限 | `/current`、`/permissions/me`、`/account/password`、`/dashboard` | `TenantProfileService`、`SecurityUsers`、`RbacPermissionService` | `TenantProfileServiceTest`、`TenantContextTest`、前端 `tenantDashboard.test.js` |
| 成员与组织 | `/members/**`、`/departments/**`、`/crm/customer-handoffs/**` | `TenantMemberService`、`TenantOrgService`、`TenantHandoverService` | `TenantMemberServiceTest`、`TenantOrgServiceTest`、`TenantHandoverServiceTest`、前端 `tenantMembers.test.js`、`tenantCustomerHandoff.test.js` |
| 客户主数据 | `/crm/customers`、`/crm/customers/page`、`/crm/customers/{customerId}`、`/crm/customers/{customerId}/timeline`、`/crm/customers/export`、`/crm/customers/import`、客户新增/编辑/删除 | `TenantCustomerQueryService`、`TenantCustomerCommandService` | `TenantCustomerQueryServiceTest`、`TenantCustomerCommandServiceTest`、前端 `tenantCustomers.test.js` |
| 客户协作与归属 | `/crm/{objectType}/{objectId}/sharings/**`、`/crm/customers/{customerId}/transfer`、`/crm/customers/{customerId}/public-pool/**`、`/crm/customers/public-pool/pending-recycle` | `TenantObjectSharingService`、`TenantCustomerPoolService` | `TenantObjectSharingServiceTest`、`TenantCustomerPoolServiceTest`、前端 `tenantObjectSharing.test.js`、`tenantCustomers.test.js` |
| 客户关联资料 | 客户备注、联系人、沟通记录、业务记录、层级、关系、客户健康、工单、成功拜访 | 多个 `TenantCustomer*Service`、`TenantTicketService`、`TenantCustomerSuccess*Service` | `TenantCustomerNoteCommandServiceTest`、`TenantCustomerContact*Test`、`TenantCustomerCommunicationServiceTest`、`TenantCustomerBusinessRecordServiceTest`、`TenantCustomerHealth*Test`、`TenantTicketServiceTest` |
| 线索 | `/crm/leads/**`、`/crm/lead-forms/**` | `TenantLead*Service` | `TenantLead*ServiceTest`、前端 `tenantLeadActions.test.js` |
| 商机、产品、报价与合同 | `/crm/opportunities/**`、`/crm/products/**`、`/crm/quotes/**`、`/crm/contracts/**` | `TenantOpportunity*Service`、`TenantProductService`、`TenantQuoteService`、`TenantContractService` | `TenantOpportunities.test.js`、`TenantOpportunity*Test`、`TenantProductServiceTest`、`TenantContractServiceTest` |
| 审批与附件 | `/crm/approvals/**`、`/crm/{objectType}/{objectId}/attachments/**` | `TenantApprovalService`、`TenantAttachmentService` | `TenantApprovalServiceTest`、`TenantAttachment*Test`、前端 `tenantApprovalCenter.test.js`、`tenantCustomerAttachments.test.js` |
| 报表与经营看板 | `/crm/reports/**`、`/crm/boss-dashboard/**`、`/crm/revenue-forecast`、`/crm/source-conversions` | `TenantReport*Service`、`TenantBossDashboardQueryService`、`TenantRevenueForecastService` | `TenantReports.test.js`、`TenantBossDashboardQueryServiceTest`、`TenantReport*Test` |
| 工作台、任务与通知 | `/crm/sales-workbench`、`/crm/follow-tasks/**`、`/notifications/**`、`/crm/notification-digest`、`/crm/priority-customers/**` | `TenantSalesWorkbenchQueryService`、`TenantFollowTask*Service`、`TenantNotification*Service` | `TenantSalesWorkbenchQueryServiceTest`、`TenantFollowTask*Test`、`TenantNotifications.test.js` |
| 配置、自动化与数据质量 | `/crm/settings`、`/crm/sales-process`、`/crm/object-layouts`、`/crm/field-rules`、`/crm/automation-rules/**`、`/crm/data-quality/**` | `TenantCrmSettingsService`、`TenantSalesProcessService`、`TenantObjectLayoutService`、`TenantAutomationService`、`TenantDataQualityService` | `TenantCrmSettingsServiceTest`、`TenantSalesProcessServiceTest`、`TenantAutomationServiceTest`、`tenantAutomationRules.test.js` |
| 开发者与计费 | `/developer/**`、`/billing/**` | `TenantApiKeyService`、`TenantApiUsageService`、`TenantWebhookService`、`TenantBillingService` | `TenantApiKeyServiceTest`、`TenantApiUsageServiceTest`、`TenantWebhookServiceTest`、`TenantBillingServiceTest`、前端 `tenantBillingApi.test.js` |

## 第一批迁移清单

3.2 建议先新增 `TenantCustomerController`，仍使用类级路径 `/api/tenant`，迁移客户与协作相关薄入口：

1. 客户列表与详情：`GET /crm/customers`、`GET /crm/customers/page`、`GET /crm/customers/export`、`GET /crm/customers/{customerId}`、`GET /crm/customers/{customerId}/timeline`。
2. 客户写操作：`POST /crm/customers`、`PATCH /crm/customers/{customerId}`、`DELETE /crm/customers/{customerId}`、`POST /crm/customers/{customerId}/notes`。
3. 客户归属动作：`POST /crm/customers/{customerId}/transfer`、`POST /crm/customers/{customerId}/public-pool`、`POST /crm/customers/{customerId}/public-pool/claim`、`POST /crm/customers/public-pool/pending-recycle`。
4. 协作人入口：`GET /crm/{objectType}/{objectId}/sharings`、`POST /crm/{objectType}/{objectId}/sharings`、`DELETE /crm/{objectType}/{objectId}/sharings/{sharingId}`。
5. 客户基础关联：`GET /crm/customers/{customerId}/contacts`、`POST /crm/customers/{customerId}/contacts`、`PATCH /crm/customers/{customerId}/contacts/{contactId}`、`DELETE /crm/customers/{customerId}/contacts/{contactId}`。

## 迁移约束

- 不改变前端 `web-admin/src/api/tenant.js` 的 URL，3.2 不需要前端改接口地址。
- 新 Controller 只做认证上下文解析、参数透传、`ApiResponse` 包装和服务调用；业务逻辑继续留在现有 `TenantCustomer*Service`、`TenantObjectSharingService`、`TenantCustomerPoolService`。
- `TenantConsoleController` 删除对应方法前先补 Controller 路由测试，至少覆盖客户列表、详情、协作新增/删除、转移、公海领取和删除路径。
- 迁移后优先运行 `TenantCustomerQueryServiceTest`、`TenantCustomerCommandServiceTest`、`TenantObjectSharingServiceTest`、`TenantCustomerPoolServiceTest` 和前端 `tenantCustomers.test.js`。
