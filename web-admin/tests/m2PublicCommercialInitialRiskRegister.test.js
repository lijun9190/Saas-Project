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

test('M2 公开商用风险初始登记覆盖必要字段和状态', () => {
  const source = readDoc('docs/m2-public-commercial-initial-risk-register.md')

  assert(source.includes('M2 公开商用风险初始登记'))
  assert(source.includes('风险编号'))
  assert(source.includes('风险等级'))
  assert(source.includes('当前状态'))
  assert(source.includes('关闭条件'))
  assert(source.includes('复核证据'))
  assert(source.includes('下一步优先项'))
  assert(source.includes('未关闭'))
})

test('M2 公开商用风险初始登记覆盖当前最小风险集', () => {
  const source = readDoc('docs/m2-public-commercial-initial-risk-register.md')
  const requiredItems = [
    'M2-RISK-001',
    '真实库门禁实际执行',
    'M2-RISK-002',
    '前端构建执行记录',
    'M2-RISK-003',
    '备份恢复实际演练',
    'M2-RISK-004',
    '平台审计缺口复核',
    'M2-RISK-005',
    '部门团队数据权限',
    'M2-RISK-006',
    '图表化报表和报表钻取'
  ]

  requiredItems.forEach((item) => {
    assert(source.includes(item), `缺少初始风险：${item}`)
  })
})

test('M2 公开商用风险初始登记不把未关闭风险写成完成', () => {
  const source = readDoc('docs/m2-public-commercial-initial-risk-register.md')

  assert(source.includes('待验证门禁'))
  assert(source.includes('Conditional Go'))
  assert(source.includes('暂缓项'))
  assert(source.includes('未执行门禁关闭前不得声明完成'))
  assert(source.includes('复核通过后关闭'))
  assert(!source.includes('所有风险已关闭'))
  assert(!source.includes('真实库门禁已通过'))
})

test('M2 公开商用风险初始登记不包含敏感凭证或生产连接信息', () => {
  const source = readDoc('docs/m2-public-commercial-initial-risk-register.md')

  assert(source.includes('不得记录真实账号'))
  assert(source.includes('不得记录连接串'))
  assert(source.includes('不得记录 Token'))
  assert(!/jdbc:mysql:\/\//i.test(source))
  assert(!/password\s*=/i.test(source))
  assert(!/bearer\s+[a-z0-9._-]+/i.test(source))
  assert(!/(^|[^a-z])sk-[a-z0-9]{8,}/i.test(source))
  assert(!/(prod|production|生产库)[-_a-z0-9]*\.(mysql|db|rds|internal|corp)/i.test(source))
})
