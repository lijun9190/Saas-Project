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

test('登录页演示账号使用真实数据库种子账号', () => {
  const source = fs.readFileSync(path.resolve(__dirname, '../src/views/Login.vue'), 'utf8')

  assert(source.includes("email: 'tenant-free@example.com'"))
  assert(source.includes("this.useDemoAccount('tenant-free@example.com')"))
  assert(source.includes("this.useDemoAccount('tenant-basic@example.com')"))
  assert(source.includes("this.useDemoAccount('tenant-pro@example.com')"))
  assert(source.includes("this.useDemoAccount('platform-admin@example.com')"))
  assert(source.includes("this.form.password = 'Demo@123456'"))
  assert(!source.includes('tenant-admin@example.com'))
  assert(!source.includes("password: '12345678'"))
})
