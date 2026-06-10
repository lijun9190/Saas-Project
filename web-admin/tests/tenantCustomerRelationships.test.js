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

test('租户 API 提供客户层级、客户关系和联系人关系能力', () => {
  const apiSource = readProjectFile('src/api/tenant.js')

  assert(apiSource.includes('fetchTenantCustomerHierarchy'))
  assert(apiSource.includes('fetchTenantCustomerRelationships'))
  assert(apiSource.includes('createTenantCustomerRelationship'))
  assert(apiSource.includes('fetchTenantContactRelationships'))
  assert(apiSource.includes('createTenantContactRelationship'))
  assert(apiSource.includes('updateTenantContactRelationship'))
  assert(apiSource.includes('/hierarchy'))
  assert(apiSource.includes('/relationships'))
  assert(apiSource.includes('/contact-relationships'))
})

test('客户页面展示集团层级、关系图谱和联系人决策链', () => {
  const customerSource = readProjectFile('src/views/TenantCustomers.vue')

  assert(customerSource.includes('集团层级'))
  assert(customerSource.includes('关系图谱'))
  assert(customerSource.includes('联系人决策链'))
  assert(customerSource.includes('customerHierarchy'))
  assert(customerSource.includes('customerRelationships'))
  assert(customerSource.includes('contactRelationships'))
})
