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

test('线索、客户和商机页面提供统一快捷跟进入口', () => {
  const leads = readProjectFile('src/views/TenantLeads.vue')
  const customers = readProjectFile('src/views/TenantCustomers.vue')
  const opportunities = readProjectFile('src/views/TenantOpportunities.vue')
  const api = readProjectFile('src/api/tenant.js')

  assert(leads.includes('submitFollowRecord'))
  assert(customers.includes('quickFollowDialogVisible'))
  assert(opportunities.includes('quickFollowDialog'))
  assert(opportunities.includes('openQuickFollowDialog'))
  assert(opportunities.includes('submitQuickFollow'))
  assert(api.includes('createTenantFollowTask'))
  assert(api.includes("sourceType: 'opportunity'") || opportunities.includes("sourceType: 'opportunity'"))
})
