import request from './request'
import { pathSegment } from './path'

// 查询平台运营概览统计。
export function fetchPlatformOverview() {
  return request.get('/api/platform/overview')
}

// 导出平台运营概览，后端只返回脱敏 CSV 聚合字段。
export function exportPlatformOverview() {
  return request.get('/api/platform/overview/export')
}

// 查询平台租户健康度摘要，后端只返回聚合数量、租户编号和枚举原因。
export function fetchPlatformTenantHealthSummary() {
  return request.get('/api/platform/tenant-health/summary')
}

// 导出平台租户健康度摘要，后端只返回脱敏 CSV 聚合字段。
export function exportPlatformTenantHealthSummary() {
  return request.get('/api/platform/tenant-health/export')
}

// 查询平台使用趋势摘要，后端只返回近 7 天聚合数量、租户编号和枚举原因。
export function fetchPlatformUsageTrendSummary() {
  return request.get('/api/platform/usage-trend/summary')
}

// 导出平台使用趋势摘要，后端只返回脱敏 CSV 聚合字段。
export function exportPlatformUsageTrendSummary() {
  return request.get('/api/platform/usage-trend/export')
}

// 查询平台租户健康度明细，只返回租户编号、登录次数、CRM 用量和风险等级。
export function fetchPlatformTenantHealthRows() {
  return request.get('/api/platform/tenant-health/rows')
}

// 查询平台功能使用统计，支持按租户、功能和日期范围聚合。
export function fetchPlatformFeatureUsageSummary(params = {}) {
  return request.get('/api/platform/feature-usage/summary', { params })
}

// 导出平台功能使用统计，后端只返回脱敏 CSV 聚合字段。
export function exportPlatformFeatureUsageSummary(params = {}) {
  return request.get('/api/platform/feature-usage/export', { params })
}

// 查询客户成功跟进列表，只返回租户编号、使用量和跟进优先级。
export function fetchPlatformCustomerSuccessFollowUps() {
  return request.get('/api/platform/customer-success/follow-ups')
}

// 查询平台留存摘要，后端只返回日期区间、聚合数量、租户编号和枚举原因。
export function fetchPlatformRetentionSummary() {
  return request.get('/api/platform/retention/summary')
}

// 导出平台留存摘要，后端只返回脱敏 CSV 聚合字段。
export function exportPlatformRetentionSummary() {
  return request.get('/api/platform/retention/export')
}

// 查询单租户留存钻取，后端只返回日期区间、聚合数量、租户编号和枚举原因。
export function fetchPlatformTenantRetentionDetail(tenantId) {
  return request.get(`/api/platform/retention/tenants/${tenantId}`)
}

// 查询平台租户列表。
export function fetchPlatformTenants() {
  return request.get('/api/platform/tenants')
}

// 查询平台租户交付工作台列表，只返回交付状态、初始化和配置完成度等聚合字段。
export function fetchPlatformTenantDeliveryWorkbench(params = {}) {
  return request.get('/api/platform/tenant-delivery/workbench', { params })
}

// 查询平台试点发布工作台，只返回试点租户、门禁、版本和升级聚合字段。
export function fetchPlatformPilotReleaseWorkbench(params = {}) {
  return request.get('/api/platform/pilot-release/workbench', { params })
}

// 查询单租户试点发布门禁清单，只返回门禁项状态、检查人和原因摘要。
export function fetchPlatformPilotTenantGates(tenantId) {
  return request.get(`/api/platform/pilot-release/tenants/${tenantId}/gates`)
}

// 查询单租户发布前准入检查摘要，不返回客户、合同或附件等业务明细。
export function fetchPlatformPilotTenantReadiness(tenantId) {
  return request.get(`/api/platform/pilot-release/tenants/${tenantId}/readiness`)
}

// 查询单租户当前试点版本和最近升级记录。
export function fetchPlatformPilotTenantVersionSummary(tenantId) {
  return request.get(`/api/platform/pilot-release/tenants/${tenantId}/versions`)
}

// 平台运营代租户登记试点反馈，服务端负责权限、租户和敏感内容校验。
export function createPlatformPilotFeedback(tenantId, data) {
  return request.post(`/api/platform/pilot-feedback/tenants/${tenantId}/feedback`, data)
}

// 平台查询单租户试点反馈列表，只返回反馈基础字段。
export function fetchPlatformPilotFeedbacks(tenantId) {
  return request.get(`/api/platform/pilot-feedback/tenants/${tenantId}/feedback`)
}

// 平台运营代租户登记试点问题，服务端负责权限、租户和敏感内容校验。
export function createPlatformPilotIssue(tenantId, data) {
  return request.post(`/api/platform/pilot-feedback/tenants/${tenantId}/issues`, data)
}

// 平台查询单租户试点问题列表，只返回问题基础字段和处理状态。
export function fetchPlatformPilotIssues(tenantId) {
  return request.get(`/api/platform/pilot-feedback/tenants/${tenantId}/issues`)
}

// 更新试点问题处理状态、负责人、阻塞标记和备注。
export function updatePlatformPilotIssueHandling(tenantId, issueId, data) {
  return request.patch(`/api/platform/pilot-feedback/tenants/${tenantId}/issues/${issueId}/handling`, data)
}

// 查询单租户试点验收指标，只返回聚合摘要和验收建议。
export function fetchPlatformPilotAcceptanceMetrics(tenantId) {
  return request.get(`/api/platform/pilot-acceptance/tenants/${tenantId}/metrics`)
}

// 查询单租户阻塞试点问题摘要，不展开租户业务明细。
export function fetchPlatformPilotAcceptanceBlockingIssues(tenantId) {
  return request.get(`/api/platform/pilot-acceptance/tenants/${tenantId}/blocking-issues`)
}

// 更新单租户试点验收状态，后端负责审计和状态枚举校验。
export function updatePlatformPilotAcceptanceStatus(tenantId, data) {
  return request.patch(`/api/platform/pilot-acceptance/tenants/${tenantId}/status`, data)
}

// 初始化指定试点版本的发布回归清单。
export function initializePlatformPilotRegressionChecklist(tenantId, versionNo) {
  return request.post(`/api/platform/pilot-acceptance/tenants/${tenantId}/versions/${pathSegment(versionNo)}/regression-checklist`)
}

// 查询指定试点版本的发布回归清单。
export function fetchPlatformPilotRegressionChecklist(tenantId, versionNo) {
  return request.get(`/api/platform/pilot-acceptance/tenants/${tenantId}/versions/${pathSegment(versionNo)}/regression-checklist`)
}

// 更新发布回归清单项状态，失败项需要关联问题记录。
export function updatePlatformPilotRegressionChecklistItem(tenantId, itemId, data) {
  return request.patch(`/api/platform/pilot-acceptance/tenants/${tenantId}/regression-checklist/${itemId}`, data)
}

// 查询单租户交付准备度摘要，不返回租户客户、合同或附件等业务明细。
export function fetchPlatformTenantDeliveryReadiness(tenantId) {
  return request.get(`/api/platform/tenants/${tenantId}/delivery-readiness`)
}

// 查询平台租户使用健康度，后端只返回登录、成员、CRM、自动化和报表聚合指标。
export function fetchPlatformTenantUsageHealthRows() {
  return request.get('/api/platform/tenant-delivery/usage-health')
}

// 查询单租户运维检查清单，只返回检查状态、影响、建议和检查时间。
export function fetchPlatformTenantOpsChecklist(tenantId) {
  return request.get(`/api/platform/tenant-delivery/tenants/${tenantId}/ops-checklist`)
}

// 更新租户交付状态，后端会校验平台角色、原因并写入交付历史和审计。
export function updatePlatformTenantDeliveryStatus(tenantId, data) {
  return request.patch(`/api/platform/tenant-delivery/tenants/${tenantId}/status`, data)
}

// 查询租户交付状态流转历史，只返回状态、原因、操作者和时间等运营字段。
export function fetchPlatformTenantDeliveryStatusHistory(tenantId) {
  return request.get(`/api/platform/tenant-delivery/tenants/${tenantId}/status-history`)
}

// 更新租户内部生命周期状态，仅代表平台运营状态，不触发真实商业动作。
export function updatePlatformTenantLifecycleStatus(tenantId, data) {
  return request.patch(`/api/platform/tenant-delivery/tenants/${tenantId}/lifecycle-status`, data)
}

// 查询租户内部生命周期状态历史，只返回状态、原因、操作者和时间。
export function fetchPlatformTenantLifecycleHistory(tenantId) {
  return request.get(`/api/platform/tenant-delivery/tenants/${tenantId}/lifecycle-history`)
}

// 新增平台运营备注，后端会拒绝密码、Token、密钥或外部凭据。
export function createPlatformTenantOpsNote(tenantId, data) {
  return request.post(`/api/platform/tenant-delivery/tenants/${tenantId}/ops-notes`, data)
}

// 查询平台运营备注列表，默认不返回软删除备注。
export function fetchPlatformTenantOpsNotes(tenantId) {
  return request.get(`/api/platform/tenant-delivery/tenants/${tenantId}/ops-notes`)
}

// 软删除平台运营备注，不影响租户 CRM 客户备注。
export function deletePlatformTenantOpsNote(tenantId, noteId) {
  return request.delete(`/api/platform/tenant-delivery/tenants/${tenantId}/ops-notes/${noteId}`)
}

// 更新运营备注下一步跟进时间，并同步同一备注的既有待办。
export function updatePlatformTenantOpsNoteFollowTime(tenantId, noteId, data) {
  return request.patch(`/api/platform/tenant-delivery/tenants/${tenantId}/ops-notes/${noteId}/follow-time`, data)
}

// 查询平台运营待办，支持 pending、overdue、completed 和 canceled 筛选。
export function fetchPlatformTenantOpsTodos(tenantId, params = {}) {
  return request.get(`/api/platform/tenant-delivery/tenants/${tenantId}/ops-todos`, { params })
}

// 查询平台安全运维汇总，只返回健康、异常、容量和安全审计聚合摘要。
export function fetchPlatformSecurityOpsSummary() {
  return request.get('/api/platform/ops/summary')
}

// 标记平台运营待办完成。
export function completePlatformTenantOpsTodo(tenantId, todoId) {
  return request.patch(`/api/platform/tenant-delivery/tenants/${tenantId}/ops-todos/${todoId}/complete`)
}

// 取消平台运营待办。
export function cancelPlatformTenantOpsTodo(tenantId, todoId) {
  return request.patch(`/api/platform/tenant-delivery/tenants/${tenantId}/ops-todos/${todoId}/cancel`)
}

// 查询平台订阅到期运营队列。
export function fetchPlatformSubscriptionExpiries(params = {}) {
  return request.get('/api/platform/subscription-expiries', { params })
}

// 导出平台订阅到期运营队列，CSV 内容由后端脱敏生成。
export function exportPlatformSubscriptionExpiries(params = {}) {
  return request.get('/api/platform/subscription-expiries/export', { params })
}

// 记录平台订阅到期提醒动作，只写审计日志，不触发真实外部通知。
export function recordPlatformSubscriptionExpiryReminder(tenantId, data) {
  return request.post(`/api/platform/subscription-expiries/${tenantId}/reminders`, data)
}

// 批量记录平台订阅到期提醒动作，多个租户共用同一渠道和备注。
export function recordPlatformSubscriptionExpiryBatchReminder(data) {
  return request.post('/api/platform/subscription-expiries/reminders/batch', data)
}

// 查询指定租户最近订阅到期提醒历史，只返回后端脱敏后的运营字段。
export function fetchPlatformSubscriptionExpiryReminderHistory(tenantId) {
  return request.get(`/api/platform/subscription-expiries/${tenantId}/reminders`)
}

// 查询正式商用订阅运营列表，只返回内部订阅状态、到期和访问策略字段。
export function fetchPlatformCommercialSubscriptions(params = {}) {
  return request.get('/api/platform/commercial-subscriptions', { params })
}

// 查询指定租户订阅状态历史，供平台追溯暂停、恢复、取消和转正式动作。
export function fetchPlatformCommercialSubscriptionHistory(tenantId) {
  return request.get(`/api/platform/tenants/${tenantId}/commercial-subscriptions/status-history`)
}

// 将试点租户转为正式订阅，只触发内部订阅状态和生命周期流转。
export function convertPlatformTenantSubscriptionToFormal(tenantId, data) {
  return request.post(`/api/platform/tenants/${tenantId}/commercial-subscriptions/convert-formal`, data)
}

// 更新租户订阅状态，平台可登记暂停、恢复或取消原因并写入状态历史。
export function updatePlatformCommercialSubscriptionStatus(tenantId, data) {
  return request.patch(`/api/platform/tenants/${tenantId}/commercial-subscriptions/status`, data)
}

// 查询平台商业运营工作台，聚合订阅、内部口径和商业边界提示。
export function fetchPlatformCommercialBillingWorkbench(params = {}) {
  return request.get('/api/platform/commercial-billing/workbench', { params })
}

// 查询租户商业用量摘要，用量口径与后端限额拦截保持一致。
export function fetchPlatformTenantCommercialUsage(tenantId) {
  return request.get(`/api/platform/commercial-billing/tenants/${tenantId}/usage`)
}

// 查询租户内部账单列表，只返回内部应收字段。
export function fetchPlatformTenantInternalBills(tenantId) {
  return request.get(`/api/platform/commercial-billing/tenants/${tenantId}/internal-bills`)
}

// 查询租户平台商业跟进记录，不读取租户 CRM 跟进。
export function fetchPlatformCommercialFollowups(tenantId) {
  return request.get(`/api/platform/commercial-billing/tenants/${tenantId}/followups`)
}

// 创建租户内部账单，服务端会补齐路径租户号并执行平台权限校验。
export function createPlatformTenantInternalBill(tenantId, data) {
  return request.post(`/api/platform/commercial-billing/tenants/${tenantId}/internal-bills`, data)
}

// 确认内部账单，只变更内部应收状态。
export function confirmPlatformTenantInternalBill(billId, data) {
  return request.patch(`/api/platform/commercial-billing/internal-bills/${billId}/confirm`, data)
}

// 作废内部账单，原因会进入高风险审计。
export function voidPlatformTenantInternalBill(billId, data) {
  return request.patch(`/api/platform/commercial-billing/internal-bills/${billId}/void`, data)
}

// 新增平台商业跟进记录，服务端会拦截敏感凭据和外部支付信息。
export function createPlatformCommercialFollowup(data) {
  return request.post('/api/platform/commercial-billing/followups', data)
}

// 为待确认内部账单生成平台商业跟进待办。
export function createPlatformPendingBillFollowup(billId, data) {
  return request.post(`/api/platform/commercial-billing/internal-bills/${billId}/followup-todo`, data)
}

// 查询单个租户详情，供平台运营查看订阅、使用量和近期订单。
export function fetchPlatformTenantDetail(tenantId) {
  return request.get(`/api/platform/tenants/${tenantId}`)
}

// 预览平台租户套餐升级或降级差价，金额由服务端套餐和订阅状态计算。
export function previewPlatformTenantPlanChange(tenantId, data) {
  return request.post(`/api/platform/tenants/${tenantId}/plan-change-preview`, data)
}

// 创建平台租户升级差价订单，金额由服务端差价规则计算。
export function createPlatformTenantUpgradeOrder(tenantId, data) {
  return request.post(`/api/platform/tenants/${tenantId}/upgrade-orders`, data)
}

// 查询租户状态变更历史，后端仅返回动作、原因、操作者和时间等审计展示字段。
export function fetchPlatformTenantStatusHistory(tenantId, params = {}) {
  return request.get(`/api/platform/tenants/${tenantId}/status-history`, { params })
}

// 导出租户状态变更历史，CSV 内容由后端生成并完成敏感字段脱敏。
export function exportPlatformTenantStatusHistory(tenantId, params = {}) {
  return request.get(`/api/platform/tenants/${tenantId}/status-history/export`, { params })
}

// 创建平台演示租户。
export function createPlatformTenant(data) {
  return request.post('/api/platform/tenants', data)
}

// 更新租户启停用状态，平台操作会由后端写入审计日志。
export function updatePlatformTenantStatus(tenantId, data) {
  return request.patch(`/api/platform/tenants/${tenantId}/status`, data)
}

// 平台手动调整租户订阅。
export function manualAdjustTenantSubscription(tenantId, data) {
  return request.post(`/api/platform/tenants/${tenantId}/subscriptions/manual`, data)
}

// 查询平台用户列表。
export function fetchPlatformUsers(params = {}) {
  return request.get('/api/platform/users', { params })
}

// 创建平台运营账号。
export function createPlatformUser(data) {
  return request.post('/api/platform/users', data)
}

// 重置平台用户密码，后端只返回用户基础信息，不返回密码或摘要。
export function resetPlatformUserPassword(userId, data) {
  return request.patch(`/api/platform/users/${userId}/password`, data)
}

// 调整平台用户角色，后端负责校验平台角色范围并写入审计日志。
export function updatePlatformUserRole(userId, data) {
  return request.patch(`/api/platform/users/${userId}/role`, data)
}

// 查询平台账号操作历史，详情由后端返回脱敏后的审计摘要。
export function fetchPlatformUserOperationHistory(userId, params = {}) {
  return request.get(`/api/platform/users/${userId}/operation-history`, { params })
}

// 导出平台账号操作历史，后端返回脱敏 CSV 内容和文件名。
export function exportPlatformUserOperationHistory(userId, params = {}) {
  return request.get(`/api/platform/users/${userId}/operation-history/export`, { params })
}

// 批量更新平台用户状态。
export function updatePlatformUsersStatus(data) {
  return request.patch('/api/platform/users/status', data)
}

// 查询平台 RBAC 角色权限摘要。
export function fetchPlatformRbacRoles(params = {}) {
  return request.get('/api/platform/rbac/roles', { params })
}

// 查询平台 RBAC 权限字典，授权页面以服务端启用权限作为可选全集。
export function fetchPlatformRbacPermissions() {
  return request.get('/api/platform/rbac/permissions')
}

// 新增平台 RBAC 权限字典项，后续角色授权可直接使用该权限编码。
export function createPlatformRbacPermission(data) {
  return request.post('/api/platform/rbac/permissions', data)
}

// 新增平台 RBAC 角色，后端会写入真实角色表并记录审计日志。
export function createPlatformRbacRole(data) {
  return request.post('/api/platform/rbac/roles', data)
}

// 启用或停用平台 RBAC 角色，停用角色不会再允许保存授权。
export function updatePlatformRbacRoleStatus(roleCode, data) {
  return request.patch(`/api/platform/rbac/roles/${encodeURIComponent(roleCode)}/status`, data)
}

// 更新平台 RBAC 权限字典展示信息和启停用状态。
export function updatePlatformRbacPermission(permissionCode, data) {
  return request.patch(`/api/platform/rbac/permissions/${encodeURIComponent(permissionCode)}`, data)
}

// 更新指定角色的权限集合，后端会校验角色、权限并写入审计日志。
export function updatePlatformRolePermissions(roleCode, data) {
  return request.put(`/api/platform/rbac/roles/${encodeURIComponent(roleCode)}/permissions`, data)
}

// 查询平台订单列表。
export function fetchPlatformOrders(params = {}) {
  return request.get('/api/platform/orders', { params })
}

// 查询平台订单详情，包含支付回调轨迹和人工处理信息。
export function fetchPlatformOrderDetail(orderNo) {
  return request.get(`/api/platform/orders/${pathSegment(orderNo)}`)
}

// 查询支付回调对账摘要，用于平台运营快速定位待核对、重复和冲突回调。
export function fetchPlatformPaymentReconciliationSummary() {
  return request.get('/api/platform/payment-reconciliation/summary')
}

// 查询小范围付费试用运营检查摘要，集中暴露待人工处理的商业化风险。
export function fetchPlatformTrialOperationChecklist() {
  return request.get('/api/platform/trial-operation/checklist')
}

// 审核退款记录，平台运营在小范围付费试用阶段对人工退款进行结构化留痕。
export function reviewPlatformRefund(refundId, data) {
  return request.patch(`/api/platform/refunds/${refundId}/review`, data)
}

// 标记平台异常订单的人工处理状态。
export function updatePlatformOrderHandling(orderNo, data) {
  return request.patch(`/api/platform/orders/${pathSegment(orderNo)}/handling`, data)
}

// 查询平台套餐列表。
export function fetchPlatformPlans() {
  return request.get('/api/platform/plans')
}

// 创建正式商用套餐，服务端负责平台权限校验和审计。
export function createPlatformPlan(data) {
  return request.post('/api/platform/plans', data)
}

// 更新平台套餐配置。
export function updatePlatformPlan(planCode, data) {
  return request.put(`/api/platform/plans/${encodeURIComponent(planCode)}`, data)
}

// 启用或停用平台套餐，仅变更套餐状态。
export function updatePlatformPlanStatus(planCode, data) {
  return request.patch(`/api/platform/plans/${encodeURIComponent(planCode)}/status`, data)
}

// 维护平台套餐权益定义，权益编码由后端统一校验。
export function savePlatformPlanEntitlement(planCode, data) {
  return request.put(`/api/platform/plans/${encodeURIComponent(planCode)}/entitlements`, data)
}

// 查询平台审计日志，支持按对象、操作者和时间范围定位高风险动作。
export function fetchPlatformAuditLogs(params = {}) {
  return request.get('/api/platform/audit-logs', { params })
}

// 查询平台登录日志。
export function fetchPlatformLoginLogs(params = {}) {
  return request.get('/api/platform/login-logs', { params })
}

// 导出平台登录日志，后端只返回脱敏账号和安全审计字段。
export function exportPlatformLoginLogs(params = {}) {
  return request.get('/api/platform/login-logs/export', { params })
}
