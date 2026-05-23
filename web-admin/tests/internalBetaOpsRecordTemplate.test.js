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

test('M1 人工运营记录模板覆盖允许人工处理的运营动作', () => {
  const source = readDoc('docs/internal-beta-ops-record-template.md')

  assert(source.includes('人工开通'))
  assert(source.includes('线下收款'))
  assert(source.includes('套餐调整'))
  assert(source.includes('退款'))
  assert(source.includes('异常订单'))
  assert(source.includes('问题处置'))
  assert(source.includes('Mock 支付'))
  assert(source.includes('人工确认'))
  assert(source.includes('不得绕过审计'))
  assert(source.includes('操作人'))
  assert(source.includes('操作原因'))
  assert(source.includes('审计关联'))
})

test('M1 人工运营记录模板不包含敏感凭证或生产连接信息', () => {
  const source = readDoc('docs/internal-beta-ops-record-template.md')

  assert(!/password\s*=/i.test(source))
  assert(!/jdbc:mysql:\/\//i.test(source))
  assert(!/bearer\s+[a-z0-9._-]+/i.test(source))
  assert(!/(^|[^a-z])sk-[a-z0-9]{8,}/i.test(source))
})
