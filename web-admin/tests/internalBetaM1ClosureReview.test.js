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

test('M1 收口状态复盘覆盖当前材料和达成结论', () => {
  const source = readDoc('docs/internal-beta-m1-closure-review.md')

  assert(source.includes('CLOSURE-M1-20260524-001'))
  assert(source.includes('已具备材料'))
  assert(source.includes('达成结论'))
  assert(source.includes('受控观察项'))
  assert(source.includes('可受控绕行项'))
  assert(source.includes('M1 首批小团队试用目标已达成'))
})

test('M1 收口状态复盘明确已完成收口项和 M2 前置边界', () => {
  const source = readDoc('docs/internal-beta-m1-closure-review.md')

  assert(source.includes('真实写入链路'))
  assert(source.includes('多角色权限实际执行'))
  assert(source.includes('核心页面数据接口复验'))
  assert(source.includes('M2 前置边界'))
  assert(source.includes('可以进入首批小团队试用'))
  assert(source.includes('不能直接等同于稳定公开商用'))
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
