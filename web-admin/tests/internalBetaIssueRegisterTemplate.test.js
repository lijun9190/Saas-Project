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

test('M1 内测问题登记模板覆盖问题闭环字段和分级口径', () => {
  const source = readDoc('docs/internal-beta-issue-register-template.md')

  assert(source.includes('问题来源'))
  assert(source.includes('影响范围'))
  assert(source.includes('复现路径'))
  assert(source.includes('负责人'))
  assert(source.includes('修复结论'))
  assert(source.includes('复测结果'))
  assert(source.includes('关闭标准'))
  assert(source.includes('P0'))
  assert(source.includes('P1'))
  assert(source.includes('P2'))
  assert(source.includes('阻断试用'))
  assert(source.includes('不得带入首批试用'))
})

test('M1 内测问题登记模板不包含敏感凭证或生产连接信息', () => {
  const source = readDoc('docs/internal-beta-issue-register-template.md')

  assert(source.includes('脱敏'))
  assert(source.includes('不得记录真实账号密码'))
  assert(!/password\s*=/i.test(source))
  assert(!/jdbc:mysql:\/\//i.test(source))
  assert(!/bearer\s+[a-z0-9._-]+/i.test(source))
  assert(!/(^|[^a-z])sk-[a-z0-9]{8,}/i.test(source))
})
