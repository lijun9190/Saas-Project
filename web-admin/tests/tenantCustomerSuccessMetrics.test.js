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

test('客户成功经营指标 API 接入后端指标入口且不提交租户编号', () => {
  const api = readProjectFile('src/api/tenant.js')

  assert(api.includes('fetchTenantCustomerSuccessMetrics'))
  assert(api.includes("request.get('/api/tenant/crm/customer-success/metrics'"))
  assert(!api.includes('tenantId: params.tenantId'))
})

test('客户成功工作台展示经营指标和指标口径说明', () => {
  const source = readProjectFile('src/views/TenantCustomerSuccess.vue')

  assert(source.includes('fetchTenantCustomerSuccessMetrics'))
  assert(source.includes('successMetrics'))
  assert(source.includes('renewalRiskAmountCent'))
  assert(source.includes('healthLevelDistribution'))
  assert(source.includes('unresolvedTicketCount'))
  assert(source.includes('visitCoverageRate'))
  assert(source.includes('followCompletionRate'))
  assert(source.includes('metricDescriptions'))
  assert(source.includes('续约风险金额'))
  assert(source.includes('健康分分布'))
  assert(source.includes('拜访覆盖率'))
  assert(source.includes('跟进完成率'))
})
