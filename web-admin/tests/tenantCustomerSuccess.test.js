const assert = require('assert')
const fs = require('fs')
const path = require('path')

function readProjectFile(relativePath) {
  return fs.readFileSync(path.resolve(__dirname, '..', relativePath), 'utf8')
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

test('客户成功 API 覆盖回访、满意度和看板查询', () => {
  const source = readProjectFile('src/api/tenant.js')

  assert(source.includes("request.get(`/api/tenant/crm/customers/${customerId}/success-visits`)"))
  assert(source.includes("request.post('/api/tenant/crm/customer-success/visits'"))
  assert(source.includes("request.get('/api/tenant/crm/customer-success/dashboard'"))
  assert(!source.includes('tenantId: data.tenantId'))
})

test('客户详情展示站内回访和满意度趋势', () => {
  const source = readProjectFile('src/views/TenantCustomers.vue')

  assert(source.includes('客户回访与满意度'))
  assert(source.includes('successVisits'))
  assert(source.includes('latestSatisfactionScore'))
  assert(source.includes('fetchTenantCustomerSuccessVisits'))
})

test('客户成功看板展示续约、工单、低满意度和待回访', () => {
  const source = readProjectFile('src/views/TenantCustomerSuccess.vue')
  const router = readProjectFile('src/router/index.js')
  const app = readProjectFile('src/App.vue')

  assert(source.includes('highRiskCustomers'))
  assert(source.includes('openTickets'))
  assert(source.includes('recentVisits'))
  assert(source.includes('overdueFollowTasks'))
  assert(source.includes('renewalOpportunitySuggestions'))
  assert(source.includes('renewalRiskAmountCent'))
  assert(source.includes('visitCoverageRate'))
  assert(router.includes('/tenant/crm/customer-success'))
  assert(app.includes("label: '客户成功'"))
  assert(!source.includes('短信'))
  assert(!source.includes('企微'))
})

test('客户成功交接复核使用交接批次选择器', () => {
  const source = readProjectFile('src/views/TenantCustomerSuccess.vue')

  assert(source.includes('TenantCrmObjectSelect'))
  assert(source.includes('<tenant-crm-object-select v-model="handoffReview.handoffId"'))
  assert(source.includes('object-type="handoff"'))
  assert(source.includes('status="pending"'))
  assert(!source.includes('placeholder="批次ID"'))
})
