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

function loadAuthApi(request) {
  const sourcePath = path.resolve(__dirname, '../src/api/auth.js')
  const source = fs.readFileSync(sourcePath, 'utf8')
    .replace(/import request from '.\/request'\r?\n\r?\n/, '')
    .replace(/export function /g, 'function ')

  const exportedNames = Array.from(source.matchAll(/function\s+([A-Za-z0-9_]+)\s*\(/g)).map(match => match[1])
  const factory = new Function('request', `${source}\nreturn { ${exportedNames.join(', ')} }`)
  return factory(request)
}

test('退出登录 API 调用服务端退出接口', () => {
  const calls = []
  const api = loadAuthApi({
    post(url, data) {
      calls.push({ url, data })
      return Promise.resolve({ data: { data: { loggedOut: true } } })
    }
  })

  api.logout()

  assert.deepStrictEqual(calls, [
    {
      url: '/api/auth/logout',
      data: undefined
    }
  ])
})

test('App 退出按钮先调用服务端退出接口再清理本地会话', () => {
  const source = fs.readFileSync(path.resolve(__dirname, '../src/App.vue'), 'utf8')

  assert(source.includes("import { logout as logoutRequest } from './api/auth'"))
  assert(source.includes('class="app-topbar"'))
  assert(source.includes('class="current-user"'))
  assert(source.includes('{{ currentUserName }}'))
  assert(!source.includes('{{ currentUserMeta }}'))
  assert(source.includes('async logout()'))
  assert(source.includes('await logoutRequest()'))
  assert(source.includes('finally'))
  assert(source.includes("this.$store.commit('clearUser')"))
  assert(source.includes("this.$route.path !== '/login'"))
  assert(source.includes("this.$router.replace('/login')"))
  assert(source.includes("handleNavigationPromise(this.$router.replace('/login'), '退出登录跳转失败')"))
  assert(!source.includes(".catch(() => {})"))
})
