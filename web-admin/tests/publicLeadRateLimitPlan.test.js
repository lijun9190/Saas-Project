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

test('公开线索集中限流方案覆盖多实例和网关场景', () => {
  const source = readProjectFile('docs/public-lead-rate-limit-plan.md')
  ;[
    'getRemoteAddr()',
    'X-Forwarded-For',
    '受控代理',
    '多实例',
    '重启',
    '网关',
    'Redis',
    'WAF',
    '集中限流',
    '验收方式'
  ].forEach(keyword => {
    assert(source.includes(keyword), `missing ${keyword}`)
  })
})

test('公开线索集中限流方案不记录敏感信息', () => {
  const source = readProjectFile('docs/public-lead-rate-limit-plan.md').toLowerCase()
  ;['authorization: bearer', 'bearer eyj', 'password', 'passwd', 'secret', 'token=', 'apikey', 'api_key', 'private key', 'jdbc:', 'mysql://'].forEach(keyword => {
    assert(!source.includes(keyword), `sensitive keyword leaked: ${keyword}`)
  })
})
