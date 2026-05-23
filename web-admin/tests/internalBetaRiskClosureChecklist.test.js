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

test('M1 首批试用风险处置闭环清单覆盖风险分级和放行口径', () => {
  const source = readDoc('docs/internal-beta-risk-closure-checklist.md')

  assert(source.includes('P0'))
  assert(source.includes('P1'))
  assert(source.includes('P2'))
  assert(source.includes('阻断试用'))
  assert(source.includes('不得进入首批试用'))
  assert(source.includes('受控绕行'))
  assert(source.includes('放行结论'))
  assert(source.includes('复验要求'))
  assert(source.includes('负责人'))
})

test('M1 首批试用风险处置闭环清单覆盖主要风险来源', () => {
  const source = readDoc('docs/internal-beta-risk-closure-checklist.md')

  assert(source.includes('真实测试库执行'))
  assert(source.includes('内测问题登记'))
  assert(source.includes('人工运营记录'))
  assert(source.includes('多租户隔离'))
  assert(source.includes('权限边界'))
  assert(source.includes('套餐权益'))
  assert(source.includes('Mock 支付'))
  assert(source.includes('审计日志'))
  assert(source.includes('CRM 主流程'))
})

test('M1 首批试用风险处置闭环清单不包含敏感凭证或生产连接信息', () => {
  const source = readDoc('docs/internal-beta-risk-closure-checklist.md')

  assert(source.includes('脱敏'))
  assert(source.includes('不得记录真实账号密码'))
  assert(source.includes('不得记录连接串'))
  assert(source.includes('不得记录 Token'))
  assert(!/password\s*=/i.test(source))
  assert(!/jdbc:mysql:\/\//i.test(source))
  assert(!/bearer\s+[a-z0-9._-]+/i.test(source))
  assert(!/(^|[^a-z])sk-[a-z0-9]{8,}/i.test(source))
})
