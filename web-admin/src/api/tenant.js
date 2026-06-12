import request from './request'
import { pathSegment } from './path'

// 查询租户工作台摘要。
export function fetchTenantCurrent() {
  return request.get('/api/tenant/current')
}

// 查询当前租户正式商用订阅摘要，只展示套餐、权益、用量和到期提醒。
export function fetchTenantCommercialSubscriptionSummary() {
  return request.get('/api/tenant/commercial-subscription/summary')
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

// 查询当前租户可选成员，租户和数据范围由后端登录态决定。
export function fetchTenantSelectableMembers(params = {}) {
  return request.get('/api/tenant/members/selectable', {
    params: {
      scope: params.scope || undefined,
      departmentId: params.departmentId || undefined,
      keyword: params.keyword || undefined,
      limit: params.limit || undefined
    }
  })
}

// 查询当前租户部门列表，用于成员管理页展示团队结构。
export function fetchTenantDepartments() {
  return request.get('/api/tenant/departments')
}

// 查询当前租户可选部门，租户和部门范围由后端登录态决定。
export function fetchTenantSelectableDepartments(params = {}) {
  return request.get('/api/tenant/departments/selectable', {
    params: {
      keyword: params.keyword || undefined,
      limit: params.limit || undefined
    }
  })
}

// 查询当前租户可选 CRM 对象，租户和对象数据范围由后端登录态决定。
export function fetchTenantCrmSelectorOptions(objectType, params = {}) {
  return request.get(`/api/tenant/crm/selectors/${pathSegment(objectType)}`, {
    params: {
      keyword: params.keyword || undefined,
      customerId: params.customerId || undefined,
      ownerUserId: params.ownerUserId || undefined,
      status: params.status || undefined,
      limit: params.limit || undefined
    }
  })
}

// 新增当前租户部门，父部门和租户边界由后端校验。
export function createTenantDepartment(data) {
  return request.post('/api/tenant/departments', {
    departmentName: data.departmentName,
    parentId: data.parentId || null
  })
}

// 调整当前租户成员所属部门，成员和部门归属由后端校验。
export function assignTenantMemberDepartment(memberId, data) {
  return request.patch(`/api/tenant/members/${memberId}/department`, {
    departmentId: data.departmentId || null
  })
}

// 查询当前租户用户的 RBAC 权限摘要。
export function fetchTenantPermissions() {
  return request.get('/api/tenant/permissions/me')
}

// 租户管理员站内提交试点反馈，租户编号由后端登录态决定。
export function submitTenantPilotFeedback(data) {
  return request.post('/api/tenant/pilot-feedback', data)
}

// 查询当前租户试点反馈，后端只返回本租户反馈基础字段。
export function fetchTenantPilotFeedbacks() {
  return request.get('/api/tenant/pilot-feedback')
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

// 查询当前租户可见范围内的疑似重复线索，识别规则可选但租户和负责人范围只由后端决定。
export function fetchTenantLeadDuplicates(params = {}) {
  return request.get('/api/tenant/crm/leads/duplicates', {
    params: {
      duplicateRule: params.duplicateRule || undefined
    }
  })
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

// 查询当前租户 Campaign 列表，租户、角色和负责人范围由后端登录态控制。
export function fetchTenantCampaigns(params = {}) {
  return request.get('/api/tenant/crm/campaigns', {
    params: {
      keyword: params.keyword || undefined,
      status: params.status || undefined,
      ownerUserId: params.ownerUserId || undefined,
      source: params.source || undefined,
      channel: params.channel || undefined,
      startAt: params.startAt || undefined,
      endAt: params.endAt || undefined
    }
  })
}

// 查询当前租户可选 Campaign，下拉结果只返回后端确认可见的启用活动。
export function fetchTenantCampaignOptions(params = {}) {
  return request.get('/api/tenant/crm/campaigns/options', {
    params: {
      keyword: params.keyword || undefined
    }
  })
}

// 查询当前租户 Campaign 详情，后端按租户和负责人范围二次校验。
export function fetchTenantCampaignDetail(campaignId) {
  return request.get(`/api/tenant/crm/campaigns/${campaignId}`)
}

// 创建当前租户 Campaign，租户和创建人均由后端登录态写入。
export function createTenantCampaign(data) {
  return request.post('/api/tenant/crm/campaigns', campaignPayload(data))
}

// 更新当前租户 Campaign，前端只提交业务字段，不提交租户编号。
export function updateTenantCampaign(campaignId, data) {
  return request.put(`/api/tenant/crm/campaigns/${campaignId}`, campaignPayload(data))
}

// 启用或停用当前租户 Campaign，状态白名单由后端校验。
export function updateTenantCampaignStatus(campaignId, data) {
  return request.patch(`/api/tenant/crm/campaigns/${campaignId}/status`, {
    status: data.status
  })
}

// 构造 Campaign 写入载荷，显式排除 tenantId，避免前端成为租户边界来源。
function campaignPayload(data = {}) {
  return {
    campaignCode: data.campaignCode,
    campaignName: data.campaignName,
    source: data.source || null,
    channel: data.channel || null,
    batchCode: data.batchCode || null,
    ownerUserId: data.ownerUserId || null,
    budgetCent: data.budgetCent || 0,
    budgetType: data.budgetType || 'manual',
    startAt: data.startAt || null,
    endAt: data.endAt || null,
    remark: data.remark || null
  }
}

// 新增当前租户线索，租户和负责人由后端登录态决定，前端只提交线索业务字段。
export function createTenantLead(data) {
  return request.post('/api/tenant/crm/leads', leadPayload(data))
}

// 更新当前租户线索基础信息和未转化状态，租户归属与可见范围由后端校验。
export function updateTenantLead(leadId, data) {
  return request.put(`/api/tenant/crm/leads/${leadId}`, leadPayload(data, true))
}

// 构造线索写入载荷，结构化 Campaign 和培育字段允许提交，但租户与负责人永远由后端登录态决定。
function leadPayload(data = {}, includeStatus = false) {
  const payload = {
    name: data.name,
    source: data.source,
    phone: data.phone || null,
    email: data.email || null
  }
  if (includeStatus) {
    payload.status = data.status || undefined
  }
  [
    'channel',
    'campaign',
    'utmSource',
    'utmMedium',
    'utmCampaign',
    'utmContent',
    'utmTerm',
    'campaignId',
    'nurtureStage',
    'leadScore',
    'slaDeadlineAt',
    'firstResponseAt',
    'invalidReason'
  ].forEach((key) => {
    if (data[key] !== undefined && data[key] !== null && data[key] !== '') {
      payload[key] = data[key]
    }
  })
  return payload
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

// 查询当前租户区域、队列和分配规则影响总览，租户边界由后端登录态决定。
export function fetchTenantAssignmentConfigOverview(params = {}) {
  return request.get('/api/tenant/crm/assignment-config/overview', {
    params: {
      objectScope: params.objectScope || undefined,
      queueId: params.queueId || undefined
    }
  })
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

// 导入当前租户线索 CSV，字段映射只描述 CSV 列名到业务字段的对应关系，租户和负责人由后端生成。
export function previewTenantLeadImport(content, options = {}) {
  const payload = { content }
  if (options.fieldMapping) {
    payload.fieldMapping = options.fieldMapping
  }
  return request.post('/api/tenant/crm/leads/import/preview', payload)
}

// 确认导入当前租户线索 CSV，前端只提交内容、冲突处理和字段映射，不允许指定租户或负责人。
export function importTenantLeads(content, options = {}) {
  const payload = {
    content,
    skipConflictRows: Boolean(options.skipConflictRows)
  }
  if (options.fieldMapping) {
    payload.fieldMapping = options.fieldMapping
  }
  return request.post('/api/tenant/crm/leads/import', payload)
}

// 查询当前租户公开线索表单配置。
export function fetchTenantLeadForms() {
  return request.get('/api/tenant/crm/lead-forms')
}

// 创建当前租户公开线索表单，form key 由后端生成。
export function createTenantLeadForm(data) {
  return request.post('/api/tenant/crm/lead-forms', {
    defaultSource: data.defaultSource,
    ownerStrategy: data.ownerStrategy,
    defaultOwnerUserId: data.defaultOwnerUserId || null
  })
}

// 启用或停用当前租户公开线索表单。
export function updateTenantLeadFormStatus(formId, data) {
  return request.patch(`/api/tenant/crm/lead-forms/${formId}/status`, {
    status: data.status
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

// 新增当前租户标签，标签名称唯一性由后端按租户校验。
export function createTenantTag(data) {
  return request.post('/api/tenant/crm/tags', {
    tagName: data.tagName,
    color: data.color || null
  })
}

// 为客户、线索或商机绑定标签，租户和操作者由后端登录态确定。
export function bindTenantObjectTags(data) {
  return request.post('/api/tenant/crm/tags/bind', {
    objectType: data.objectType,
    objectId: data.objectId,
    tagIds: data.tagIds || []
  })
}

// 按标签查询当前租户内指定对象类型的业务对象编号。
export function fetchTenantObjectIdsByTag(tagId, objectType) {
  return request.get(`/api/tenant/crm/tags/${tagId}/objects`, { params: { objectType } })
}

// 软删除当前租户标签，不删除客户、线索或商机业务对象。
export function deleteTenantTag(tagId) {
  return request.delete(`/api/tenant/crm/tags/${tagId}`)
}

// 保存当前用户列表视图偏好，筛选条件和列配置只影响本人。
export function saveTenantViewPreference(data) {
  return request.post('/api/tenant/crm/view-preferences', {
    objectType: data.objectType,
    viewName: data.viewName,
    filterConfig: data.filterConfig || null,
    columnConfig: data.columnConfig || null,
    sortConfig: data.sortConfig || null,
    columnWidthConfig: data.columnWidthConfig || null,
    shared: Boolean(data.shared)
  })
}

// 查询当前用户保存的视图偏好，后端按登录态用户隔离。
export function fetchTenantViewPreferences(params = {}) {
  return request.get('/api/tenant/crm/view-preferences', { params })
}

// 批量更新当前租户客户负责人，后端逐条返回成功和失败原因。
export function batchAssignTenantCustomers(data) {
  return request.post('/api/tenant/crm/customers/batch-assign', {
    customerIds: data.customerIds || [],
    ownerUserId: data.ownerUserId
  })
}

// 查询当前租户疑似重复客户，重复规则只作为服务端白名单输入。
export function fetchTenantCustomerDuplicates(params = {}) {
  return request.get('/api/tenant/crm/customers/duplicates', {
    params: {
      duplicateRule: params.duplicateRule || undefined
    }
  })
}

// 合并当前租户重复客户，租户、操作者和权限由后端登录态决定。
export function mergeTenantCustomers(data) {
  return request.post('/api/tenant/crm/customers/merge', {
    masterCustomerId: data.masterCustomerId,
    mergedCustomerIds: data.mergedCustomerIds || [],
    duplicateType: data.duplicateType || 'name'
  })
}

// 批量更新当前租户线索状态，后端逐条校验租户归属。
export function batchUpdateTenantLeadStatus(data) {
  return request.post('/api/tenant/crm/leads/batch-status', {
    leadIds: data.leadIds || [],
    status: data.status
  })
}

// 将对象放入当前租户回收站，业务对象本身不做物理删除。
export function moveTenantObjectToRecycleBin(data) {
  return request.post('/api/tenant/crm/recycle-bin', {
    objectType: data.objectType,
    objectId: data.objectId,
    snapshotJson: data.snapshotJson || null
  })
}

// 查询当前租户回收站记录，后端返回安全摘要、影响范围和恢复状态。
export function fetchTenantRecycleBinRecords() {
  return request.get('/api/tenant/crm/recycle-bin')
}

// 恢复当前租户回收站记录，后端会重建真实业务对象并记录操作者。
export function restoreTenantRecycleBinRecord(recordId) {
  return request.patch(`/api/tenant/crm/recycle-bin/${recordId}/restore`, {})
}

// 分页查询当前租户客户列表，后端会始终使用登录态租户范围。
export function fetchTenantCustomersPage(params = {}) {
  return request.get('/api/tenant/crm/customers/page', { params })
}

// 查询当前租户内客户详情，后端按登录态租户校验客户归属。
export function fetchTenantCustomerDetail(customerId) {
  return request.get(`/api/tenant/crm/customers/${customerId}`)
}

// 查询业务对象附件，客户、合同、工单和拜访资料统一使用该入口。
export function fetchTenantAttachments(objectType, objectId) {
  return request.get(`/api/tenant/crm/${pathSegment(objectType)}/${pathSegment(objectId)}/attachments`)
}

// 上传业务对象附件，前端使用 multipart 文件流，不把文件字节数组放入 JSON。
export function uploadTenantAttachment(objectType, objectId, data) {
  const formData = new FormData()
  formData.append('file', data.file)
  return request.post(`/api/tenant/crm/${pathSegment(objectType)}/${pathSegment(objectId)}/attachments`, formData)
}

// 下载业务对象附件，后端直接返回二进制流，前端按 blob 处理。
export function downloadTenantAttachment(objectType, objectId, attachmentId) {
  return request.get(`/api/tenant/crm/${pathSegment(objectType)}/${pathSegment(objectId)}/attachments/${pathSegment(attachmentId)}/download`, {
    responseType: 'blob'
  })
}

// 软删除业务对象附件，物理文件由后端后续清理流程统一处理。
export function deleteTenantAttachment(objectType, objectId, attachmentId) {
  return request.delete(`/api/tenant/crm/${pathSegment(objectType)}/${pathSegment(objectId)}/attachments/${pathSegment(attachmentId)}`)
}

// 查询业务对象协作人，租户和可见边界由后端登录态控制。
export function listTenantObjectSharings(objectType, objectId) {
  return request.get(`/api/tenant/crm/${pathSegment(objectType)}/${pathSegment(objectId)}/sharings`)
}

// 新增业务对象协作人，前端只提交协作成员和权限枚举。
export function addTenantObjectSharing(objectType, objectId, data) {
  return request.post(`/api/tenant/crm/${pathSegment(objectType)}/${pathSegment(objectId)}/sharings`, {
    sharedUserId: data.sharedUserId,
    permission: data.permission || 'read'
  })
}

// 移除业务对象协作人，后端采用停用方式保留审计历史。
export function removeTenantObjectSharing(objectType, objectId, sharingId) {
  return request.delete(`/api/tenant/crm/${pathSegment(objectType)}/${pathSegment(objectId)}/sharings/${pathSegment(sharingId)}`)
}

// 查询当前客户集团层级，返回上级、下级和同集团客户。
export function fetchTenantCustomerHierarchy(customerId) {
  return request.get(`/api/tenant/crm/customers/${customerId}/hierarchy`)
}

// 查询当前客户所在集团的经营汇总。
export function fetchTenantCustomerGroupSummary(customerId) {
  return request.get(`/api/tenant/crm/customers/${customerId}/group-summary`)
}

// 查询当前客户关系图谱。
export function fetchTenantCustomerRelationships(customerId) {
  return request.get(`/api/tenant/crm/customers/${customerId}/relationships`)
}

// 创建当前租户客户关系，关系两端客户由后端校验。
export function createTenantCustomerRelationship(data) {
  return request.post('/api/tenant/crm/customers/relationships', data)
}

// 预览客户层级和关系 CSV 导入，后端返回错误行但不写入。
export function previewTenantCustomerRelationshipImport(content) {
  return request.post('/api/tenant/crm/customers/relationship-import/preview', { content })
}

// 确认导入客户关系 CSV，导入成功后由后端写入审计。
export function importTenantCustomerRelationships(content) {
  return request.post('/api/tenant/crm/customers/relationship-import', { content })
}

// 下载客户关系导入错误 CSV。
export function downloadTenantCustomerRelationshipImportErrors(content) {
  return request.post('/api/tenant/crm/customers/relationship-import/errors/download', { content })
}

// 查询当前客户联系人决策链关系。
export function fetchTenantContactRelationships(customerId) {
  return request.get(`/api/tenant/crm/customers/${customerId}/contact-relationships`)
}

// 创建当前客户联系人决策链关系。
export function createTenantContactRelationship(customerId, data) {
  return request.post(`/api/tenant/crm/customers/${customerId}/contact-relationships`, data)
}

// 修改当前客户联系人决策链关系，关系对象和两端联系人由后端校验。
export function updateTenantContactRelationship(customerId, relationshipId, data) {
  return request.patch(`/api/tenant/crm/customers/${customerId}/contact-relationships/${relationshipId}`, data)
}

// 查询当前租户内客户时间线，客户可见范围和事件聚合由后端登录态控制。
export function fetchTenantCustomerTimeline(customerId) {
  return request.get(`/api/tenant/crm/customers/${customerId}/timeline`)
}

// 查询当前租户内客户沟通记录，客户可见范围由后端登录态控制。
export function fetchTenantCustomerCommunications(customerId) {
  return request.get(`/api/tenant/crm/customers/${customerId}/communications`)
}

// 新增当前租户内客户沟通记录，租户和客户归属由后端登录态与路径共同限定。
export function createTenantCustomerCommunication(customerId, data) {
  return request.post(`/api/tenant/crm/customers/${customerId}/communications`, {
    communicationType: data.communicationType,
    content: data.content,
    communicatedAt: data.communicatedAt || null
  })
}

// 查询当前租户内客户业务记录，客户可见范围由后端登录态控制。
export function fetchTenantCustomerBusinessRecords(customerId) {
  return request.get(`/api/tenant/crm/customers/${customerId}/business-records`)
}

// 新增当前租户内客户业务记录，关联商机会由后端校验必须属于当前客户。
export function createTenantCustomerBusinessRecord(customerId, data) {
  return request.post(`/api/tenant/crm/customers/${customerId}/business-records`, data)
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
  return request.post(`/api/tenant/crm/customers/${customerId}/contacts`, tenantCustomerContactPayload(data))
}

function tenantCustomerContactPayload(data) {
  const payload = {
    name: data.name,
    title: data.title || null,
    phone: data.phone || null,
    email: data.email || null,
    primary: Boolean(data.primaryContact)
  }
  if (data.decisionRole) {
    payload.decisionRole = data.decisionRole
  }
  if (data.decisionRelation) {
    payload.decisionRelation = data.decisionRelation
  }
  if (data.influenceLevel) {
    payload.influenceLevel = data.influenceLevel
  }
  if (data.keyContact !== undefined) {
    payload.keyContact = Boolean(data.keyContact)
  }
  if (data.department) {
    payload.department = data.department
  }
  if (data.remark) {
    payload.remark = data.remark
  }
  return payload
}

// 编辑当前租户内客户联系人，后端会按登录态租户、客户和联系人编号联合限定更新范围。
export function updateTenantCustomerContact(customerId, contactId, data) {
  return request.patch(`/api/tenant/crm/customers/${customerId}/contacts/${contactId}`, tenantCustomerContactPayload(data))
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

// 转移当前租户客户负责人，后端会记录转出人、接收人、操作人和转移原因。
export function transferTenantCustomer(customerId, data) {
  return request.post(`/api/tenant/crm/customers/${customerId}/transfer`, {
    toOwnerUserId: data.toOwnerUserId,
    reason: data.reason
  })
}

// 删除当前租户客户，后端按登录态租户和客户编号限定删除范围。
export function deleteTenantCustomer(customerId) {
  return request.delete(`/api/tenant/crm/customers/${customerId}`)
}

// 查询当前租户销售商机列表，后端会按套餐和数据权限过滤。
export function fetchTenantOpportunities(params = {}) {
  return request.get('/api/tenant/crm/opportunities', { params })
}

// 查询当前租户销售商机看板，管道、阶段和负责人范围由后端按登录态收敛。
export function fetchTenantOpportunityKanban(params = {}) {
  return request.get('/api/tenant/crm/opportunities/kanban', { params })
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

// 批量分配当前租户销售商机负责人，后端逐条校验租户和数据范围。
export function bulkAssignTenantOpportunities(data) {
  return request.patch('/api/tenant/crm/opportunities/bulk/assign', {
    opportunityIds: data.opportunityIds || [],
    ownerUserId: data.ownerUserId
  })
}

// 批量调整当前租户销售商机阶段，阶段历史和审计由后端写入。
export function bulkChangeTenantOpportunityStage(data) {
  return request.patch('/api/tenant/crm/opportunities/bulk/stage', {
    opportunityIds: data.opportunityIds || [],
    stage: data.stage,
    lossReason: data.lossReason || null,
    lostCompetitor: data.lostCompetitor || null,
    lostReview: data.lostReview || null,
    lostNextStep: data.lostNextStep || null,
    closeReason: data.closeReason || null,
    closeCompetitor: data.closeCompetitor || null,
    closeReview: data.closeReview || null,
    closeNextStep: data.closeNextStep || null,
    expectedCloseDate: data.expectedCloseDate || null,
    nextFollowAt: data.nextFollowAt || null
  })
}

// 批量关闭当前租户无效商机，无效关闭仍按输单复盘口径提交。
export function bulkCloseInvalidTenantOpportunities(data) {
  return request.patch('/api/tenant/crm/opportunities/bulk/invalid', {
    opportunityIds: data.opportunityIds || [],
    lossReason: data.lossReason || '无效商机',
    lostCompetitor: data.lostCompetitor || null,
    lostReview: data.lostReview || null,
    lostNextStep: data.lostNextStep || null,
    closeReason: data.closeReason || data.lossReason || '无效商机',
    closeCompetitor: data.closeCompetitor || data.lostCompetitor || null,
    closeReview: data.closeReview || data.lostReview || null,
    closeNextStep: data.closeNextStep || data.lostNextStep || null
  })
}

// 查询当前租户产品目录，支持按 active/inactive 状态筛选。
export function fetchTenantProducts(params = {}) {
  return request.get('/api/tenant/crm/products', { params })
}

// 新增当前租户产品或服务，租户和操作者由后端登录态决定。
export function createTenantProduct(data) {
  return request.post('/api/tenant/crm/products', {
    name: data.name,
    productCode: data.productCode,
    productType: data.productType || 'service',
    standardPriceCent: data.standardPriceCent || 0,
    unit: data.unit || null,
    description: data.description || null,
    effectiveDate: data.effectiveDate || null,
    priceChangeReason: data.priceChangeReason || null,
    bundleItems: data.bundleItems || []
  })
}

// 启用或停用当前租户产品，历史商机和报价继续保留快照。
export function updateTenantProductStatus(productId, data) {
  return request.patch(`/api/tenant/crm/products/${productId}/status`, {
    status: typeof data === 'string' ? data : data.status
  })
}

// 查询当前租户商机产品明细，服务端按商机归属限制租户边界。
export function fetchTenantOpportunityLineItems(opportunityId) {
  return request.get(`/api/tenant/crm/opportunities/${opportunityId}/line-items`)
}

// 保存当前租户商机产品明细，金额汇总由服务端重新计算。
export function saveTenantOpportunityLineItems(opportunityId, items) {
  return request.post(`/api/tenant/crm/opportunities/${opportunityId}/line-items`, {
    items
  })
}

// 查询当前租户商机报价单列表。
export function fetchTenantQuotes(opportunityId) {
  return request.get(`/api/tenant/crm/opportunities/${opportunityId}/quotes`)
}

// 从当前租户商机生成报价草稿。
export function createTenantQuoteFromOpportunity(opportunityId, data = {}) {
  return request.post(`/api/tenant/crm/opportunities/${opportunityId}/quotes`, data)
}

// 基于当前租户已有报价复制修订，新版本保留来源明细快照。
export function reviseTenantQuote(quoteId, data = {}) {
  return request.post(`/api/tenant/crm/quotes/${quoteId}/revisions`, data)
}

// 更新当前租户报价单状态。
export function updateTenantQuoteStatus(quoteId, data) {
  return request.patch(`/api/tenant/crm/quotes/${quoteId}/status`, {
    status: typeof data === 'string' ? data : data.status
  })
}

// 查询当前租户客户合同记录。
export function fetchTenantContracts(customerId) {
  return request.get(`/api/tenant/crm/customers/${customerId}/contracts`)
}

// 从当前租户赢单商机生成合同记录。
export function createTenantContractFromOpportunity(opportunityId, data = {}) {
  return request.post(`/api/tenant/crm/opportunities/${opportunityId}/contracts`, data)
}

// 基于当前租户合同创建变更或续签版本。
export function createTenantContractVersion(contractId, data = {}) {
  return request.post(`/api/tenant/crm/contracts/${contractId}/versions`, data)
}

// 更新当前租户合同状态。
export function updateTenantContractStatus(contractId, data) {
  const body = typeof data === 'string' ? { status: data } : (data || {})
  return request.patch(`/api/tenant/crm/contracts/${contractId}/status`, {
    status: body.status,
    voidReason: body.voidReason,
    terminateReason: body.terminateReason,
    changeReason: body.changeReason
  })
}

// 查询当前租户审批中心，scope 用于切换待我审批、我发起和已完成列表。
export function fetchTenantApprovals(params = {}) {
  return request.get('/api/tenant/crm/approvals', { params })
}

// 通过当前租户审批实例，审批编号和租户范围由后端联合校验。
export function approveTenantApproval(approvalId, data = {}) {
  return request.post(`/api/tenant/crm/approvals/${approvalId}/approve`, {
    comment: data.comment || ''
  })
}

// 拒绝当前租户审批实例，拒绝原因只作为内部审批留痕。
export function rejectTenantApproval(approvalId, data = {}) {
  return request.post(`/api/tenant/crm/approvals/${approvalId}/reject`, {
    comment: data.comment || ''
  })
}

// 撤回本人发起的当前租户审批实例，后端校验发起人和待审批状态。
export function withdrawTenantApproval(approvalId, data = {}) {
  return request.post(`/api/tenant/crm/approvals/${approvalId}/withdraw`, {
    comment: data.comment || ''
  })
}

// 查询当前客户工单列表，后端按登录态租户和客户编号限定范围。
export function fetchTenantCustomerTickets(customerId) {
  return request.get(`/api/tenant/crm/customers/${customerId}/tickets`)
}

// 查询工单详情，后端按工单真实客户重新校验当前登录用户的数据范围。
export function fetchTenantTicketDetail(ticketId) {
  return request.get(`/api/tenant/crm/tickets/${ticketId}`)
}

// 查询工单处理记录，前端不传客户编号以避免路径参数与工单真实归属不一致。
export function fetchTenantTicketRecords(ticketId) {
  return request.get(`/api/tenant/crm/tickets/${ticketId}/records`)
}

// 创建当前租户客户工单，前端不提交租户编号，避免绕过服务端隔离。
export function createTenantTicket(data) {
  return request.post('/api/tenant/crm/tickets', {
    customerId: data.customerId,
    contactId: data.contactId || null,
    title: data.title,
    issueType: data.issueType || 'service',
    priority: data.priority || 'normal',
    ownerUserId: data.ownerUserId || null,
    resolveDueAt: data.resolveDueAt || null,
    source: data.source || 'manual'
  })
}

// 更新当前租户工单状态，服务端负责写入流转记录和审计。
export function updateTenantTicketStatus(ticketId, data) {
  return request.patch(`/api/tenant/crm/tickets/${ticketId}/status`, {
    status: typeof data === 'string' ? data : data.status,
    content: data.content || ''
  })
}

// 查询当前客户成功回访列表，客户编号和租户范围由后端联合校验。
export function fetchTenantCustomerSuccessVisits(customerId) {
  return request.get(`/api/tenant/crm/customers/${customerId}/success-visits`)
}

// 创建站内客户成功回访记录，前端不提交租户编号且不承诺外部问卷触达。
export function createTenantCustomerSuccessVisit(data) {
  return request.post('/api/tenant/crm/customer-success/visits', {
    customerId: data.customerId,
    targetType: data.targetType || 'customer',
    targetId: data.targetId || data.customerId,
    satisfactionScore: data.satisfactionScore,
    issueSummary: data.issueSummary,
    nextAction: data.nextAction,
    visitorUserId: data.visitorUserId || null,
    visitedAt: data.visitedAt || null
  })
}

// 查询客户成功看板，筛选只用于收敛当前用户可见的站内数据。
export function fetchTenantCustomerSuccessDashboard(params = {}) {
  return request.get('/api/tenant/crm/customer-success/dashboard', { params })
}

// 查询客户成功工作台聚合数据，筛选只缩小当前登录人可见范围。
export function fetchTenantCustomerSuccessWorkbench(params = {}) {
  return request.get('/api/tenant/crm/customer-success/workbench', {
    params: {
      ownerUserId: params.ownerUserId || undefined,
      riskLevel: params.riskLevel || undefined,
      expireWindowDays: params.expireWindowDays || undefined
    }
  })
}

// 标记续约风险处理状态，客户编号和风险窗口由后端按当前租户校验。
export function markTenantRenewalRiskStatus(data) {
  return request.patch('/api/tenant/crm/renewal-risks/status', {
    customerId: data.customerId,
    riskWindowKey: data.riskWindowKey,
    status: data.status,
    remark: data.remark || ''
  })
}

// 查询客户成功经营指标，口径说明由后端随指标一起返回。
export function fetchTenantCustomerSuccessMetrics(params = {}) {
  return request.get('/api/tenant/crm/customer-success/metrics', {
    params: {
      ownerUserId: params.ownerUserId || undefined,
      riskLevel: params.riskLevel || undefined,
      expireWindowDays: params.expireWindowDays || undefined
    }
  })
}

// 查询租户 CRM 对象布局配置。
export function fetchTenantObjectLayouts(params = {}) {
  return request.get('/api/tenant/crm/object-layouts', { params })
}

// 保存租户 CRM 对象布局配置，普通成员权限由后端控制。
export function saveTenantObjectLayout(data) {
  return request.post('/api/tenant/crm/object-layouts', data)
}

// 查询租户 CRM 字段必填和显隐规则。
export function fetchTenantFieldRules(params = {}) {
  return request.get('/api/tenant/crm/field-rules', { params })
}

// 保存租户 CRM 字段规则，后端写入接口会执行必填校验。
export function saveTenantFieldRule(data) {
  return request.post('/api/tenant/crm/field-rules', data)
}

// 查询当前租户自动编号规则，未配置对象由后端返回平台默认规则。
export function fetchTenantNumberingRules() {
  return request.get('/api/tenant/crm/numbering-rules')
}

// 保存当前租户自动编号规则，前端不提交租户编号。
export function saveTenantNumberingRule(data) {
  return request.post('/api/tenant/crm/numbering-rules', {
    objectType: data.objectType,
    prefix: data.prefix,
    datePattern: data.datePattern,
    sequenceValue: data.sequenceValue,
    minWidth: data.minWidth,
    enabled: data.enabled !== false
  })
}

// 查询预置行业模板，模板只包含站内 CRM 配置示例。
export function fetchTenantIndustryTemplates() {
  return request.get('/api/tenant/crm/industry-templates')
}

// 套用行业模板，套用动作写入租户审计。
export function applyTenantIndustryTemplate(data) {
  return request.post('/api/tenant/crm/industry-templates/apply', data)
}

// 查询租户业务配置中心基础配置，平台默认配置只读展示。
export function fetchTenantBusinessConfigs(params = {}) {
  return request.get('/api/tenant/crm/business-configs', { params })
}

// 查询业务化配置中心元数据，用于渲染配置分组、控件类型、权限和安全边界。
export function fetchTenantBusinessConfigMetadata() {
  return request.get('/api/tenant/crm/business-config-metadata')
}

// 保存当前租户覆盖配置，租户范围由后端登录态决定。
export function saveTenantBusinessConfig(data) {
  return request.post('/api/tenant/crm/business-configs', {
    configCategory: data.configCategory,
    configKey: data.configKey,
    configValue: data.configValue,
    enabled: data.enabled !== false
  })
}

// 恢复单项配置为平台默认值，后端会写入高风险配置审计。
export function restoreTenantBusinessConfigDefault(data) {
  return request.post('/api/tenant/crm/business-configs/restore-default', {
    configCategory: data.configCategory,
    configKey: data.configKey,
    reason: data.reason
  })
}

// 查询当前租户初始化状态，用于配置中心和租户设置页展示。
export function fetchTenantInitializationStatus() {
  return request.get('/api/tenant/crm/initialization/status')
}

// 查询平台默认初始化模板，租户侧只用于查看继承结果。
export function fetchTenantInitializationTemplate() {
  return request.get('/api/tenant/crm/initialization-template')
}

// 手动应用平台默认模板，后端保证幂等且不覆盖租户覆盖配置。
export function applyTenantInitialization(data = {}) {
  return request.post('/api/tenant/crm/initialization/apply', {
    reason: data.reason
  })
}

// 查询单项配置历史，按配置分类和配置键过滤。
export function fetchTenantConfigHistory(params = {}) {
  return request.get('/api/tenant/crm/config-history', { params })
}

// 查询恢复默认值影响范围，前端确认前展示。
export function fetchTenantConfigImpact(params = {}) {
  return request.get('/api/tenant/crm/config-impact', { params })
}

// 查询当前租户受控业务规则，后端返回默认值、范围和说明。
export function fetchTenantBusinessRules() {
  return request.get('/api/tenant/crm/business-rules')
}

// 保存当前租户受控业务规则，规则值只影响后续计算。
export function saveTenantBusinessRule(data) {
  return request.post('/api/tenant/crm/business-rules', {
    ruleKey: data.ruleKey,
    ruleValue: data.ruleValue
  })
}

// 查询当前租户业务字典配置，缺失时回退平台默认项。
export function fetchTenantDictionaryConfigs(params = {}) {
  return request.get('/api/tenant/crm/dictionary-configs', { params })
}

// 保存当前租户业务字典项，删除语义由后端统一收敛为停用。
export function saveTenantDictionaryConfig(data) {
  return request.post('/api/tenant/crm/dictionary-configs', {
    dictionaryType: data.dictionaryType,
    itemCode: data.itemCode,
    itemName: data.itemName,
    sortOrder: data.sortOrder,
    enabled: data.enabled !== false
  })
}

// 启用或停用当前租户字典项，保留历史业务含义。
export function updateTenantDictionaryConfigStatus(itemCode, data) {
  return request.patch(`/api/tenant/crm/dictionary-configs/${pathSegment(itemCode)}/status`, {
    dictionaryType: data.dictionaryType,
    enabled: data.enabled !== false
  })
}

// 查询当前租户阶段配置。
export function fetchTenantStageConfigs(params = {}) {
  return request.get('/api/tenant/crm/stage-configs', { params })
}

// 保存当前租户阶段配置，阶段分组和类型由服务端白名单校验。
export function saveTenantStageConfig(data) {
  return request.post('/api/tenant/crm/stage-configs', {
    stageGroup: data.stageGroup,
    stageCode: data.stageCode,
    stageName: data.stageName,
    stageType: data.stageType,
    sortOrder: data.sortOrder,
    defaultStage: Boolean(data.defaultStage),
    enabled: data.enabled !== false
  })
}

// 启用或停用阶段，默认阶段仍被依赖时后端会拒绝。
export function updateTenantStageConfigStatus(stageCode, data) {
  return request.patch(`/api/tenant/crm/stage-configs/${pathSegment(stageCode)}/status`, {
    stageGroup: data.stageGroup,
    enabled: data.enabled !== false,
    activeDependencyCount: data.activeDependencyCount || 0
  })
}

// 查询当前租户列表字段显示配置。
export function fetchTenantFieldConfigs(params = {}) {
  return request.get('/api/tenant/crm/field-configs', { params })
}

// 保存列表字段显示配置，只提交后端白名单字段编码。
export function saveTenantListFieldConfigs(data) {
  return request.post('/api/tenant/crm/field-configs/list-fields', {
    objectType: data.objectType,
    scope: data.scope || 'tenant',
    fields: data.fields || []
  })
}

// 查询当前租户即将到期合同，销售工作台用来生成续约提醒和续约商机。
export function fetchTenantExpiringContracts() {
  return request.get('/api/tenant/crm/contracts/expiring')
}

// 为当前可见范围内即将到期合同生成续约跟进任务，合同范围由后端登录态控制。
export function createTenantContractRenewalTasks() {
  return request.post('/api/tenant/crm/contracts/renewal-tasks', {})
}

// 从当前租户合同生成续约商机，合同归属和可见范围由服务端校验。
export function createTenantRenewalOpportunity(contractId) {
  return request.post(`/api/tenant/crm/contracts/${contractId}/renewal-opportunity`, {})
}

// 预览客户、联系人或商机 CSV 导入，预检只返回摘要和逐行错误，不写入业务数据。
export function previewTenantCrmImport(data) {
  return request.post('/api/tenant/crm/import/preview', data)
}

// 查询当前租户导入中心受控模板，模板字段由后端白名单和租户配置共同生成。
export function fetchTenantImportTemplates() {
  return request.get('/api/tenant/crm/import/templates')
}

// 预检当前租户导入中心 CSV 内容，前端只提交对象类型、内容和字段映射。
export function previewTenantImportCsv(data) {
  return request.post('/api/tenant/crm/import/preview-csv', {
    objectType: data.objectType,
    content: data.content,
    fileName: data.fileName,
    fieldMapping: data.fieldMapping || {}
  })
}

// 下载指定导入任务的脱敏错误报告，后端按任务租户边界校验。
export function downloadTenantImportErrorReport(jobId) {
  return request.get(`/api/tenant/crm/import/jobs/${jobId}/error-report`)
}

// 基于失败导入任务创建重试任务，修正文件仍需重新走预检流程。
export function retryTenantImportJob(jobId, data = {}) {
  return request.post(`/api/tenant/crm/import/jobs/${jobId}/retry`, data)
}

// 执行预检通过的导入任务，任务归属、状态流转和写入权限由后端统一校验。
export function executeTenantImportJob(jobId, data = {}) {
  return request.post(`/api/tenant/crm/import/jobs/${jobId}/execute`, data)
}

// 查询当前租户导入批次详情，用于展示写入影响和操作者审计信息。
export function fetchTenantImportJobDetail(jobId) {
  return request.get(`/api/tenant/crm/import/jobs/${jobId}`)
}

// 从已持久化导入结果幂等补生成数据质量任务。
export function generateTenantImportQualityTasks(jobId) {
  return request.post(`/api/tenant/crm/import/jobs/${jobId}/quality-tasks/generate`, {})
}

// 查询指定导入任务的数据质量任务，筛选条件不包含租户编号。
export function fetchTenantImportQualityTasks(jobId, params = {}) {
  return request.get(`/api/tenant/crm/import/jobs/${jobId}/quality-tasks`, {
    params: {
      status: params.status || undefined,
      issueType: params.issueType || undefined
    }
  })
}

// 更新导入数据质量任务处理状态，后端负责校验任务租户归属。
export function updateTenantImportQualityTaskStatus(taskId, status) {
  return request.patch(`/api/tenant/crm/import/quality-tasks/${taskId}/status`, { status })
}

// 预览当前导入批次的可回滚范围，只返回影响评估，不执行真实回滚动作。
export function previewTenantImportRollback(jobId) {
  return request.post(`/api/tenant/crm/import/jobs/${jobId}/rollback-preview`, {})
}

// 执行当前导入批次的受控回滚，确认载荷只包含最近一次预览摘要。
export function executeTenantImportRollback(jobId, data = {}) {
  return request.post(`/api/tenant/crm/import/jobs/${jobId}/rollback`, data)
}

// 查询当前租户指定对象类型的导入字段映射模板。
export function fetchTenantImportMappingTemplates(params = {}) {
  return request.get('/api/tenant/crm/import-mapping-templates', { params })
}

// 保存当前租户导入字段映射模板，模板内容由后端按对象类型白名单使用。
export function saveTenantImportMappingTemplate(data) {
  return request.post('/api/tenant/crm/import-mapping-templates', data)
}

// 下载导入预览产生的错误行 CSV，便于运营修正源文件后再次预览。
export function downloadTenantImportErrors(data) {
  return request.post('/api/tenant/crm/import/errors/download', data)
}

// 批量清洗当前租户客户联系方式、空白字符和重复标签，客户范围由后端逐条校验。
export function batchCleanTenantCustomers(data) {
  return request.post('/api/tenant/crm/customers/batch-clean', data)
}

// 查询当前租户销售流程配置，商机阶段和输单原因由后端租户配置决定。
export function fetchTenantSalesProcess() {
  return request.get('/api/tenant/crm/sales-process')
}

// 更新当前租户销售流程配置，前端不提交租户编号，避免跨企业改写。
export function updateTenantSalesProcess(data) {
  return request.patch('/api/tenant/crm/sales-process', {
    defaultPipelineCode: data.defaultPipelineCode,
    pipelines: data.pipelines,
    pipelineName: data.pipelineName,
    stages: data.stages,
    lossReasons: data.lossReasons
  })
}

// 查询销售工作台摘要，基础版返回漏斗和待办，专业版额外返回团队分析。
export function fetchTenantSalesWorkbench() {
  return request.get('/api/tenant/crm/sales-workbench')
}

// 查询当前用户统一行动队列，后端按登录态租户和负责人范围收敛。
export function fetchTenantActivityActionQueue() {
  return request.get('/api/tenant/crm/activities/action-queue')
}

// 查询当前用户站内活动日历，日期和负责人筛选不会扩大服务端可见范围。
export function fetchTenantActivityCalendar(params = {}) {
  return request.get('/api/tenant/crm/activities/calendar', {
    params: {
      startDate: params.startDate || undefined,
      endDate: params.endDate || undefined,
      ownerUserId: params.ownerUserId || undefined
    }
  })
}

// 查询站内活动模板，模板由后端白名单返回，不包含外部触达能力。
export function fetchTenantActivityTemplates() {
  return request.get('/api/tenant/crm/activities/templates')
}

// 按模板创建站内活动，租户、负责人和对象权限由后端校验。
export function createTenantActivityFromTemplate(templateCode, data) {
  return request.post(`/api/tenant/crm/activities/templates/${pathSegment(templateCode)}/create`, data)
}

// 预览模板重复任务，查看同周期重复保护命中情况。
export function previewTenantActivityRepeat(templateCode, data) {
  return request.post(`/api/tenant/crm/activities/templates/${pathSegment(templateCode)}/repeat-preview`, data)
}

// 生成模板重复任务，同一对象负责人周期已存在时由后端跳过。
export function generateTenantActivityRepeat(templateCode, data) {
  return request.post(`/api/tenant/crm/activities/templates/${pathSegment(templateCode)}/repeat-generate`, data)
}

// 查询当前用户今日拜访计划。
export function fetchTenantTodayVisitPlans() {
  return request.get('/api/tenant/crm/visit-plans/today')
}

// 创建当前租户拜访计划，租户和权限由后端登录态决定。
export function createTenantVisitPlan(data) {
  return request.post('/api/tenant/crm/visit-plans', data)
}

// 提交拜访签到，位置和附件元数据仅作为站内记录保存。
export function createTenantVisitCheckin(data) {
  return request.post('/api/tenant/crm/visit-checkins', data)
}

// 提交拜访结果和下一步动作，可选生成后续跟进任务。
export function createTenantVisitResult(data) {
  return request.post('/api/tenant/crm/visit-results', data)
}

// 查询今日拜访路线清单，地区筛选只使用站内文本字段。
export function fetchTenantTodayVisitRoutes(params = {}) {
  return request.get('/api/tenant/crm/visit-routes/today', { params })
}

// 查询开发者 API Key 列表，后端不会返回明文密钥。
export function fetchTenantApiKeys() {
  return request.get('/api/tenant/developer/api-keys')
}

// 创建开发者 API Key，明文只在本次响应展示。
export function createTenantApiKey(data) {
  return request.post('/api/tenant/developer/api-keys', data)
}

// 更新开发者 API Key 权限，后端会按受控白名单规范化保存。
export function updateTenantApiKeyScope(apiKeyId, data) {
  return request.put(`/api/tenant/developer/api-keys/${apiKeyId}/scope`, data)
}

// 查询开放 API 最近调用审计。
export function fetchTenantApiUsageLogs() {
  return request.get('/api/tenant/developer/api-usage')
}

// 查询 Webhook 订阅列表。
export function fetchTenantWebhookSubscriptions() {
  return request.get('/api/tenant/developer/webhooks')
}

// 创建 Webhook 订阅，本轮只进入站内投递日志。
export function createTenantWebhookSubscription(data) {
  return request.post('/api/tenant/developer/webhooks', data)
}

// 查询当前用户每日待办摘要，接口只返回站内展示计数，不触发外部通知。
export function fetchTenantNotificationDigest() {
  return request.get('/api/tenant/crm/notification-digest')
}

// 查询当前用户通知中心列表，可按 unread/read 筛选。
export function fetchTenantNotifications(params = {}) {
  return request.get('/api/tenant/notifications', { params })
}

// 将当前用户的一条通知标记为已读，租户和接收人范围由后端登录态限定。
export function markTenantNotificationRead(notificationId) {
  return request.patch(`/api/tenant/notifications/${notificationId}/read`, {})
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

// 查询当前租户自动化规则列表，规则配置和启停状态由后端租户上下文限定。
export function fetchTenantAutomationRules(params = {}) {
  return request.get('/api/tenant/crm/automation-rules', { params })
}

// 创建当前租户自动化规则，前端只提交规则配置，不提交租户编号。
export function createTenantAutomationRule(data) {
  return request.post('/api/tenant/crm/automation-rules', {
    name: data.name,
    triggerType: data.triggerType,
    triggerConfig: data.triggerConfig || null,
    conditionConfig: data.conditionConfig || null,
    actionType: data.actionType,
    actionConfig: data.actionConfig || null,
    enabled: data.enabled !== false,
    priority: data.priority,
    repeatProtectKey: data.repeatProtectKey || null
  })
}

// 启用或停用当前租户自动化规则，规则归属由后端按登录态租户校验。
export function updateTenantAutomationRuleStatus(ruleId, data) {
  return request.patch(`/api/tenant/crm/automation-rules/${ruleId}/status`, {
    enabled: Boolean(data.enabled)
  })
}

// 试运行当前租户自动化规则，后端只返回影响预估，不直接写入业务任务。
export function previewTenantAutomationRule(ruleId) {
  return request.post(`/api/tenant/crm/automation-rules/${ruleId}/preview`, {})
}

// 试运行当前租户自动化规则草稿，保存前只返回影响预估，不写业务数据。
export function previewTenantAutomationDraftRule(data) {
  return request.post('/api/tenant/crm/automation-rules/preview', data)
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
      targetMonth: params.targetMonth,
      targetPeriodType: params.targetPeriodType,
      targetPeriodKey: params.targetPeriodKey
    }
  })
}

// 批量保存当前租户成员月度销售目标，前端不提交租户编号。
export function updateTenantMemberSalesTargets(data) {
  return request.patch('/api/tenant/crm/member-sales-targets', {
    targetMonth: data.targetMonth,
    targetPeriodType: data.targetPeriodType,
    targetPeriodKey: data.targetPeriodKey,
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

// 查询专业版老板看板输单复盘统计，支持按成员、阶段和来源筛选复盘样本。
export function fetchTenantBossDashboardLostReviewStats(params = {}) {
  return request.get('/api/tenant/crm/boss-dashboard/lost-reviews', { params })
}

// 查询当前可见范围内的预计收入预测，支持本月、本季度和自定义范围。
export function fetchTenantRevenueForecast(params = {}) {
  return request.get('/api/tenant/crm/revenue-forecast', { params })
}

// 提交当前租户商机预测承诺，租户和提交人由后端登录态写入。
export function submitTenantOpportunityForecastCommit(data) {
  return request.post('/api/tenant/crm/opportunity-forecast/commits', {
    periodType: data.periodType,
    periodKey: data.periodKey,
    scopeType: data.scopeType,
    ownerUserId: data.ownerUserId || null,
    departmentId: data.departmentId || null,
    pipelineCode: data.pipelineCode || null,
    commitAmountCent: data.commitAmountCent,
    bestCaseAmountCent: data.bestCaseAmountCent,
    conservativeAmountCent: data.conservativeAmountCent,
    note: data.note
  })
}

// 查询来源转化报表，后端按登录态租户和负责人范围汇总。
export function fetchTenantSourceConversionReport() {
  return request.get('/api/tenant/crm/source-conversions')
}

// 查询数据质量仪表盘，服务端按当前租户和角色范围返回治理指标。
export function fetchTenantDataQualityDashboard() {
  return request.get('/api/tenant/crm/data-quality/dashboard')
}

// 生成数据质量治理任务，前端不提交对象编号以避免绕过服务端范围。
export function createTenantDataQualityTasks() {
  return request.post('/api/tenant/crm/data-quality/tasks', {})
}

// 查询统一数据质量治理任务，筛选条件不包含租户编号。
export function fetchTenantDataQualityTasks(params = {}) {
  return request.get('/api/tenant/crm/data-quality/tasks', { params })
}

// 更新统一数据质量治理任务，后端按登录态校验任务范围和动作白名单。
export function updateTenantDataQualityTask(taskId, data) {
  return request.patch(`/api/tenant/crm/data-quality/tasks/${pathSegment(taskId)}`, data)
}

// 预览重复对象安全合并影响范围，只展示预览不执行合并。
export function previewTenantDataQualityMerge(taskId, data) {
  return request.post(`/api/tenant/crm/data-quality/tasks/${pathSegment(taskId)}/merge-preview`, data)
}

// 查询服务端规范化后的报表筛选模型，统一报表中心筛选栏口径。
export function fetchTenantReportFilters(params = {}) {
  return request.get('/api/tenant/crm/reports/filters', { params })
}

// 查询报表中心统一数据，报表类型和筛选字段由后端白名单校验。
export function fetchTenantReportCenter(reportType, params = {}) {
  return request.get(`/api/tenant/crm/reports/center/${pathSegment(reportType)}`, {
    params: {
      rangeType: params.rangeType,
      startDate: params.startDate,
      endDate: params.endDate,
      departmentId: params.departmentId,
      ownerUserId: params.ownerUserId,
      customerLevel: params.customerLevel,
      healthLevel: params.healthLevel,
      opportunityStage: params.opportunityStage,
      contractStatus: params.contractStatus,
      ticketStatus: params.ticketStatus,
      visitStatus: params.visitStatus,
      followStatus: params.followStatus,
      sortField: params.sortField,
      sortDirection: params.sortDirection
    }
  })
}

// 查询报表指标统一钻取明细，后端会保留筛选、维度上下文并处理金额权限。
export function fetchTenantReportDrillDetail(reportType, params = {}) {
  return request.get(`/api/tenant/crm/reports/center/${pathSegment(reportType)}/drill`, {
    params: {
      metricCode: params.metricCode,
      sourceType: params.sourceType,
      dimensionKey: params.dimensionKey,
      dimensionValue: params.dimensionValue,
      rowDimension: params.rowDimension,
      rowValue: params.rowValue,
      columnDimension: params.columnDimension,
      columnValue: params.columnValue,
      objectType: params.objectType,
      detailType: params.detailType,
      rangeType: params.rangeType,
      startDate: params.startDate,
      endDate: params.endDate,
      departmentId: params.departmentId,
      ownerUserId: params.ownerUserId,
      customerLevel: params.customerLevel,
      healthLevel: params.healthLevel,
      opportunityStage: params.opportunityStage,
      contractStatus: params.contractStatus,
      ticketStatus: params.ticketStatus,
      visitStatus: params.visitStatus,
      followStatus: params.followStatus,
      page: params.page,
      pageSize: params.pageSize
    }
  })
}

// 查询当前租户可用报表视图，包含我的视图和团队共享视图。
export function fetchTenantReportViews() {
  return request.get('/api/tenant/crm/reports/views')
}

// 加载单个报表视图详情，后端会校验当前用户是否可见。
export function fetchTenantReportViewDetail(viewId) {
  return request.get(`/api/tenant/crm/reports/views/${viewId}`)
}

// 保存报表视图，筛选、字段偏好、图表、分组和排序配置均由服务端按租户保存。
export function saveTenantReportView(data) {
  return request.post('/api/tenant/crm/reports/views', data)
}

// 更新报表视图名称、共享状态和字段偏好，维护权限由后端按创建人和角色校验。
export function updateTenantReportView(viewId, data) {
  return request.patch(`/api/tenant/crm/reports/views/${viewId}`, data)
}

// 将报表视图设为当前用户该报表类型的默认视图。
export function setTenantReportViewDefault(viewId) {
  return request.post(`/api/tenant/crm/reports/views/${viewId}/default`)
}

// 复制可见报表视图，后端会把新视图归属到当前登录用户。
export function copyTenantReportView(viewId, data) {
  return request.post(`/api/tenant/crm/reports/views/${viewId}/copy`, data)
}

// 删除当前租户内可维护的报表视图，后端负责拒绝越权删除。
export function deleteTenantReportView(viewId) {
  return request.delete(`/api/tenant/crm/reports/views/${viewId}`)
}

// 查询当前租户自定义指标配置，可按对象类型过滤。
export function fetchTenantReportMetrics(params = {}) {
  return request.get('/api/tenant/crm/reports/metrics', { params })
}

// 保存自定义指标，后端按对象和字段白名单校验，禁止任意 SQL。
export function saveTenantReportMetric(data) {
  return request.post('/api/tenant/crm/reports/metrics', data)
}

// 查询交叉分析表，行列维度由后端白名单校验。
export function fetchTenantPivotReport(params = {}) {
  return request.get('/api/tenant/crm/reports/pivot', { params })
}

// 生成报表快照，指标结果固定保存用于经营复盘。
export function createTenantReportSnapshot(data) {
  return request.post('/api/tenant/crm/reports/snapshots', data)
}

// 查询报表快照摘要列表，列表不返回指标结果明细。
export function fetchTenantReportSnapshots(params = {}) {
  return request.get('/api/tenant/crm/reports/snapshots', { params })
}

// 查询目标偏差分析，返回目标、实际、预测和缺口。
export function fetchTenantGoalVarianceReport(params = {}) {
  return request.get('/api/tenant/crm/reports/goal-variance', { params })
}

// 查询当前租户经营目标，筛选条件只描述周期、指标和维度，不提交租户编号。
export function fetchTenantBusinessGoals(params = {}) {
  return request.get('/api/tenant/crm/business-goals', {
    params: {
      periodType: params.periodType,
      periodKey: params.periodKey,
      metricCode: params.metricCode,
      dimensionType: params.dimensionType,
      status: params.status
    }
  })
}

// 查询经营目标达成率，金额类结果由后端按 crm.metrics.amount.view 权限脱敏。
export function fetchTenantBusinessGoalProgress(params = {}) {
  return request.get('/api/tenant/crm/business-goals/progress', {
    params: {
      periodType: params.periodType,
      periodKey: params.periodKey,
      metricCode: params.metricCode,
      dimensionType: params.dimensionType
    }
  })
}

// 创建当前租户经营目标，租户和创建人由后端登录态写入。
export function createTenantBusinessGoal(data) {
  return request.post('/api/tenant/crm/business-goals', {
    metricCode: data.metricCode,
    periodType: data.periodType,
    periodKey: data.periodKey,
    dimensionType: data.dimensionType,
    departmentId: data.departmentId || null,
    ownerUserId: data.ownerUserId || null,
    targetValue: data.targetValue
  })
}

// 编辑经营目标，后端会校验目标属于当前租户并保护 active 目标唯一口径。
export function updateTenantBusinessGoal(goalId, data) {
  return request.patch(`/api/tenant/crm/business-goals/${goalId}`, {
    metricCode: data.metricCode,
    periodType: data.periodType,
    periodKey: data.periodKey,
    dimensionType: data.dimensionType,
    departmentId: data.departmentId || null,
    ownerUserId: data.ownerUserId || null,
    targetValue: data.targetValue
  })
}

// 停用经营目标，不做物理删除，便于后续复盘。
export function disableTenantBusinessGoal(goalId) {
  return request.patch(`/api/tenant/crm/business-goals/${goalId}/status`, {
    status: 'disabled'
  })
}

// 钻取销售漏斗阶段商机明细，阶段和筛选范围都由服务端统一处理。
export function fetchTenantFunnelStageDrillDown(stage, params = {}) {
  return request.get(`/api/tenant/crm/reports/funnel/stages/${pathSegment(stage)}/opportunities`, { params })
}

// 查询销售趋势图表，支持 day/week/month 粒度。
export function fetchTenantSalesTrendReport(params = {}) {
  return request.get('/api/tenant/crm/reports/sales-trend', { params })
}

// 查询成员业绩钻取详情，普通成员在后端会被限制为本人。
export function fetchTenantMemberPerformanceDetail(ownerUserId, params = {}) {
  return request.get(`/api/tenant/crm/reports/members/${ownerUserId}`, { params })
}

// 导出当前租户报表 CSV，前端只提交筛选和字段偏好，明细由后端按权限重新查询。
export function exportTenantReport(reportType, data = {}) {
  return request.post(`/api/tenant/crm/reports/${pathSegment(reportType)}/export`, {
    filters: data.filters || {},
    fields: data.fields || [],
    metricDefinitions: data.metricDefinitions || []
  })
}

// 查询当前租户最近报表导出任务，普通成员只返回本人记录。
export function fetchTenantReportExportTasks() {
  return request.get('/api/tenant/crm/reports/exports')
}

// 下载当前用户可见的报表导出任务，后端会校验归属、过期时间并写入下载审计。
export function downloadTenantReportExportTask(taskId) {
  return request.get(`/api/tenant/crm/reports/exports/${pathSegment(taskId)}/download`)
}

// 查询当前租户跟进任务列表，支持 today/overdue/completed 等范围筛选。
export function fetchTenantFollowTasks(params = {}) {
  return request.get('/api/tenant/crm/follow-tasks', { params })
}

// 创建当前租户跟进任务，负责人和租户边界由后端登录态与权限校验。
export function createTenantFollowTask(data) {
  return request.post('/api/tenant/crm/follow-tasks', data)
}

// 执行当前租户 CRM 全局搜索，后端按登录态数据范围过滤结果。
export function fetchTenantGlobalSearch(params = {}) {
  return request.get('/api/tenant/crm/global-search', {
    params: {
      keyword: params.keyword
    }
  })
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
  return request.get(`/api/tenant/billing/orders/${pathSegment(orderNo)}`)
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

// 停用成员前预检其名下 CRM 数据数量，帮助管理员先完成交接。
export function previewMemberHandover(memberId) {
  return request.get(`/api/tenant/members/${memberId}/handover-preview`)
}

// 预览客户交接清单，服务端按当前租户和原负责人统计可交接对象。
export function previewTenantCustomerHandoff(params = {}) {
  return request.get('/api/tenant/crm/customer-handoffs/preview', {
    params: {
      fromOwnerUserId: params.fromOwnerUserId
    }
  })
}

// 创建客户交接批次，前端不提交租户编号，交接范围由后端限定。
export function createTenantCustomerHandoff(data) {
  return request.post('/api/tenant/crm/customer-handoffs', {
    fromOwnerUserId: data.fromOwnerUserId,
    toOwnerUserId: data.toOwnerUserId,
    reason: data.reason
  })
}

// 确认客户交接批次，复核人来自后端登录态。
export function confirmTenantCustomerHandoff(handoffId, data = {}) {
  return request.patch(`/api/tenant/crm/customer-handoffs/${handoffId}/confirm`, {
    remark: data.remark || ''
  })
}

// 退回客户交接批次，退回备注用于重新发起前复核。
export function rejectTenantCustomerHandoff(handoffId, data = {}) {
  return request.patch(`/api/tenant/crm/customer-handoffs/${handoffId}/reject`, {
    remark: data.remark || ''
  })
}

// 调整当前租户内成员角色，后端会校验角色白名单并写入审计日志。
export function updateTenantMemberRole(memberId, data) {
  return request.patch(`/api/tenant/members/${memberId}/role`, {
    roleCode: data.roleCode
  })
}

// 查询当前租户销售内容库，管理列表可按类型和启用状态筛选。
export function fetchTenantSalesContent(params = {}) {
  return request.get('/api/tenant/crm/sales-content', { params })
}

// 保存销售内容，租户编号和操作者由后端登录态确定。
export function saveTenantSalesContent(data) {
  return request.post('/api/tenant/crm/sales-content', data)
}

// 启用或停用销售内容，历史使用记录继续保留。
export function updateTenantSalesContentStatus(contentId, enabled) {
  return request.patch(`/api/tenant/crm/sales-content/${contentId}/status`, { enabled })
}

// 查询当前租户 Playbook 检查项定义。
export function fetchTenantPlaybookChecklists(params = {}) {
  return request.get('/api/tenant/crm/playbook-checklists', { params })
}

// 保存 Playbook 检查项定义。
export function saveTenantPlaybookChecklist(data) {
  return request.post('/api/tenant/crm/playbook-checklists', data)
}

// 启用或停用 Playbook 检查项。
export function updateTenantPlaybookChecklistStatus(checklistId, enabled) {
  return request.patch(`/api/tenant/crm/playbook-checklists/${checklistId}/status`, { enabled })
}

// 按 CRM 对象上下文获取内容推荐，对象数据范围由后端重新校验。
export function fetchTenantSalesContentRecommendations(params) {
  return request.get('/api/tenant/crm/sales-content/recommendations', { params })
}

// 记录内容查看、复制或应用动作，不上传内容正文。
export function recordTenantSalesContentUsage(contentId, data) {
  return request.post(`/api/tenant/crm/sales-content/${contentId}/usage`, data)
}

// 为对象物化指定场景的 Playbook 检查清单。
export function materializeTenantPlaybook(data) {
  return request.post('/api/tenant/crm/playbooks/materialize', data)
}

// 查询对象已经生成的 Playbook 执行状态。
export function fetchTenantPlaybookExecutions(params) {
  return request.get('/api/tenant/crm/playbooks', { params })
}

// 完成或跳过检查项，跳过时必须填写原因。
export function updateTenantPlaybookExecution(executionId, data) {
  return request.patch(`/api/tenant/crm/playbook-executions/${executionId}`, data)
}

// 记录对象结果，供内容使用效果分析。
export function recordTenantSalesContentObjectResult(data) {
  return request.post('/api/tenant/crm/sales-content/object-result', data)
}

// 查询当前租户内容查看、复制、应用和检查项执行指标。
export function fetchTenantSalesContentMetrics() {
  return request.get('/api/tenant/crm/sales-content/metrics')
}
