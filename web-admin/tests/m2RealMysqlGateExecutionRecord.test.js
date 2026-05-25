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

test('M2 CI 真实库门禁执行记录模板覆盖必须执行的测试类别', () => {
  const source = readDoc('docs/m2-ci-real-mysql-gate-execution-record-template.md')

  assert(source.includes('M2 CI 真实库门禁执行记录模板'))
  assert(source.includes('租户隔离'))
  assert(source.includes('平台跨租户审计'))
  assert(source.includes('支付回调幂等'))
  assert(source.includes('套餐容量统计'))
  assert(source.includes('CRM 导入导出'))
  assert(source.includes('CRM 设置'))
  assert(source.includes('前端构建'))
  assert(source.includes('文档守卫'))
  assert(source.includes('RealMysqlTenantIsolationIntegrationTest'))
  assert(source.includes('RealMysqlPlatformCrossTenantAuditIntegrationTest'))
  assert(source.includes('RealMysqlPaymentCallbackIdempotencyIntegrationTest'))
  assert(source.includes('npm run build'))
})

test('M2 CI 真实库门禁执行记录模板包含结论、未执行原因和遗留风险字段', () => {
  const source = readDoc('docs/m2-ci-real-mysql-gate-execution-record-template.md')

  assert(source.includes('执行结论'))
  assert(source.includes('未执行原因'))
  assert(source.includes('跳过原因'))
  assert(source.includes('遗留风险'))
  assert(source.includes('执行环境代号'))
  assert(source.includes('参数来源'))
  assert(source.includes('非生产测试库确认'))
  assert(source.includes('失败阶段'))
  assert(source.includes('复跑结论'))
})

test('M2 CI 真实库门禁执行记录模板不包含敏感凭证或生产连接信息', () => {
  const source = readDoc('docs/m2-ci-real-mysql-gate-execution-record-template.md')

  assert(source.includes('不得记录真实账号密码'))
  assert(source.includes('不得记录连接串'))
  assert(source.includes('不得记录 Token'))
  assert(source.includes('不得记录生产地址'))
  assert(source.includes('不得记录完整 SQL'))
  assert(!/jdbc:mysql:\/\//i.test(source))
  assert(!/password\s*=/i.test(source))
  assert(!/bearer\s+[a-z0-9._-]+/i.test(source))
  assert(!/(^|[^a-z])sk-[a-z0-9]{8,}/i.test(source))
  assert(!/prod(uction)?[-_.]?(db|mysql|database)/i.test(source))
})
