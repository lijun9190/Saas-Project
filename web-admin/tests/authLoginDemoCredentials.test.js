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

test('登录页演示账号仅在显式演示模式使用真实数据库种子账号', () => {
  const source = fs.readFileSync(path.resolve(__dirname, '../src/views/Login.vue'), 'utf8')
  assert.match(source, /v-if="demoMode" class="demo-users"/)
  assert.match(source, /if \(!this\.demoMode\)/)

  assert(source.includes("email: ''"))
  assert(source.includes("this.useDemoAccount('tenant-free@example.com')"))
  assert(source.includes("this.useDemoAccount('tenant-basic@example.com')"))
  assert(source.includes("this.useDemoAccount('tenant-pro@example.com')"))
  assert(source.includes("this.useDemoAccount('platform-admin@example.com')"))
  assert(source.includes("this.form.password = 'Demo@123456'"))
  assert(!source.includes('tenant-admin@example.com'))
  assert(!source.includes("password: '12345678'"))
})
