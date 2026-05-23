import request from './request'

// 查询租户工作台摘要。
export function fetchTenantCurrent() {
  return request.get('/api/tenant/current')
}

// 查询租户经营看板摘要，后端会校验当前套餐是否开通数据看板。
export function fetchTenantDashboard() {
  return request.get('/api/tenant/dashboard')
}

// 维护当前企业基础资料，更新范围只由后端登录态租户决定。
export function updateTenantCurrent(data) {
  return request.patch('/api/tenant/current', data)
}

// 查询租户成员列表。
export function fetchTenantMembers() {
  return request.get('/api/tenant/members')
}

// 查询当前租户用户的 RBAC 权限摘要。
export function fetchTenantPermissions() {
  return request.get('/api/tenant/permissions/me')
}

// 查询租户线索列表，支持按线索名称或来源搜索。
export function fetchTenantLeads(params = {}) {
  return request.get('/api/tenant/crm/leads', { params })
}

// 分页查询当前租户线索列表，后端会始终使用登录态租户范围并组合状态、来源和负责人筛选。
export function fetchTenantLeadsPage(params = {}) {
  return request.get('/api/tenant/crm/leads/page', { params })
}

// 查询当前租户线索质量摘要，租户和可见范围由后端登录态决定。
export function fetchTenantLeadQualitySummary() {
  return request.get('/api/tenant/crm/leads/quality-summary', { params: {} })
}

// 查询当前租户可见范围内的疑似重复线索，重复范围只由后端登录态和角色权限决定。
export function fetchTenantLeadDuplicates() {
  return request.get('/api/tenant/crm/leads/duplicates', { params: {} })
}

// 合并当前租户可见范围内的重复线索，前端只提交线索编号，租户范围由后端登录态决定。
export function mergeTenantLeads(data) {
  return request.post('/api/tenant/crm/leads/merge', {
    masterLeadId: data.masterLeadId,
    mergedLeadIds: data.mergedLeadIds,
    duplicateType: data.duplicateType || 'name'
  })
}

// 查询当前租户成员线索负载，帮助主管分配前判断团队承接情况。
export function fetchTenantLeadOwnerLoads() {
  return request.get('/api/tenant/crm/leads/owner-loads', { params: {} })
}

// 新增当前租户线索，租户和负责人由后端登录态决定，前端只提交线索业务字段。
export function createTenantLead(data) {
  return request.post('/api/tenant/crm/leads', {
    name: data.name,
    source: data.source,
    phone: data.phone || null,
    email: data.email || null
  })
}

// 更新当前租户线索基础信息和未转化状态，租户归属与可见范围由后端校验。
export function updateTenantLead(leadId, data) {
  return request.put(`/api/tenant/crm/leads/${leadId}`, {
    name: data.name,
    source: data.source,
    phone: data.phone || null,
    email: data.email || null,
    status: data.status || undefined
  })
}

// 分配当前租户线索负责人，后端会校验负责人必须属于当前租户且处于可用状态。
export function assignTenantLead(leadId, data) {
  return request.post(`/api/tenant/crm/leads/${leadId}/assign`, {
    ownerUserId: data.ownerUserId
  })
}

// 批量分配当前租户线索负责人，前端只提交选中的线索编号和目标负责人。
export function batchAssignTenantLeads(data) {
  return request.post('/api/tenant/crm/leads/batch-assign', {
    leadIds: data.leadIds,
    ownerUserId: data.ownerUserId
  })
}

// 按当前租户成员线索负载自动分配选中线索，分配结果和历史由后端写入。
export function autoAssignTenantLeads(data) {
  return request.post('/api/tenant/crm/leads/auto-assign', {
    leadIds: data.leadIds
  })
}

// 查询当前租户内指定线索的负责人变更历史，用于主管追溯线索流转。
export function fetchTenantLeadAssignmentHistory(leadId) {
  return request.get(`/api/tenant/crm/leads/${leadId}/assignment-history`)
}

// 将当前租户线索转为客户，客户名称继承线索名称，前端只补充联系人信息。
export function convertTenantLead(leadId, data) {
  return request.post(`/api/tenant/crm/leads/${leadId}/convert`, {
    contactName: data.contactName || null
  })
}

// 导出当前租户线索列表，后端会校验当前套餐是否开通导出权益。
export function exportTenantLeads() {
  return request.get('/api/tenant/crm/leads/export')
}

// 导入当前租户线索 CSV，前端只提交文件内容，租户、负责人和清洗摘要由后端生成。
export function previewTenantLeadImport(content) {
  return request.post('/api/tenant/crm/leads/import/preview', {
    content
  })
}

// 确认导入当前租户线索 CSV，前端只提交文件内容，租户、负责人和清洗摘要由后端生成。
export function importTenantLeads(content, options = {}) {
  return request.post('/api/tenant/crm/leads/import', {
    content,
    skipConflictRows: Boolean(options.skipConflictRows)
  })
}

// 查询当前租户内指定线索的跟进记录，后端会先校验线索归属。
export function fetchTenantLeadFollowRecords(leadId) {
  return request.get(`/api/tenant/crm/leads/${leadId}/follow-records`)
}

// 新增当前租户内指定线索的跟进记录，租户、线索和操作者由后端登录态决定。
export function createTenantLeadFollowRecord(leadId, data) {
  return request.post(`/api/tenant/crm/leads/${leadId}/follow-records`, data)
}

// 查询租户客户列表，支持按客户名称或联系人搜索。
export function fetchTenantCustomers(params = {}) {
  return request.get('/api/tenant/crm/customers', { params })
}

// 分页查询当前租户客户列表，后端会始终使用登录态租户范围。
export function fetchTenantCustomersPage(params = {}) {
  return request.get('/api/tenant/crm/customers/page', { params })
}

// 查询当前租户内客户详情，后端按登录态租户校验客户归属。
export function fetchTenantCustomerDetail(customerId) {
  return request.get(`/api/tenant/crm/customers/${customerId}`)
}

// 查询当前租户内客户时间线，客户可见范围和事件聚合由后端登录态控制。
export function fetchTenantCustomerTimeline(customerId) {
  return request.get(`/api/tenant/crm/customers/${customerId}/timeline`)
}

// 查询当前租户内客户联系人列表，后端会先校验客户归属当前租户。
export function fetchTenantCustomerContacts(customerId) {
  return request.get(`/api/tenant/crm/customers/${customerId}/contacts`)
}

// 导出当前租户内指定客户联系人，后端会先校验客户归属当前租户。
export function exportTenantCustomerContacts(customerId) {
  return request.get(`/api/tenant/crm/customers/${customerId}/contacts/export`)
}

// 导入当前租户内指定客户联系人 CSV，租户和客户范围由后端登录态与路径编号共同限定。
export function importTenantCustomerContacts(customerId, content) {
  return request.post(`/api/tenant/crm/customers/${customerId}/contacts/import`, {
    content
  })
}

// 新增当前租户内客户联系人，客户归属与租户边界由后端登录态校验。
export function createTenantCustomerContact(customerId, data) {
  return request.post(`/api/tenant/crm/customers/${customerId}/contacts`, {
    name: data.name,
    title: data.title || null,
    phone: data.phone || null,
    email: data.email || null,
    primary: Boolean(data.primaryContact)
  })
}

// 编辑当前租户内客户联系人，后端会按登录态租户、客户和联系人编号联合限定更新范围。
export function updateTenantCustomerContact(customerId, contactId, data) {
  return request.patch(`/api/tenant/crm/customers/${customerId}/contacts/${contactId}`, {
    name: data.name,
    title: data.title || null,
    phone: data.phone || null,
    email: data.email || null,
    primary: Boolean(data.primaryContact)
  })
}

// 删除当前租户内客户联系人，后端会按登录态租户、客户和联系人编号联合限定删除范围。
export function deleteTenantCustomerContact(customerId, contactId) {
  return request.delete(`/api/tenant/crm/customers/${customerId}/contacts/${contactId}`)
}

// 新增当前租户客户，客户联系人写入 crm_customer.contact_name。
export function createTenantCustomer(data) {
  return request.post('/api/tenant/crm/customers', data)
}

// 编辑当前租户客户，后端按登录态租户和客户编号限定更新范围。
export function updateTenantCustomer(customerId, data) {
  return request.patch(`/api/tenant/crm/customers/${customerId}`, data)
}

// 删除当前租户客户，后端按登录态租户和客户编号限定删除范围。
export function deleteTenantCustomer(customerId) {
  return request.delete(`/api/tenant/crm/customers/${customerId}`)
}

// 查询当前租户销售商机列表，后端会按套餐和数据权限过滤。
export function fetchTenantOpportunities(params = {}) {
  return request.get('/api/tenant/crm/opportunities', { params })
}

// 创建当前租户销售商机，客户、负责人和租户边界由后端校验。
export function createTenantOpportunity(data) {
  return request.post('/api/tenant/crm/opportunities', data)
}

// 编辑当前租户销售商机，租户、客户和负责人归属由后端按原商机记录控制。
export function updateTenantOpportunity(opportunityId, data) {
  return request.patch(`/api/tenant/crm/opportunities/${opportunityId}`, data)
}

// 推进当前租户销售商机阶段，用于销售漏斗、赢单和输单闭环。
export function updateTenantOpportunityStage(opportunityId, data) {
  return request.patch(`/api/tenant/crm/opportunities/${opportunityId}/stage`, data)
}

// 查询销售工作台摘要，基础版返回漏斗和待办，专业版额外返回团队分析。
export function fetchTenantSalesWorkbench() {
  return request.get('/api/tenant/crm/sales-workbench')
}

// 查询当前租户重点客户视图，后端会按登录态租户和负责人范围过滤。
export function fetchTenantPriorityCustomers() {
  return request.get('/api/tenant/crm/priority-customers')
}

// 为当前可见重点客户生成跟进任务，前端不提交客户编号以避免绕过服务端范围。
export function createPriorityCustomerFollowTasks() {
  return request.post('/api/tenant/crm/priority-customers/follow-tasks', {})
}

// 查询当前租户自动化执行记录，可按规则编码做租户内筛选。
export function fetchTenantAutomationExecutionLogs(params = {}) {
  return request.get('/api/tenant/crm/automation-execution-logs', { params })
}

// 查询当前租户 CRM 工作台设置，提醒阈值和月度销售目标由后端租户上下文决定。
export function fetchTenantCrmSettings() {
  return request.get('/api/tenant/crm/settings')
}

// 更新当前租户 CRM 工作台设置，前端只提交配置值，不传租户编号。
export function updateTenantCrmSettings(data) {
  return request.patch('/api/tenant/crm/settings', {
    staleCustomerDays: data.staleCustomerDays,
    monthlySalesGoalCent: data.monthlySalesGoalCent,
    dueSoonTaskHours: data.dueSoonTaskHours,
    opportunityCloseReminderDays: data.opportunityCloseReminderDays,
    customerPriorityScoreWeight: data.customerPriorityScoreWeight,
    customerUnfollowedScoreWeight: data.customerUnfollowedScoreWeight,
    customerOpportunityScoreWeight: data.customerOpportunityScoreWeight
  })
}

// 查询当前租户成员月度销售目标，租户范围由后端登录态决定。
export function fetchTenantMemberSalesTargets(params = {}) {
  return request.get('/api/tenant/crm/member-sales-targets', {
    params: {
      targetMonth: params.targetMonth
    }
  })
}

// 批量保存当前租户成员月度销售目标，前端不提交租户编号。
export function updateTenantMemberSalesTargets(data) {
  return request.patch('/api/tenant/crm/member-sales-targets', {
    targetMonth: data.targetMonth,
    targets: data.targets
  })
}

// 为长期未跟进客户生成客户来源跟进任务，租户和可见客户范围由后端登录态决定。
export function createStaleCustomerFollowTasks() {
  return request.post('/api/tenant/crm/sales-workbench/stale-customers/follow-tasks', {})
}

// 查询专业版老板看板汇总指标，后端会强制校验专业版看板权益。
export function fetchTenantBossDashboardSummary() {
  return request.get('/api/tenant/crm/boss-dashboard/summary')
}

// 查询专业版老板看板成员排行，普通成员只能看到本人范围。
export function fetchTenantBossDashboardMemberRanking() {
  return request.get('/api/tenant/crm/boss-dashboard/member-ranking')
}

// 查询专业版老板看板转化率统计，租户和负责人范围由后端登录态决定。
export function fetchTenantBossDashboardConversionStats() {
  return request.get('/api/tenant/crm/boss-dashboard/conversion-stats')
}

// 查询专业版老板看板输单原因统计，非专业版会被服务端拒绝。
export function fetchTenantBossDashboardLossReasonStats() {
  return request.get('/api/tenant/crm/boss-dashboard/loss-reasons')
}

// 查询当前租户跟进任务列表，支持 today/overdue/completed 等范围筛选。
export function fetchTenantFollowTasks(params = {}) {
  return request.get('/api/tenant/crm/follow-tasks', { params })
}

// 创建当前租户跟进任务，负责人和租户边界由后端登录态与权限校验。
export function createTenantFollowTask(data) {
  return request.post('/api/tenant/crm/follow-tasks', data)
}

// 完成当前租户跟进任务，任务归属和可操作范围由后端校验。
export function completeTenantFollowTask(taskId, data = {}) {
  return request.patch(`/api/tenant/crm/follow-tasks/${taskId}/complete`, data)
}

// 延期当前租户跟进任务，新的截止时间由后端在租户权限范围内落库。
export function postponeTenantFollowTask(taskId, data) {
  return request.patch(`/api/tenant/crm/follow-tasks/${taskId}/postpone`, data)
}

// 关闭当前租户跟进任务，避免无效待办继续进入今日和逾期统计。
export function closeTenantFollowTask(taskId, data = {}) {
  return request.patch(`/api/tenant/crm/follow-tasks/${taskId}/close`, data)
}

// 重开当前租户跟进任务，重开后重新进入待办队列。
export function reopenTenantFollowTask(taskId, data = {}) {
  return request.patch(`/api/tenant/crm/follow-tasks/${taskId}/reopen`, data)
}

// 导出当前租户客户列表，后端会校验当前套餐是否开通导出权益。
export function exportTenantCustomers() {
  return request.get('/api/tenant/crm/customers/export')
}

// 查询租户可购买套餐。
export function fetchTenantPlans() {
  return request.get('/api/tenant/billing/plans')
}

// 创建当前租户套餐订单。
export function createTenantOrder(data) {
  return request.post('/api/tenant/billing/orders', data)
}

// 创建当前租户订阅的续费订单，续费套餐由后端当前订阅决定，前端只提交支付渠道。
export function createTenantRenewalOrder(data) {
  return request.post('/api/tenant/billing/renewal-orders', data)
}

// 查询当前租户内的账单订单详情，订单号必须归属于登录态租户。
export function fetchTenantBillingOrder(orderNo) {
  return request.get(`/api/tenant/billing/orders/${orderNo}`)
}

// 确认 mock 支付成功，真实走后端订单 paid、订阅续期和回调留痕链路。
export function markTenantOrderPaid(orderNo, data) {
  return request.post(`/api/tenant/billing/orders/${orderNo}/pay-success`, data)
}

// 模拟当前租户套餐订单支付失败。
export function markTenantOrderFailed(orderNo, data) {
  return request.post(`/api/tenant/billing/orders/${orderNo}/pay-failed`, data)
}

// 邀请已存在账号加入当前租户，租户边界、成员容量和审计由后端统一处理。
export function inviteTenantMember(data) {
  return request.post('/api/tenant/members', {
    email: data.email,
    roleCode: data.roleCode
  })
}

// 启用或停用当前租户内成员，成员归属由后端按登录态和路径编号联合校验。
export function updateTenantMemberStatus(memberId, data) {
  return request.patch(`/api/tenant/members/${memberId}/status`, {
    status: data.status
  })
}

// 调整当前租户内成员角色，后端会校验角色白名单并写入审计日志。
export function updateTenantMemberRole(memberId, data) {
  return request.patch(`/api/tenant/members/${memberId}/role`, {
    roleCode: data.roleCode
  })
}
