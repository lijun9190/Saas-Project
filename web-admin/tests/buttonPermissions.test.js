const assert = require('assert')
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
    crm: ['crm.customer.export']
  }

  assert.strictEqual(canUseButton(buttonPermissions, 'member.invite'), true)
  assert.strictEqual(canUseButton(buttonPermissions, 'member.role'), false)
  assert.strictEqual(canUseButton(buttonPermissions, 'crm.customer.export'), true)
})

test('缺少 buttonPermissions 字段时按既有权限编码兼容推导', () => {
  assert.strictEqual(canUseButton(undefined, 'member.role', ['member.manage']), true)
  assert.strictEqual(canUseButton(undefined, 'crm.customer.export', ['customer.export']), true)
  assert.strictEqual(canUseButton(undefined, 'crm.lead.assign', ['crm.manage']), true)
  assert.strictEqual(canUseButton(undefined, 'crm.customer.export', ['crm.customer.manage']), false)
})
