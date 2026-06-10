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

test('R7.3 HttpOnly Cookie 会话方案覆盖 Cookie CSRF 刷新和失效策略', () => {
  const source = readProjectFile('docs/http-only-cookie-session-design.md')
  ;[
    'R7.3',
    'SAAS_ACCESS_TOKEN',
    'SAAS_REFRESH_TOKEN',
    'SAAS_CSRF_TOKEN',
    'HttpOnly',
    'Secure',
    'SameSite',
    'X-CSRF-Token',
    '刷新',
    '退出',
    'sessionVersion',
    '密码变更',
    '成员停用',
    '角色变更',
    '多端失效',
    '跨域',
    '本地开发'
  ].forEach(keyword => {
    assert(source.includes(keyword), `missing ${keyword}`)
  })
})

test('前端请求迁移到 Cookie 凭据和 CSRF 头，不再读取 localStorage token', () => {
  const requestSource = readProjectFile('web-admin/src/api/request.js')
  const loginSource = readProjectFile('web-admin/src/views/Login.vue')
  const storeSource = readProjectFile('web-admin/src/store/index.js')
  const routerSource = readProjectFile('web-admin/src/router/index.js')

  assert(requestSource.includes('withCredentials: true'))
  assert(requestSource.includes('X-CSRF-Token'))
  assert(!requestSource.includes('Authorization = `Bearer'))
  assert(!requestSource.includes("getItem('saas_token')"))
  assert(!loginSource.includes("setItem('saas_token'"))
  assert(!storeSource.includes("removeItem('saas_token'"))
  assert(!routerSource.includes("getItem('saas_token')"))
})
