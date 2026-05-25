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

test('M2 公开商用收口复盘清单覆盖已达成、待验证、暂缓和不可放行条件', () => {
  const source = readDoc('docs/m2-public-commercial-closure-review-checklist.md')

  assert(source.includes('M2 公开商用收口复盘清单'))
  assert(source.includes('已达成能力'))
  assert(source.includes('待验证门禁'))
  assert(source.includes('暂缓项'))
  assert(source.includes('不可放行条件'))
  assert(source.includes('下一步优先项'))
})

test('M2 公开商用收口复盘清单覆盖公开商用核心维度', () => {
  const source = readDoc('docs/m2-public-commercial-closure-review-checklist.md')
  const requiredItems = [
    '租户隔离',
    '权限安全',
    '平台审计',
    '运营分析',
    'CI 真实库门禁',
    '备份恢复',
    '前端构建',
    '真实 MySQL',
    'JWT 登出强制失效',
    '登录失败限流',
    'Mock 支付边界',
    '普通租户访问平台接口',
    '审计缺失'
  ]

  requiredItems.forEach((item) => {
    assert(source.includes(item), `缺少收口维度：${item}`)
  })
})

test('M2 公开商用收口复盘清单不得把未执行门禁写成已完成', () => {
  const source = readDoc('docs/m2-public-commercial-closure-review-checklist.md')

  assert(source.includes('CI 真实库门禁实际执行'))
  assert(source.includes('待验证'))
  assert(source.includes('不得声明完成'))
  assert(!source.includes('CI 真实库门禁实际执行已完成'))
  assert(!source.includes('真实 MySQL 门禁已通过'))
})

test('M2 公开商用收口复盘清单不包含敏感凭证或生产连接信息', () => {
  const source = readDoc('docs/m2-public-commercial-closure-review-checklist.md')

  assert(source.includes('不得记录真实账号'))
  assert(source.includes('不得记录连接串'))
  assert(source.includes('不得记录 Token'))
  assert(!/jdbc:mysql:\/\//i.test(source))
  assert(!/password\s*=/i.test(source))
  assert(!/bearer\s+[a-z0-9._-]+/i.test(source))
  assert(!/(^|[^a-z])sk-[a-z0-9]{8,}/i.test(source))
  assert(!/(prod|production|生产库)[-_a-z0-9]*\.(mysql|db|rds|internal|corp)/i.test(source))
})
