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

function assertFileIncludes(relativePath, expected) {
  const source = readProjectFile(relativePath)
  assert(
    source.includes(expected),
    `${relativePath} should include ${expected}`
  )
}

test('客户页拆分前具备筛选、列表和批量动作组件边界', () => {
  const source = readProjectFile('src/views/TenantCustomers.vue')

  assert(source.includes('<customer-filter-bar'))
  assert(source.includes('<customer-table'))
  assert(source.includes('<customer-batch-actions'))
  assert(source.includes('handleCustomerSelectionChange'))
  assert(source.includes('searchCustomers'))
  assert(source.includes('cleanSelectedCustomers'))
  assert(source.includes('exportCustomers'))
})

test('客户页详情、协作人和归属动作具备独立组件边界', () => {
  const source = readProjectFile('src/views/TenantCustomers.vue')

  assert(source.includes('<customer-detail-drawer'))
  assert(source.includes('<customer-sharing-panel'))
  assert(source.includes('<customer-ownership-actions'))
  assert(source.includes('showCustomerDetail'))
  assert(source.includes('submitObjectSharing'))
  assert(source.includes('removeObjectSharing'))
  assert(source.includes('submitTransferCustomer'))
})

test('客户拆分子组件保留关键权限、状态和事件契约', () => {
  assertFileIncludes('src/views/tenant-customers/CustomerFilterBar.vue', 'crm.customer.create')
  assertFileIncludes('src/views/tenant-customers/CustomerFilterBar.vue', 'crm.customer.export')
  assertFileIncludes('src/views/tenant-customers/CustomerTable.vue', '@selection-change')
  assertFileIncludes('src/views/tenant-customers/CustomerTable.vue', 'customerScoreFactors')
  assertFileIncludes('src/views/tenant-customers/CustomerBatchActions.vue', 'selectedCustomerIds.length === 0')
  assertFileIncludes('src/views/TenantCustomers.vue', '客户 360')
  assertFileIncludes('src/views/tenant-customers/CustomerSharingPanel.vue', 'objectSharingState.items')
  assertFileIncludes('src/views/tenant-customers/CustomerOwnershipActions.vue', 'visible')
})

test('客户新增编辑和转移使用成员选择器替代负责人 ID 输入', () => {
  const customerPage = readProjectFile('src/views/TenantCustomers.vue')
  const ownershipActions = readProjectFile('src/views/tenant-customers/CustomerOwnershipActions.vue')

  assert(customerPage.includes('TenantMemberSelect'))
  assert(customerPage.includes('<tenant-member-select'))
  assert(customerPage.includes('v-model="customerForm.ownerUserId"'))
  assert(!customerPage.includes('label="负责人ID"'))
  assert(!customerPage.includes('请输入负责人ID'))
  assert(ownershipActions.includes('TenantMemberSelect'))
  assert(ownershipActions.includes('<tenant-member-select'))
  assert(ownershipActions.includes('scope="assignable"'))
  assert(ownershipActions.includes('v-model="toOwnerUserId"'))
  assert(!ownershipActions.includes('label="接收人ID"'))
  assert(!ownershipActions.includes('<el-input-number v-model="toOwnerUserId"'))
})

test('客户业务记录使用商机选择器替代商机 ID 输入', () => {
  const customerPage = readProjectFile('src/views/TenantCustomers.vue')

  assert(customerPage.includes('TenantCrmObjectSelect'))
  assert(customerPage.includes('<tenant-crm-object-select'))
  assert(customerPage.includes('object-type="opportunity"'))
  assert(customerPage.includes('v-model="businessRecordForm.opportunityId"'))
  assert(customerPage.includes(':customer-id="customerDetail.id"'))
  assert(!customerPage.includes('label="商机ID"'))
  assert(!customerPage.includes('<el-input-number v-model="businessRecordForm.opportunityId"'))
})
