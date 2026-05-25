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

test('M2 最终放行判定记录覆盖结论和核心证据', () => {
  const source = readDoc('docs/m2-final-release-decision.md')
  const requiredItems = [
    'M2 最终放行判定记录',
    'Conditional Go',
    'docs/m2-real-mysql-gate-risk-closure-review.md',
    'docs/m2-frontend-build-risk-closure-review.md',
    'docs/m2-platform-audit-gap-review.md',
    'docs/m2-backup-restore-actual-drill-record.md',
    'M2-RISK-001',
    'M2-RISK-002',
    'M2-RISK-003',
    'M2-RISK-004',
    'M2-RISK-005',
    'M2-RISK-006'
  ]

  requiredItems.forEach((item) => {
    assert(source.includes(item), `缺少最终判定证据：${item}`)
  })
})

test('M2 最终放行判定记录明确无 No-Go 且不伪装完全完成', () => {
  const source = readDoc('docs/m2-final-release-decision.md')

  assert(source.includes('No-Go 风险：无'))
  assert(source.includes('剩余 Conditional Go'))
  assert(source.includes('公开商用后优化项'))
  assert(source.includes('不声明完整备份恢复演练已完成'))
  assert(source.includes('不声明部门团队数据权限已完善'))
  assert(source.includes('不声明图表化报表和报表钻取已完成'))
  assert(!source.includes('所有风险已关闭'))
})

test('M2 最终放行判定记录不包含敏感凭证或生产连接信息', () => {
  const source = readDoc('docs/m2-final-release-decision.md')

  assert(source.includes('不得记录真实账号'))
  assert(source.includes('不得记录连接串'))
  assert(source.includes('不得记录 Token'))
  assert(!/jdbc:mysql:\/\//i.test(source))
  assert(!/password\s*=/i.test(source))
  assert(!/bearer\s+[a-z0-9._-]+/i.test(source))
  assert(!/(^|[^a-z])sk-[a-z0-9]{8,}/i.test(source))
  assert(!/(prod|production|生产库)[-_a-z0-9]*\.(mysql|db|rds|internal|corp)/i.test(source))
})
