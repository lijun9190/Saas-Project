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

test('M2 真实库门禁风险关闭复核记录覆盖风险编号和执行证据', () => {
  const source = readDoc('docs/m2-real-mysql-gate-risk-closure-review.md')

  assert(source.includes('M2 真实库门禁风险关闭复核记录'))
  assert(source.includes('M2-RISK-001'))
  assert(source.includes('docs/m2-real-mysql-gate-actual-execution-record.md'))
  assert(source.includes('Tests run: 22'))
  assert(source.includes('Failures: 0'))
  assert(source.includes('Errors: 0'))
  assert(source.includes('Skipped: 0'))
  assert(source.includes('关闭结论'))
  assert(source.includes('已关闭'))
})

test('M2 真实库门禁风险关闭复核记录覆盖门禁范围和复跑条件', () => {
  const source = readDoc('docs/m2-real-mysql-gate-risk-closure-review.md')
  const requiredItems = [
    '租户隔离',
    '成员隔离',
    'CRM 导入导出',
    'CRM 设置',
    'Mock 支付回调幂等',
    '平台跨租户审计',
    '后续修改核心逻辑后重新执行',
    '不替代备份恢复演练',
    '不替代最终放行判定'
  ]

  requiredItems.forEach((item) => {
    assert(source.includes(item), `缺少复核项：${item}`)
  })
})

test('M2 真实库门禁风险关闭复核记录不包含敏感凭证或生产连接信息', () => {
  const source = readDoc('docs/m2-real-mysql-gate-risk-closure-review.md')

  assert(source.includes('不得记录真实账号'))
  assert(source.includes('不得记录连接串'))
  assert(source.includes('不得记录 Token'))
  assert(!/jdbc:mysql:\/\//i.test(source))
  assert(!/password\s*=/i.test(source))
  assert(!/bearer\s+[a-z0-9._-]+/i.test(source))
  assert(!/(^|[^a-z])sk-[a-z0-9]{8,}/i.test(source))
  assert(!/(prod|production|生产库)[-_a-z0-9]*\.(mysql|db|rds|internal|corp)/i.test(source))
})
