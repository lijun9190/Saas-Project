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

test('M2 平台审计缺口复核记录覆盖主要平台入口', () => {
  const source = readDoc('docs/m2-platform-audit-gap-review.md')
  const requiredItems = [
    'M2 平台审计缺口复核记录',
    'M2-RISK-004',
    '平台租户详情',
    '平台租户列表',
    '平台用户管理',
    '平台订单详情',
    '订阅到期',
    '生产健康检查',
    '生产健康告警',
    '支付对账',
    '平台概览',
    '租户健康度',
    '使用趋势',
    '留存',
    '高敏只读入口'
  ]

  requiredItems.forEach((item) => {
    assert(source.includes(item), `缺少平台审计入口：${item}`)
  })
})

test('M2 平台审计缺口复核记录明确复核结论和后续观察项', () => {
  const source = readDoc('docs/m2-platform-audit-gap-review.md')

  assert(source.includes('复核结论'))
  assert(source.includes('已关闭'))
  assert(source.includes('P0/P1 未关闭缺口'))
  assert(source.includes('未发现'))
  assert(source.includes('P2 保留回归'))
  assert(source.includes('后续增强项'))
  assert(source.includes('不替代最终放行判定'))
})

test('M2 平台审计缺口复核记录不包含敏感凭证或生产连接信息', () => {
  const source = readDoc('docs/m2-platform-audit-gap-review.md')

  assert(source.includes('不得记录真实账号'))
  assert(source.includes('不得记录连接串'))
  assert(source.includes('不得记录 Token'))
  assert(!/jdbc:mysql:\/\//i.test(source))
  assert(!/password\s*=/i.test(source))
  assert(!/bearer\s+[a-z0-9._-]+/i.test(source))
  assert(!/(^|[^a-z])sk-[a-z0-9]{8,}/i.test(source))
  assert(!/(prod|production|生产库)[-_a-z0-9]*\.(mysql|db|rds|internal|corp)/i.test(source))
})
