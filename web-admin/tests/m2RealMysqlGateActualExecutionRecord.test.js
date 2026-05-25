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

test('M2 真实库门禁实际执行记录覆盖所有真实 MySQL 测试类和结果', () => {
  const source = readDoc('docs/m2-real-mysql-gate-actual-execution-record.md')
  const requiredItems = [
    'M2 真实库门禁实际执行记录',
    'RealMysqlTenantIsolationIntegrationTest',
    'RealMysqlMemberIsolationIntegrationTest',
    'RealMysqlCrmImportExportIsolationIntegrationTest',
    'RealMysqlCrmSettingsIntegrationTest',
    'RealMysqlPaymentCallbackIdempotencyIntegrationTest',
    'RealMysqlPlatformCrossTenantAuditIntegrationTest',
    'Tests run: 22',
    'Failures: 0',
    'Errors: 0',
    'Skipped: 0',
    'BUILD SUCCESS'
  ]

  requiredItems.forEach((item) => {
    assert(source.includes(item), `缺少执行记录项：${item}`)
  })
})

test('M2 真实库门禁实际执行记录覆盖非生产确认和风险回填', () => {
  const source = readDoc('docs/m2-real-mysql-gate-actual-execution-record.md')

  assert(source.includes('非生产测试库确认'))
  assert(source.includes('参数来源'))
  assert(source.includes('执行环境代号'))
  assert(source.includes('M2-RISK-001'))
  assert(source.includes('待复核'))
  assert(source.includes('失败阶段'))
  assert(source.includes('复跑计划'))
})

test('M2 真实库门禁实际执行记录不包含敏感凭证或生产连接信息', () => {
  const source = readDoc('docs/m2-real-mysql-gate-actual-execution-record.md')

  assert(source.includes('不得记录真实账号'))
  assert(source.includes('不得记录连接串'))
  assert(source.includes('不得记录 Token'))
  assert(!/jdbc:mysql:\/\//i.test(source))
  assert(!/password\s*=/i.test(source))
  assert(!/bearer\s+[a-z0-9._-]+/i.test(source))
  assert(!/(^|[^a-z])sk-[a-z0-9]{8,}/i.test(source))
  assert(!/(prod|production|生产库)[-_a-z0-9]*\.(mysql|db|rds|internal|corp)/i.test(source))
})
