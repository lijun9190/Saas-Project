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

test('销售工作台和 CRM 高频页面具备移动端优先布局', () => {
  const workbench = readProjectFile('src/views/SalesWorkbench.vue')
  const customers = readProjectFile('src/views/TenantCustomers.vue')
  const leads = readProjectFile('src/views/TenantLeads.vue')
  const opportunities = readProjectFile('src/views/TenantOpportunities.vue')

  assert(workbench.includes('@media (max-width: 720px)'))
  assert(workbench.includes('mobile-priority-strip'))
  assert(workbench.includes('compact-follow-list'))
  assert(customers.includes('@media (max-width: 720px)'))
  assert(leads.includes('@media (max-width: 720px)'))
  assert(opportunities.includes('@media (max-width: 720px)'))
  assert(opportunities.includes('mobile-opportunity-actions'))
})
