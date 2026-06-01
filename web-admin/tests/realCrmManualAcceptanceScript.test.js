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

function readDoc(relativePath) {
  return fs.readFileSync(path.join(__dirname, '..', '..', relativePath), 'utf8')
}

test('准商业手工验收脚本覆盖核心 CRM 流程和 No-Go 条件', () => {
  const source = readDoc('docs/real-crm-manual-acceptance-script.md')

  ;['线索', '客户', '商机', '报价', '合同', '工单', '报表', '自动化', '权限'].forEach(keyword => {
    assert(source.includes(keyword))
  })
  ;['账号角色', '操作步骤', '预期结果', 'No-Go 条件'].forEach(keyword => {
    assert(source.includes(keyword))
  })
  assert(source.includes('真实支付'))
  assert(source.includes('外部沟通系统'))
  assert(source.includes('Go'))
  assert(source.includes('Conditional Go'))
  assert(source.includes('No-Go'))
})

test('准商业手工验收脚本不包含敏感凭证或生产连接信息', () => {
  const source = readDoc('docs/real-crm-manual-acceptance-script.md')

  assert(source.includes('不记录真实账号密码'))
  assert(source.includes('不记录真实客户资料'))
  assert(source.includes('Token'))
  assert(!/password\s*=/i.test(source))
  assert(!/jdbc:mysql:\/\//i.test(source))
  assert(!/bearer\s+[a-z0-9._-]+/i.test(source))
  assert(!/(^|[^a-z])sk-[a-z0-9]{8,}/i.test(source))
})
