const assert = require('assert')
const fs = require('fs')
const path = require('path')
const { canUseButton } = require('../src/utils/buttonPermissions')

function test(name, fn) {
  try {
    fn()
    console.log(`PASS ${name}`)
  } catch (error) {
    console.error(`FAIL ${name}`)
    throw error
  }
}

test('权限摘要尚未可用时保留按钮入口', () => {
  assert.strictEqual(canUseButton(null, 'member.invite'), true)
  assert.strictEqual(canUseButton(null, 'member.invite', []), true)
})

test('服务端返回空按钮权限时隐藏对应按钮', () => {
  assert.strictEqual(canUseButton({}, 'member.invite'), false)
  assert.strictEqual(canUseButton({}, 'crm.contact.manage', ['crm.customer.manage']), false)
})

test('按服务端按钮分组判断成员和客户按钮权限', () => {
  const buttonPermissions = {
    member: ['member.invite', 'member.status'],
    crm: [
      'crm.customer.export',
      'crm.customer.create',
      'crm.customer.delete',
      'crm.customer.transfer',
      'crm.attachment.delete',
      'crm.contract.amount.edit',
      'crm.contract.void',
      'crm.approval.approve',
      'crm.metrics.amount.view',
      'crm.contact.manage',
      'crm.contact.import',
      'crm.contact.export',
      'crm.lead.create'
    ]
  }

  assert.strictEqual(canUseButton(buttonPermissions, 'member.invite'), true)
  assert.strictEqual(canUseButton(buttonPermissions, 'member.role'), false)
  assert.strictEqual(canUseButton(buttonPermissions, 'crm.customer.export'), true)
  assert.strictEqual(canUseButton(buttonPermissions, 'crm.customer.create'), true)
  assert.strictEqual(canUseButton(buttonPermissions, 'crm.customer.delete'), true)
  assert.strictEqual(canUseButton(buttonPermissions, 'crm.customer.transfer'), true)
  assert.strictEqual(canUseButton(buttonPermissions, 'crm.attachment.delete'), true)
  assert.strictEqual(canUseButton(buttonPermissions, 'crm.contract.amount.edit'), true)
  assert.strictEqual(canUseButton(buttonPermissions, 'crm.contract.void'), true)
  assert.strictEqual(canUseButton(buttonPermissions, 'crm.approval.approve'), true)
  assert.strictEqual(canUseButton(buttonPermissions, 'crm.metrics.amount.view'), true)
  assert.strictEqual(canUseButton(buttonPermissions, 'crm.contact.manage'), true)
  assert.strictEqual(canUseButton(buttonPermissions, 'crm.contact.import'), true)
  assert.strictEqual(canUseButton(buttonPermissions, 'crm.contact.export'), true)
  assert.strictEqual(canUseButton(buttonPermissions, 'crm.lead.create'), true)
})

test('缺少 buttonPermissions 字段时按既有权限编码兼容推导', () => {
  assert.strictEqual(canUseButton(undefined, 'member.role', ['member.manage']), true)
  assert.strictEqual(canUseButton(undefined, 'crm.customer.export', ['customer.export']), true)
  assert.strictEqual(canUseButton(undefined, 'crm.lead.assign', ['crm.manage']), true)
  assert.strictEqual(canUseButton(undefined, 'crm.lead.create', ['crm.lead.manage']), true)
  assert.strictEqual(canUseButton(undefined, 'crm.lead.convert', ['crm.lead.manage']), true)
  assert.strictEqual(canUseButton(undefined, 'crm.customer.create', ['crm.customer.manage']), true)
  assert.strictEqual(canUseButton(undefined, 'crm.customer.update', ['crm.customer.manage']), true)
  assert.strictEqual(canUseButton(undefined, 'crm.customer.delete', ['crm.customer.manage']), true)
  assert.strictEqual(canUseButton(undefined, 'crm.customer.transfer', ['crm.customer.transfer']), true)
  assert.strictEqual(canUseButton(undefined, 'crm.attachment.delete', ['crm.attachment.delete']), true)
  assert.strictEqual(canUseButton(undefined, 'crm.contract.amount.edit', ['crm.contract.amount.edit']), true)
  assert.strictEqual(canUseButton(undefined, 'crm.contract.void', ['crm.contract.void']), true)
  assert.strictEqual(canUseButton(undefined, 'crm.approval.approve', ['crm.approval.approve']), true)
  assert.strictEqual(canUseButton(undefined, 'crm.metrics.amount.view', ['crm.metrics.amount.view']), true)
  assert.strictEqual(canUseButton(undefined, 'crm.contact.manage', ['crm.customer.manage']), true)
  assert.strictEqual(canUseButton(undefined, 'crm.contact.import', ['crm.customer.manage']), true)
  assert.strictEqual(canUseButton(undefined, 'crm.contact.export', ['customer.export']), true)
  assert.strictEqual(canUseButton(undefined, 'crm.customer.export', ['crm.customer.manage']), false)
  assert.strictEqual(canUseButton(undefined, 'crm.contact.export', ['crm.customer.manage']), false)
})

test('线索页和筛选工具栏使用按钮权限 helper 控制导出、分配、新增和转客户入口', () => {
  const source = fs.readFileSync(path.join(__dirname, '../src/views/TenantLeads.vue'), 'utf8')
  const toolbarSource = fs.readFileSync(path.join(__dirname, '../src/views/tenant-leads/LeadFilterToolbar.vue'), 'utf8')

  assert.ok(source.includes("import buttonPermissionHelper from '../utils/buttonPermissions'"))
  assert.ok(source.includes(':can-use-tenant-button="canUseTenantButton"'))
  assert.ok(source.includes('canUseTenantButton(buttonCode)'))
  assert.ok(toolbarSource.includes("canUseTenantButton('crm.customer.export')"))
  assert.ok(toolbarSource.includes("canUseTenantButton('crm.lead.assign')"))
  assert.ok(toolbarSource.includes("canUseTenantButton('crm.lead.create')"))
  assert.ok(source.includes("canUseTenantButton('crm.lead.convert')"))
  assert.ok(source.includes('buttonPermissionHelper.canUseButton'))
})

test('客户页使用按钮权限 helper 控制新增、编辑和导出入口', () => {
  const source = fs.readFileSync(path.join(__dirname, '../src/views/TenantCustomers.vue'), 'utf8')
  const filterSource = fs.readFileSync(path.join(__dirname, '../src/views/tenant-customers/CustomerFilterBar.vue'), 'utf8')
  const tableSource = fs.readFileSync(path.join(__dirname, '../src/views/tenant-customers/CustomerTable.vue'), 'utf8')

  assert.ok(source.includes("import buttonPermissionHelper from '../utils/buttonPermissions'"))
  assert.ok(source.includes(':can-use-tenant-button="canUseTenantButton"'))
  assert.ok(source.includes('canUseTenantButton(buttonCode)'))
  assert.ok(filterSource.includes("canUseTenantButton('crm.customer.create')"))
  assert.ok(filterSource.includes("canUseTenantButton('crm.customer.export')"))
  assert.ok(tableSource.includes("canUseTenantButton('crm.customer.update')"))
  assert.ok(source.includes('buttonPermissionHelper.canUseButton'))
})

test('客户页使用按钮权限 helper 控制联系人维护和客户删除入口', () => {
  const source = fs.readFileSync(path.join(__dirname, '../src/views/TenantCustomers.vue'), 'utf8')
  const tableSource = fs.readFileSync(path.join(__dirname, '../src/views/tenant-customers/CustomerTable.vue'), 'utf8')

  assert.ok(source.includes("canUseTenantButton('crm.contact.manage')"))
  assert.ok(source.includes("canUseTenantButton('crm.contact.import')"))
  assert.ok(source.includes("canUseTenantButton('crm.contact.export')"))
  assert.ok(tableSource.includes("canUseTenantButton('crm.customer.delete')"))
  assert.ok(source.includes('deleteTenantCustomer('))
})

test('租户 API 已封装客户删除接口', () => {
  const source = fs.readFileSync(path.join(__dirname, '../src/api/tenant.js'), 'utf8')

  assert.ok(source.includes('export function deleteTenantCustomer(customerId)'))
  assert.ok(source.includes('request.delete(`/api/tenant/crm/customers/${customerId}`)'))
})
