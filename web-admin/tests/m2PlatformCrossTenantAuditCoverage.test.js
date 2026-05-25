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

test('M2 平台跨租户审计覆盖清单列出关键平台入口和审计结论', () => {
  const source = readDoc('docs/m2-platform-cross-tenant-audit-coverage.md')

  assert(source.includes('平台租户详情'))
  assert(source.includes('平台订单详情'))
  assert(source.includes('异常订单处理'))
  assert(source.includes('租户启停用'))
  assert(source.includes('订阅到期降级'))
  assert(source.includes('生产健康检查'))
  assert(source.includes('生产健康告警'))
  assert(source.includes('覆盖状态'))
  assert(source.includes('审计动作'))
  assert(source.includes('缺口等级'))
})

test('M2 平台跨租户审计覆盖清单明确高风险缺口和下一步', () => {
  const source = readDoc('docs/m2-platform-cross-tenant-audit-coverage.md')

  assert(source.includes('P0'))
  assert(source.includes('P1'))
  assert(source.includes('P2'))
  assert(source.includes('已覆盖'))
  assert(source.includes('待补齐'))
  assert(source.includes('下一轮最小切口'))
  assert(source.includes('平台跨租户操作'))
  assert(source.includes('普通租户不得访问'))
})

test('M2 平台跨租户审计覆盖清单不包含敏感凭证或业务明细', () => {
  const source = readDoc('docs/m2-platform-cross-tenant-audit-coverage.md')

  assert(source.includes('不得记录数据库密码'))
  assert(source.includes('不得记录连接串'))
  assert(source.includes('不得记录 Token'))
  assert(source.includes('不得记录真实客户数据'))
  assert(source.includes('脱敏'))
  assert(!/password\s*=/i.test(source))
  assert(!/jdbc:mysql:\/\//i.test(source))
  assert(!/bearer\s+[a-z0-9._-]+/i.test(source))
  assert(!/(^|[^a-z])sk-[a-z0-9]{8,}/i.test(source))
})
