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

test('M2 真实库门禁受控执行提示清单覆盖执行前提和参数边界', () => {
  const source = readDoc('docs/m2-real-mysql-gate-controlled-run-checklist.md')

  assert(source.includes('M2 真实库门禁受控执行提示清单'))
  assert(source.includes('非生产测试库确认'))
  assert(source.includes('非敏感参数'))
  assert(source.includes('参数来源'))
  assert(source.includes('执行环境代号'))
  assert(source.includes('不得记录真实账号'))
  assert(source.includes('不得记录连接串'))
  assert(source.includes('不得记录 Token'))
})

test('M2 真实库门禁受控执行提示清单覆盖门禁执行顺序和回填记录', () => {
  const source = readDoc('docs/m2-real-mysql-gate-controlled-run-checklist.md')
  const requiredItems = [
    'RealMysqlTenantIsolationIntegrationTest',
    'RealMysqlMemberIsolationIntegrationTest',
    'RealMysqlCrmImportExportIsolationIntegrationTest',
    'RealMysqlCrmSettingsIntegrationTest',
    'RealMysqlPaymentCallbackIdempotencyIntegrationTest',
    'RealMysqlPlatformCrossTenantAuditIntegrationTest',
    'npm run build',
    '执行记录回填',
    '失败阶段',
    '复跑计划'
  ]

  requiredItems.forEach((item) => {
    assert(source.includes(item), `缺少执行项：${item}`)
  })
})

test('M2 真实库门禁受控执行提示清单明确禁止危险数据库和 Git 操作', () => {
  const source = readDoc('docs/m2-real-mysql-gate-controlled-run-checklist.md')

  assert(source.includes('禁止危险操作'))
  assert(source.includes('不得清库'))
  assert(source.includes('不得删表'))
  assert(source.includes('不得截断表'))
  assert(source.includes('不得重置仓库'))
  assert(source.includes('不得强制推送'))
  assert(source.includes('需要用户明确确认'))
})

test('M2 真实库门禁受控执行提示清单不包含敏感凭证或生产连接信息', () => {
  const source = readDoc('docs/m2-real-mysql-gate-controlled-run-checklist.md')

  assert(!/jdbc:mysql:\/\//i.test(source))
  assert(!/password\s*=/i.test(source))
  assert(!/bearer\s+[a-z0-9._-]+/i.test(source))
  assert(!/(^|[^a-z])sk-[a-z0-9]{8,}/i.test(source))
  assert(!/(prod|production|生产库)[-_a-z0-9]*\.(mysql|db|rds|internal|corp)/i.test(source))
})
