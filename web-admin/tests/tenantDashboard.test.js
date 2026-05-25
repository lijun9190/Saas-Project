const assert = require('assert')
const fs = require('fs')
const path = require('path')

function readProjectFile(relativePath) {
  return fs.readFileSync(path.join(__dirname, '..', relativePath), 'utf8')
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

test('企业工作台保留真实租户摘要接口并展示丰富概览模块', () => {
  const source = readProjectFile('src/views/Dashboard.vue')

  assert(source.includes("import { fetchTenantDashboard } from '../api/tenant'"))
  assert(source.includes('await fetchTenantDashboard()'))
  assert(source.includes('dashboard-hero'))
  assert(source.includes('客户容量使用情况'))
  assert(source.includes('关键状态柱状图'))
  assert(source.includes('当前企业可用能力'))
  assert(source.includes('下一步建议'))
})

test('企业工作台图表只由现有摘要字段派生且不提交租户编号', () => {
  const source = readProjectFile('src/views/Dashboard.vue')

  assert(source.includes('customerUsageRate'))
  assert(source.includes('capacityRingStyle'))
  assert(source.includes('overviewBars'))
  assert(source.includes('tenant.customerUsage'))
  assert(source.includes('tenant.customerLimit'))
  assert(source.includes('tenant.members'))
  assert(!source.includes('tenantId'))
})

test('企业工作台保留套餐锁定、加载态和业务页跳转', () => {
  const source = readProjectFile('src/views/Dashboard.vue')

  assert(source.includes('v-loading="loading"'))
  assert(source.includes('featureLocked'))
  assert(source.includes('当前套餐未开通数据看板'))
  assert(source.includes("this.$router.push('/tenant/members')"))
  assert(source.includes("this.$router.push('/tenant/crm/sales-workbench')"))
  assert(source.includes("this.$router.push('/tenant/billing')"))
})
