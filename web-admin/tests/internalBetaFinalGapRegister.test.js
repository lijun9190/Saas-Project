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

test('M1 首批试用最终缺口登记覆盖关键缺口', () => {
  const source = readDoc('docs/internal-beta-final-gap-register.md')

  assert(source.includes('GAP-M1-20260524-001'))
  assert(source.includes('真实写入执行'))
  assert(source.includes('多角色权限实际执行'))
  assert(source.includes('核心页面数据接口复验'))
  assert(source.includes('放行结论'))
  assert(source.includes('M1 首批小团队试用目标已达成'))
})

test('M1 首批试用最终缺口登记明确阻断和受控绕行', () => {
  const source = readDoc('docs/internal-beta-final-gap-register.md')

  assert(source.includes('当前无 P0/P1 阻断项'))
  assert(source.includes('可受控绕行'))
  assert(source.includes('负责人'))
  assert(source.includes('受控观察项'))
  assert(source.includes('租户隔离'))
  assert(source.includes('权限越权'))
  assert(source.includes('套餐权益'))
})

test('M1 首批试用最终缺口登记不包含敏感凭证或业务明细', () => {
  const source = readDoc('docs/internal-beta-final-gap-register.md')

  assert(source.includes('不得记录真实账号密码'))
  assert(source.includes('不得记录连接串'))
  assert(source.includes('不得记录 Token'))
  assert(source.includes('不得记录业务明细'))
  assert(!/password\s*=/i.test(source))
  assert(!/jdbc:mysql:\/\//i.test(source))
  assert(!/bearer\s+[a-z0-9._-]+/i.test(source))
  assert(!/(^|[^a-z])sk-[a-z0-9]{8,}/i.test(source))
})
