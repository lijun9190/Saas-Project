const assert = require('assert')
const fs = require('fs')
const path = require('path')

function readProjectFile(relativePath) {
  return fs.readFileSync(path.join(__dirname, '..', relativePath), 'utf8')
}

function testTenantObjectSharingApi() {
  const source = readProjectFile('src/api/tenant.js')
  assert(source.includes('listTenantObjectSharings'))
  assert(source.includes('addTenantObjectSharing'))
  assert(source.includes('removeTenantObjectSharing'))
  assert(source.includes('`/api/tenant/crm/${pathSegment(objectType)}/${pathSegment(objectId)}/sharings`'))
  assert(source.includes('`/api/tenant/crm/${pathSegment(objectType)}/${pathSegment(objectId)}/sharings/${pathSegment(sharingId)}`'))
}

function testTenantCustomerSharingPanel() {
  const source = readProjectFile('src/views/TenantCustomers.vue')
  assert(source.includes('协作人'))
  assert(source.includes('objectSharingState'))
  assert(source.includes('objectSharingForm'))
  assert(source.includes('loadObjectSharings()'))
  assert(source.includes('submitObjectSharing()'))
  assert(source.includes('removeObjectSharing(sharing)'))
  assert(source.includes('fetchTenantMembers'))
  assert(source.includes('listTenantObjectSharings'))
  assert(source.includes('addTenantObjectSharing'))
  assert(source.includes('removeTenantObjectSharing'))
}

testTenantObjectSharingApi()
testTenantCustomerSharingPanel()
console.log('tenant object sharing tests passed')
