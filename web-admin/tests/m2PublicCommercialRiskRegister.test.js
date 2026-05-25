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

test('M2 公开商用风险登记模板覆盖风险字段和关闭证据', () => {
  const source = readDoc('docs/m2-public-commercial-risk-register-template.md')

  assert(source.includes('M2 公开商用风险登记模板'))
  assert(source.includes('风险等级'))
  assert(source.includes('触发条件'))
  assert(source.includes('影响范围'))
  assert(source.includes('责任人角色'))
  assert(source.includes('关闭条件'))
  assert(source.includes('复核证据'))
  assert(source.includes('下一步优先项'))
})

test('M2 公开商用风险登记模板覆盖核心风险分类', () => {
  const source = readDoc('docs/m2-public-commercial-risk-register-template.md')
  const requiredItems = [
    'No-Go',
    'Conditional Go',
    '待验证门禁',
    '暂缓项',
    '租户隔离',
    '权限安全',
    '平台审计',
    '真实库门禁',
    '前端构建',
    '备份恢复',
    'Mock 支付边界'
  ]

  requiredItems.forEach((item) => {
    assert(source.includes(item), `缺少风险分类：${item}`)
  })
})

test('M2 公开商用风险登记模板不得把风险登记写成已完成', () => {
  const source = readDoc('docs/m2-public-commercial-risk-register-template.md')

  assert(source.includes('风险登记不是完成证明'))
  assert(source.includes('关闭前不得声明完成'))
  assert(source.includes('未执行门禁'))
  assert(source.includes('复核通过后关闭'))
  assert(!source.includes('真实库门禁已完成'))
  assert(!source.includes('所有风险已关闭'))
})

test('M2 公开商用风险登记模板不包含敏感凭证或生产连接信息', () => {
  const source = readDoc('docs/m2-public-commercial-risk-register-template.md')

  assert(source.includes('不得记录真实账号'))
  assert(source.includes('不得记录连接串'))
  assert(source.includes('不得记录 Token'))
  assert(!/jdbc:mysql:\/\//i.test(source))
  assert(!/password\s*=/i.test(source))
  assert(!/bearer\s+[a-z0-9._-]+/i.test(source))
  assert(!/(^|[^a-z])sk-[a-z0-9]{8,}/i.test(source))
  assert(!/(prod|production|生产库)[-_a-z0-9]*\.(mysql|db|rds|internal|corp)/i.test(source))
})
