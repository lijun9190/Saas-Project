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

test('依赖栈升级与审计方案覆盖后端前端和审计路线', () => {
  const source = readProjectFile('docs/dependency-upgrade-audit-plan.md')
  ;[
    'Java 8',
    'Spring Boot 2.7.18',
    'Java LTS',
    'Spring Boot 3.x',
    'Jakarta',
    'Vue 2.7',
    'Vue 3',
    'Vite',
    'Vue CLI',
    'ESLint 7',
    'ESLint 9',
    'Node.js LTS',
    '依赖审计入口',
    'OWASP Dependency-Check',
    'npm audit',
    '不直接发布或部署',
    '官方来源'
  ].forEach(keyword => {
    assert(source.includes(keyword), `missing ${keyword}`)
  })
})

test('依赖栈升级与审计方案不记录敏感信息', () => {
  const source = readProjectFile('docs/dependency-upgrade-audit-plan.md').toLowerCase()
  ;['authorization: bearer', 'bearer eyj', 'jwt-secret', 'password', 'passwd', 'secret', 'token=', 'apikey', 'api_key', 'private key', 'begin private', 'jdbc:', 'mysql://'].forEach(keyword => {
    assert(!source.includes(keyword), `sensitive keyword leaked: ${keyword}`)
  })
})
