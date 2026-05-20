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
})

test('按服务端按钮分组判断成员和客户按钮权限', () => {
  const buttonPermissions = {
    member: ['member.invite', 'member.status'],
    crm: ['crm.customer.export', 'crm.customer.create', 'crm.lead.create']
  }

  assert.strictEqual(canUseButton(buttonPermissions, 'member.invite'), true)
  assert.strictEqual(canUseButton(buttonPermissions, 'member.role'), false)
  assert.strictEqual(canUseButton(buttonPermissions, 'crm.customer.export'), true)
  assert.strictEqual(canUseButton(buttonPermissions, 'crm.customer.create'), true)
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
  assert.strictEqual(canUseButton(undefined, 'crm.customer.export', ['crm.customer.manage']), false)
})

test('线索页使用按钮权限 helper 控制导出、分配、新增和转客户入口', () => {
  const source = fs.readFileSync(path.join(__dirname, '../src/views/TenantLeads.vue'), 'utf8')

  assert.ok(source.includes("import buttonPermissionHelper from '../utils/buttonPermissions'"))
  assert.ok(source.includes('canUseTenantButton(buttonCode)'))
  assert.ok(source.includes("canUseTenantButton('crm.customer.export')"))
  assert.ok(source.includes("canUseTenantButton('crm.lead.assign')"))
  assert.ok(source.includes("canUseTenantButton('crm.lead.create')"))
  assert.ok(source.includes("canUseTenantButton('crm.lead.convert')"))
  assert.ok(source.includes('buttonPermissionHelper.canUseButton'))
})

test('客户页使用按钮权限 helper 控制新增、编辑和导出入口', () => {
  const source = fs.readFileSync(path.join(__dirname, '../src/views/TenantCustomers.vue'), 'utf8')

  assert.ok(source.includes("import buttonPermissionHelper from '../utils/buttonPermissions'"))
  assert.ok(source.includes('canUseTenantButton(buttonCode)'))
  assert.ok(source.includes("canUseTenantButton('crm.customer.create')"))
  assert.ok(source.includes("canUseTenantButton('crm.customer.update')"))
  assert.ok(source.includes("canUseTenantButton('crm.customer.export')"))
  assert.ok(source.includes('buttonPermissionHelper.canUseButton'))
})
