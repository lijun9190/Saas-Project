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

test('M1 首批试用放行门禁清单覆盖关键门禁项', () => {
  const source = readDoc('docs/internal-beta-release-gate-checklist.md')

  assert(source.includes('GATE-M1-20260524-001'))
  assert(source.includes('真实库验收'))
  assert(source.includes('权限边界'))
  assert(source.includes('多租户隔离'))
  assert(source.includes('CRM 主流程'))
  assert(source.includes('套餐权益'))
  assert(source.includes('审计'))
  assert(source.includes('人工运营'))
})

test('M1 首批试用放行门禁清单明确放行材料和阻断口径', () => {
  const source = readDoc('docs/internal-beta-release-gate-checklist.md')

  assert(source.includes('必须通过项'))
  assert(source.includes('可受控绕行项'))
  assert(source.includes('阻断项'))
  assert(source.includes('负责人'))
  assert(source.includes('复验材料'))
  assert(source.includes('最终放行结论'))
  assert(source.includes('M1 首批小团队试用目标已达成'))
  assert(source.includes('前端浏览器复验'))
  assert(source.includes('受控观察项'))
  assert(source.includes('P0/P1 风险：0'))
})

test('M1 首批试用放行门禁清单不包含敏感凭证或业务明细', () => {
  const source = readDoc('docs/internal-beta-release-gate-checklist.md')

  assert(source.includes('不得记录真实账号密码'))
  assert(source.includes('不得记录连接串'))
  assert(source.includes('不得记录 Token'))
  assert(source.includes('不得记录业务明细'))
  assert(!/password\s*=/i.test(source))
  assert(!/jdbc:mysql:\/\//i.test(source))
  assert(!/bearer\s+[a-z0-9._-]+/i.test(source))
  assert(!/(^|[^a-z])sk-[a-z0-9]{8,}/i.test(source))
})
