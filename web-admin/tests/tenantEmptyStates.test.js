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

test('CRM 高频页面提供真实业务空状态和下一步动作', () => {
  const products = readProjectFile('src/views/TenantProducts.vue')
  const leads = readProjectFile('src/views/TenantLeads.vue')
  const customers = readProjectFile('src/views/TenantCustomers.vue')
  const opportunities = readProjectFile('src/views/TenantOpportunities.vue')
  const workbench = readProjectFile('src/views/SalesWorkbench.vue')

  assert(products.includes('product-empty-state'))
  assert(products.includes('openCreateDialog'))
  assert(leads.includes('lead-empty-state'))
  assert(leads.includes('openImportDialog'))
  assert(customers.includes('customer-empty-state'))
  assert(customers.includes('openImportGovernanceDialog'))
  assert(opportunities.includes('opportunity-empty-state'))
  assert(opportunities.includes('openOpportunityDialog'))
  assert(workbench.includes('workbench-empty-guide'))
  assert(!workbench.includes('真实支付'))
  assert(!workbench.includes('邮件同步'))
  assert(!workbench.includes('电话外呼'))
})
