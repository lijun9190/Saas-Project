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

test('M2 放行门禁判定记录覆盖三类放行结论和证据来源', () => {
  const source = readDoc('docs/m2-release-gate-decision-record-template.md')

  assert(source.includes('M2 放行门禁判定记录模板'))
  assert(source.includes('Go'))
  assert(source.includes('Conditional Go'))
  assert(source.includes('No-Go'))
  assert(source.includes('证据来源'))
  assert(source.includes('复核人'))
  assert(source.includes('判定时间'))
  assert(source.includes('下一步优先项'))
})

test('M2 放行门禁判定记录覆盖核心门禁项', () => {
  const source = readDoc('docs/m2-release-gate-decision-record-template.md')
  const gates = [
    '租户隔离',
    '权限安全',
    '平台审计',
    'CI 真实库门禁',
    '真实 MySQL',
    '前端构建',
    '备份恢复',
    'Mock 支付边界',
    '敏感信息脱敏'
  ]

  gates.forEach((gate) => {
    assert(source.includes(gate), `缺少门禁项：${gate}`)
  })
})

test('M2 放行门禁判定记录明确不可放行条件和未执行门禁边界', () => {
  const source = readDoc('docs/m2-release-gate-decision-record-template.md')

  assert(source.includes('不可放行条件'))
  assert(source.includes('未执行门禁不得判定为 Go'))
  assert(source.includes('普通租户访问平台接口'))
  assert(source.includes('审计缺失'))
  assert(source.includes('不得声明通过'))
  assert(!source.includes('真实 MySQL 门禁已通过'))
  assert(!source.includes('CI 真实库门禁实际执行已完成'))
})

test('M2 放行门禁判定记录不包含敏感凭证或生产连接信息', () => {
  const source = readDoc('docs/m2-release-gate-decision-record-template.md')

  assert(source.includes('不得记录真实账号'))
  assert(source.includes('不得记录连接串'))
  assert(source.includes('不得记录 Token'))
  assert(!/jdbc:mysql:\/\//i.test(source))
  assert(!/password\s*=/i.test(source))
  assert(!/bearer\s+[a-z0-9._-]+/i.test(source))
  assert(!/(^|[^a-z])sk-[a-z0-9]{8,}/i.test(source))
  assert(!/(prod|production|生产库)[-_a-z0-9]*\.(mysql|db|rds|internal|corp)/i.test(source))
})
