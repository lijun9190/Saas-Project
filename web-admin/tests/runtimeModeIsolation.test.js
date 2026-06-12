const assert = require('assert')
const fs = require('fs')
const path = require('path')
const test = require('node:test')

function read(relativePath) {
  return fs.readFileSync(path.resolve(__dirname, '..', relativePath), 'utf8')
}

test('真实模式默认隐藏登录页演示账号入口', () => {
  const runtimeModeSource = read('src/utils/runtimeMode.js')
  const loginSource = read('src/views/Login.vue')

  assert.match(runtimeModeSource, /VUE_APP_RUNTIME_MODE \|\| 'real'/)
  assert.match(loginSource, /v-if="demoMode" class="demo-users"/)
  assert.match(loginSource, /demoMode: isDemoMode\(\)/)
  assert.match(loginSource, /email: ''/)
  assert.match(loginSource, /password: ''/)
})

test('平台演示租户入口仅在演示模式展示和执行', () => {
  const source = read('src/views/PlatformTenants.vue')

  assert.match(source, /v-if="demoMode"[^>]*>新增演示租户/)
  assert.match(source, /demoMode: isDemoMode\(\)/)
  assert.match(source, /if \(!this\.demoMode\) \{\s*return\s*\}/)
})
