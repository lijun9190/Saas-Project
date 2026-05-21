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

// 导出当前租户线索列表，后端会校验当前套餐是否开通导出权益。
export function exportTenantLeads() {
  return request.get('/api/tenant/crm/leads/export')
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

// 推进当前租户销售商机阶段，用于销售漏斗、赢单和输单闭环。
export function updateTenantOpportunityStage(opportunityId, data) {
  return request.patch(`/api/tenant/crm/opportunities/${opportunityId}/stage`, data)
}

// 查询销售工作台摘要，基础版返回漏斗和待办，专业版额外返回团队分析。
export function fetchTenantSalesWorkbench() {
  return request.get('/api/tenant/crm/sales-workbench')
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

// 模拟当前租户套餐订单支付失败。
export function markTenantOrderFailed(orderNo, data) {
  return request.post(`/api/tenant/billing/orders/${orderNo}/pay-failed`, data)
}
