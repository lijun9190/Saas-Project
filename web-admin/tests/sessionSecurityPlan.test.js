const assert = require('assert')
const fs = require('fs')
const path = require('path')

function readProjectFile(relativePath) {
  return fs.readFileSync(path.resolve(__dirname, '..', '..', relativePath), 'utf8')
}

function test(name, fn) {
  try {
    fn()
    console.log(`PASS ${name}`)
  } catch (error) {
    console.error(`FAIL ${name}`)
    throw error
  }
}

test('JWT 会话安全方案覆盖短期补偿和中长期改造边界', () => {
  const source = readProjectFile('docs/jwt-session-security-plan.md')
  ;[
    '现状',
    '短期补偿',
    '中长期改造',
    'HttpOnly',
    'Secure',
    'SameSite',
    'Bearer Token',
    'access token',
    '刷新',
    '吊销',
    '平台管理员',
    'CSP',
    '迁移触发条件',
    '不在本步骤直接大改认证架构'
  ].forEach(keyword => {
    assert(source.includes(keyword), `missing ${keyword}`)
  })
})

test('JWT 会话安全方案不记录敏感信息', () => {
  const source = readProjectFile('docs/jwt-session-security-plan.md').toLowerCase()
  ;['authorization: bearer', 'bearer eyj', 'jwt-secret', 'password', 'passwd', 'secret', 'token=', 'apikey', 'api_key', 'private key', 'begin private', 'jdbc:', 'mysql://'].forEach(keyword => {
    assert(!source.includes(keyword), `sensitive keyword leaked: ${keyword}`)
  })
})
