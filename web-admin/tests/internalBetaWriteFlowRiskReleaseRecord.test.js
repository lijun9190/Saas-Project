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

test('M1 写入链路风险放行记录覆盖关键风险类型和分级', () => {
  const source = readDoc('docs/internal-beta-write-flow-risk-release-2026-05-24.md')

  assert(source.includes('RISK-RELEASE-M1-20260524-001'))
  assert(source.includes('租户隔离'))
  assert(source.includes('权限越权'))
  assert(source.includes('套餐绕过'))
  assert(source.includes('审计缺失'))
  assert(source.includes('数据清理风险'))
  assert(source.includes('P0'))
  assert(source.includes('P1'))
  assert(source.includes('P2'))
})

test('M1 写入链路风险放行记录明确阻断和受控绕行口径', () => {
  const source = readDoc('docs/internal-beta-write-flow-risk-release-2026-05-24.md')

  assert(source.includes('阻断首批试用'))
  assert(source.includes('受控绕行'))
  assert(source.includes('负责人'))
  assert(source.includes('复验时间'))
  assert(source.includes('最终放行结论'))
  assert(source.includes('不得执行清库'))
  assert(source.includes('不得执行删表'))
  assert(source.includes('不得执行截断表'))
})

test('M1 写入链路风险放行记录不包含敏感凭证或业务明细', () => {
  const source = readDoc('docs/internal-beta-write-flow-risk-release-2026-05-24.md')

  assert(source.includes('不得记录真实账号密码'))
  assert(source.includes('不得记录连接串'))
  assert(source.includes('不得记录 Token'))
  assert(source.includes('不得记录业务明细'))
  assert(!/password\s*=/i.test(source))
  assert(!/jdbc:mysql:\/\//i.test(source))
  assert(!/bearer\s+[a-z0-9._-]+/i.test(source))
  assert(!/(^|[^a-z])sk-[a-z0-9]{8,}/i.test(source))
})
