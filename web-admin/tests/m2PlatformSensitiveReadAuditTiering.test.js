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

test('M2 平台高敏只读入口审计分层清单覆盖关键入口和分层口径', () => {
  const source = readDoc('docs/m2-platform-sensitive-read-audit-tiering.md')

  assert(source.includes('P1 必须写审计'))
  assert(source.includes('P2 策略登记'))
  assert(source.includes('P3 角色校验'))
  assert(source.includes('生产健康检查'))
  assert(source.includes('平台概览统计'))
  assert(source.includes('平台租户列表'))
  assert(source.includes('订阅到期列表'))
  assert(source.includes('生产健康告警'))
})

test('M2 平台高敏只读入口审计分层清单明确动作策略和升级条件', () => {
  const source = readDoc('docs/m2-platform-sensitive-read-audit-tiering.md')

  assert(source.includes('tenant.detail_viewed'))
  assert(source.includes('order.detail_viewed'))
  assert(source.includes('platform.health_viewed'))
  assert(source.includes('platform.overview_viewed'))
  assert(source.includes('导出'))
  assert(source.includes('钻取'))
  assert(source.includes('异常详情'))
})

test('M2 平台高敏只读入口审计分层清单不包含敏感凭证或业务明细', () => {
  const source = readDoc('docs/m2-platform-sensitive-read-audit-tiering.md')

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
