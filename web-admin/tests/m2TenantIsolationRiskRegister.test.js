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

test('plan.md 已把 8.12 推进到 M2 第一阶段已完成事项并切到 8.13', () => {
  const source = readDoc('plan.md')

  assert(source.includes('任务编号：`8.1`'))
  assert(source.includes('M2 统一租户隔离风险清单'))
  assert(source.includes('`[已完成]` 输出 M2 统一租户隔离风险清单和下一轮最小修复切口'))
  assert(source.includes('docs/m2-tenant-isolation-risk-register.md'))
  assert(source.includes('任务编号：`8.2`'))
  assert(source.includes('优先收敛线索写入入口'))
  assert(source.includes('任务编号：`8.3`'))
  assert(source.includes('优先收敛客户写入入口'))
  assert(source.includes('任务编号：`8.4`'))
  assert(source.includes('优先收敛商机写入入口'))
  assert(source.includes('任务编号：`8.5`'))
  assert(source.includes('优先收敛跟进任务显式状态写入入口'))
  assert(source.includes('任务编号：`8.6`'))
  assert(source.includes('优先收敛线索跟进改期自动待办写入入口'))
  assert(source.includes('任务编号：`8.7`'))
  assert(source.includes('优先收敛线索转客户关闭未完成待办写入入口'))
  assert(source.includes('任务编号：`8.8`'))
  assert(source.includes('优先收敛商机自动待办同步写入入口'))
  assert(source.includes('任务编号：`8.9`'))
  assert(source.includes('优先收敛客户联系人主联系人写入入口'))
  assert(source.includes('任务编号：`8.10`'))
  assert(source.includes('优先收敛成员销售目标租户封装'))
  assert(source.includes('成员目标查询纳入 `TenantScopedQueryFactory`'))
  assert(source.includes('任务编号：`8.11`'))
  assert(source.includes('优先收敛套餐容量统计租户封装'))
  assert(source.includes('客户、成员和线索容量统计改为复用 `TenantScopedQueryFactory`'))
  assert(source.includes('任务编号：`8.12`'))
  assert(source.includes('M2 CI 真实库验证清单收敛'))
  assert(source.includes('docs/m2-ci-real-mysql-verification-checklist.md'))
  assert(source.includes('真实 MySQL 集成测试、默认跳过条件和显式启用参数'))
  assert(source.includes('任务编号：`8.13`'))
  assert(source.includes('M2 生产监控健康检查最小切口'))
  assert(source.includes('进入 8.13 M2 生产监控健康检查最小切口'))
})
