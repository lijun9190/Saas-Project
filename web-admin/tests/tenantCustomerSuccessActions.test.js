const assert = require('assert')
const fs = require('fs')
const path = require('path')

function readProjectFile(relativePath) {
  return fs.readFileSync(path.resolve(__dirname, '..', relativePath), 'utf8')
}

function readBackendFile(relativePath) {
  return fs.readFileSync(path.resolve(__dirname, '..', '..', relativePath), 'utf8')
}

function test(name, fn) {
  try {
    fn()
    console.log(`PASS ${name}`)
  } catch (error) {
    console.error(`FAIL ${name}`)
    throw error
  }
}

test('客户成功动作 API 复用跟进任务续约商机和风险处理接口', () => {
  const api = readProjectFile('src/api/tenant.js')
  const controller = readBackendFile('backend/saas-admin-api/src/main/java/com/aicode/saas/api/TenantConsoleController.java')

  assert(api.includes('createTenantFollowTask'))
  assert(api.includes('createTenantRenewalOpportunity'))
  assert(api.includes('markTenantRenewalRiskStatus'))
  assert(api.includes("request.patch('/api/tenant/crm/renewal-risks/status'"))
  assert(controller.includes('@PatchMapping("/crm/renewal-risks/status")'))
  assert(controller.includes('tenantRenewalRiskService.markRiskHandlingStatus'))
})

test('客户成功工作台提供创建待办客户360续约商机风险详情和风险处理入口', () => {
  const source = readProjectFile('src/views/TenantCustomerSuccess.vue')

  assert(source.includes('createFollowTaskFromRisk'))
  assert(source.includes('openCustomer360'))
  assert(source.includes('createRenewalOpportunityFromSuggestion'))
  assert(source.includes('openRiskDetail'))
  assert(source.includes('markRiskStatus'))
  assert(source.includes('创建待办'))
  assert(source.includes('客户360'))
  assert(source.includes('创建续约商机'))
  assert(source.includes('查看风险详情'))
  assert(source.includes('处理中'))
  assert(source.includes('已处理'))
})
