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

test('M2 统一租户隔离风险清单覆盖公开商用前的核心扫描范围', () => {
  const source = readDoc('docs/m2-tenant-isolation-risk-register.md')

  assert(source.includes('M2 统一租户隔离风险清单'))
  assert(source.includes('TenantScopedQueryFactory'))
  assert(source.includes('SaasConsoleQueryService'))
  assert(source.includes('PlanEntitlementService'))
  assert(source.includes('SecurityUsers'))
  assert(source.includes('平台跨租户运营入口'))
  assert(source.includes('真实 MySQL'))
})

test('M2 统一租户隔离风险清单明确风险分级和下一轮最小修复切口', () => {
  const source = readDoc('docs/m2-tenant-isolation-risk-register.md')

  assert(source.includes('P0'))
  assert(source.includes('P1'))
  assert(source.includes('P2'))
  assert(source.includes('手写 tenant_id'))
  assert(source.includes('selectById'))
  assert(source.includes('updateById'))
  assert(source.includes('deleteById'))
  assert(source.includes('下一轮最小修复切口'))
})

test('M2 统一租户隔离风险清单不包含敏感凭证或生产连接信息', () => {
  const source = readDoc('docs/m2-tenant-isolation-risk-register.md')

  assert(source.includes('不得记录真实账号密码'))
  assert(source.includes('不得记录连接串'))
  assert(source.includes('不得记录 Token'))
  assert(!/password\s*=/i.test(source))
  assert(!/jdbc:mysql:\/\//i.test(source))
  assert(!/bearer\s+[a-z0-9._-]+/i.test(source))
  assert(!/(^|[^a-z])sk-[a-z0-9]{8,}/i.test(source))
})

test('M2 CI 真实库验证清单覆盖公开商用门禁且不记录敏感信息', () => {
  const source = readDoc('docs/m2-ci-real-mysql-verification-checklist.md')

  assert(source.includes('M2 CI 真实库验证清单'))
  assert(source.includes('RealMysqlTenantIsolationIntegrationTest'))
  assert(source.includes('RealMysqlMemberIsolationIntegrationTest'))
  assert(source.includes('RealMysqlCrmImportExportIsolationIntegrationTest'))
  assert(source.includes('RealMysqlCrmSettingsIntegrationTest'))
  assert(source.includes('RealMysqlPaymentCallbackIdempotencyIntegrationTest'))
  assert(source.includes('RealMysqlPlatformCrossTenantAuditIntegrationTest'))
  assert(source.includes('saas.mysql.integration.enabled'))
  assert(source.includes('saas.mysql.integration.url'))
  assert(source.includes('saas.mysql.integration.user'))
  assert(source.includes('saas.mysql.integration.password'))
  assert(source.includes('测试库名称必须包含 `test` 或 `integration`'))
  assert(source.includes('不得记录真实账号密码'))
  assert(source.includes('不得记录连接串'))
  assert(source.includes('不得记录 Token'))
  assert(source.includes('npm run build'))
  assert(source.includes('mvn -f backend\\pom.xml -pl saas-admin-api test'))
  assert(!/jdbc:mysql:\/\//i.test(source))
  assert(!/password\s*=/i.test(source))
  assert(!/bearer\s+[a-z0-9._-]+/i.test(source))
  assert(!/(^|[^a-z])sk-[a-z0-9]{8,}/i.test(source))
})

test('plan.md 已重置为 CRM 深水区目标八连续执行单', () => {
  const source = readDoc('plan.md')

  assert(source.includes('当前阶段：CRM 深水区能力补齐规划已重置'))
  assert(source.includes('### 8.1'))
  assert(source.includes('后端全量测试失败治理'))
  assert(source.includes('### 8.2'))
  assert(source.includes('前端全量行为测试和构建'))
  assert(source.includes('### 8.3'))
  assert(source.includes('准商业手工验收脚本'))
  assert(source.includes('### 8.4'))
  assert(source.includes('风险登记和发布边界更新'))
  assert(source.includes('docs/real-crm-manual-acceptance-script.md'))
  assert(source.includes('docs/real-crm-risk-register.md'))
  assert(source.includes('真实支付、邮件、电话、短信、日历、企微、钉钉、飞书、原生 App、生产部署'))
})
