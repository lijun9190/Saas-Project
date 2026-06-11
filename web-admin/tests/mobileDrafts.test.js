const assert = require('assert')
const fs = require('fs')
const path = require('path')

function test(name, fn) {
  try {
    fn()
    console.log(`PASS ${name}`)
  } catch (error) {
    console.error(`FAIL ${name}`)
    throw error
  }
}

function readProjectFile(relativePath) {
  return fs.readFileSync(path.join(__dirname, '..', relativePath), 'utf8')
}

test('销售工作台支持移动端离线草稿且不保存敏感 Token', () => {
  const source = readProjectFile('src/views/SalesWorkbench.vue')

  assert(source.includes('mobileDrafts'))
  assert(source.includes('saveMobileDraft'))
  assert(source.includes('restoreMobileDraft'))
  assert(source.includes('localStorage'))
  assert(!source.includes('token'))
})

test('移动端离线草稿使用统一安全存储工具并覆盖核心表单', () => {
  const draftUtil = readProjectFile('src/utils/mobileDraftStorage.js')
  const leads = readProjectFile('src/views/TenantLeads.vue')
  const customers = readProjectFile('src/views/TenantCustomers.vue')
  const opportunities = readProjectFile('src/views/TenantOpportunities.vue')

  assert(draftUtil.includes('MOBILE_DRAFT_STORAGE_KEY'))
  assert(draftUtil.includes('buildMobileDraftKey'))
  assert(draftUtil.includes('saveMobileFormDraft'))
  assert(draftUtil.includes('restoreMobileFormDraft'))
  assert(draftUtil.includes('discardMobileFormDraft'))
  assert(draftUtil.includes('sanitizeDraftPayload'))
  assert(!draftUtil.includes('storageKey'))

  assert(leads.includes('saveMobileFormDraft'))
  assert(leads.includes('restoreMobileFormDraft'))
  assert(leads.includes('discardMobileFormDraft'))
  assert(leads.includes('restoreLeadDraftIfPresent'))
  assert(leads.includes('clearLeadDraft'))
  assert(leads.includes('saveLeadDraftManually'))
  assert(leads.includes('discardLeadDraft'))
  assert(leads.includes('restoreFollowDraftIfPresent'))
  assert(leads.includes('clearFollowDraft'))
  assert(leads.includes('saveFollowDraftManually'))
  assert(leads.includes('discardFollowDraft'))

  assert(customers.includes('saveMobileFormDraft'))
  assert(customers.includes('restoreMobileFormDraft'))
  assert(customers.includes('discardMobileFormDraft'))
  assert(customers.includes('restoreCustomerDraftIfPresent'))
  assert(customers.includes('clearCustomerDraft'))
  assert(customers.includes('saveCustomerDraftManually'))
  assert(customers.includes('discardCustomerDraft'))
  assert(customers.includes('restoreVisitDraftIfPresent'))
  assert(customers.includes('clearVisitDraft'))
  assert(customers.includes('saveVisitPlanDraftManually'))
  assert(customers.includes('discardVisitPlanDraft'))
  assert(customers.includes('saveVisitCheckinDraftManually'))
  assert(customers.includes('discardVisitCheckinDraft'))

  assert(opportunities.includes('saveMobileFormDraft'))
  assert(opportunities.includes('restoreMobileFormDraft'))
  assert(opportunities.includes('discardMobileFormDraft'))
  assert(opportunities.includes('restoreOpportunityDraftIfPresent'))
  assert(opportunities.includes('clearOpportunityDraft'))
  assert(opportunities.includes('saveOpportunityDraftManually'))
  assert(opportunities.includes('discardOpportunityDraft'))
  assert(opportunities.includes('restoreOpportunityFollowDraftIfPresent'))
  assert(opportunities.includes('clearOpportunityFollowDraft'))
  assert(opportunities.includes('saveOpportunityFollowDraftManually'))
  assert(opportunities.includes('discardOpportunityFollowDraft'))

  assert(leads.includes('暂存草稿'))
  assert(customers.includes('暂存草稿'))
  assert(opportunities.includes('暂存草稿'))
  assert(leads.includes('放弃草稿'))
  assert(customers.includes('放弃草稿'))
  assert(opportunities.includes('放弃草稿'))
})

test('移动端离线草稿提交失败后支持重试和冲突提示', () => {
  const retryUtil = readProjectFile('src/utils/mobileDraftRetry.js')
  const leads = readProjectFile('src/views/TenantLeads.vue')
  const customers = readProjectFile('src/views/TenantCustomers.vue')
  const opportunities = readProjectFile('src/views/TenantOpportunities.vue')

  assert(retryUtil.includes('MOBILE_DRAFT_RETRY_STATUS'))
  assert(retryUtil.includes('classifyMobileDraftSubmitError'))
  assert(retryUtil.includes('buildMobileDraftRetryState'))
  assert(retryUtil.includes('buildMobileDraftRetryMessage'))
  assert(retryUtil.includes('permission'))
  assert(retryUtil.includes('conflict'))
  assert(retryUtil.includes('validation'))

  assert(leads.includes('leadDraftRetry'))
  assert(leads.includes('followDraftRetry'))
  assert(leads.includes('registerLeadDraftFailure'))
  assert(leads.includes('retrySubmitLeadDraft'))
  assert(leads.includes('registerFollowDraftFailure'))
  assert(leads.includes('retrySubmitFollowDraft'))

  assert(customers.includes('customerDraftRetry'))
  assert(customers.includes('visitPlanDraftRetry'))
  assert(customers.includes('visitCheckinDraftRetry'))
  assert(customers.includes('customerFollowDraftRetry'))
  assert(customers.includes('retrySubmitCustomerDraft'))
  assert(customers.includes('retrySubmitVisitPlanDraft'))
  assert(customers.includes('retrySubmitVisitCheckinDraft'))
  assert(customers.includes('retrySubmitCustomerFollowDraft'))

  assert(opportunities.includes('opportunityDraftRetry'))
  assert(opportunities.includes('opportunityFollowDraftRetry'))
  assert(opportunities.includes('registerOpportunityDraftFailure'))
  assert(opportunities.includes('retrySubmitOpportunityDraft'))
  assert(opportunities.includes('registerOpportunityFollowDraftFailure'))
  assert(opportunities.includes('retrySubmitOpportunityFollowDraft'))

  assert(leads.includes('重试提交'))
  assert(customers.includes('重试提交'))
  assert(opportunities.includes('重试提交'))
  assert(leads.includes('冲突提示'))
  assert(customers.includes('冲突提示'))
  assert(opportunities.includes('冲突提示'))
})

test('移动端离线草稿安全隔离并避免保存敏感内容', () => {
  const draftUtil = readProjectFile('src/utils/mobileDraftStorage.js')
  const retryUtil = readProjectFile('src/utils/mobileDraftRetry.js')

  assert(draftUtil.includes('tenantId'))
  assert(draftUtil.includes('userId'))
  assert(draftUtil.includes('objectType'))
  assert(draftUtil.includes('objectId'))
  assert(draftUtil.includes('sourcePage'))
  assert(draftUtil.includes('encodeURIComponent'))
  assert(draftUtil.includes('SENSITIVE_KEY_PATTERN'))
  assert(draftUtil.includes('password'))
  assert(draftUtil.includes('private[_-]?key'))
  assert(draftUtil.includes('connection[_-]?string'))
  assert(draftUtil.includes('REDACTED_PATH'))
  assert(draftUtil.includes('WINDOWS_PATH_PATTERN'))
  assert(draftUtil.includes('UNIX_PATH_PATTERN'))

  assert(retryUtil.includes('401'))
  assert(retryUtil.includes('403'))
  assert(retryUtil.includes('409'))
  assert(retryUtil.includes('422'))
  assert(retryUtil.includes('对象状态可能已变化'))
  assert(retryUtil.includes('服务端接口重新校验权限和对象状态'))
})
