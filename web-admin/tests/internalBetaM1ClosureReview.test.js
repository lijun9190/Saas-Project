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

test('M1 收口状态复盘覆盖当前材料和未放行原因', () => {
  const source = readDoc('docs/internal-beta-m1-closure-review.md')

  assert(source.includes('CLOSURE-M1-20260524-001'))
  assert(source.includes('已具备材料'))
  assert(source.includes('未放行原因'))
  assert(source.includes('剩余阻断项'))
  assert(source.includes('可受控绕行项'))
  assert(source.includes('M1 未放行'))
})

test('M1 收口状态复盘明确下一步和 M2 前置边界', () => {
  const source = readDoc('docs/internal-beta-m1-closure-review.md')

  assert(source.includes('下一步顺序'))
  assert(source.includes('真实写入链路'))
  assert(source.includes('多角色权限实际执行'))
  assert(source.includes('页面复验'))
  assert(source.includes('M2 前置边界'))
  assert(source.includes('不能进入 M2 放量'))
})

test('M1 收口状态复盘不包含敏感凭证或业务明细', () => {
  const source = readDoc('docs/internal-beta-m1-closure-review.md')

  assert(source.includes('不得记录真实账号密码'))
  assert(source.includes('不得记录连接串'))
  assert(source.includes('不得记录 Token'))
  assert(source.includes('不得记录业务明细'))
  assert(!/password\s*=/i.test(source))
  assert(!/jdbc:mysql:\/\//i.test(source))
  assert(!/bearer\s+[a-z0-9._-]+/i.test(source))
  assert(!/(^|[^a-z])sk-[a-z0-9]{8,}/i.test(source))
})
