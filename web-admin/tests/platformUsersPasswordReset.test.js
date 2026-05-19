const assert = require('assert')
const fs = require('fs')
const path = require('path')

function readProjectFile(relativePath) {
  return fs.readFileSync(path.join(__dirname, '..', relativePath), 'utf8')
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

test('平台用户 API 提供重置密码方法并调用平台密码接口', () => {
  const source = readProjectFile('src/api/platform.js')

  assert(source.includes('export function resetPlatformUserPassword'))
  assert(source.includes("request.patch(`/api/platform/users/${userId}/password`, data)"))
})

test('平台用户页提供重置密码入口和弹窗', () => {
  const source = readProjectFile('src/views/PlatformUsers.vue')

  assert(source.includes('resetPlatformUserPassword'))
  assert(source.includes('重置密码'))
  assert(source.includes('resetDialogVisible'))
  assert(source.includes('openResetDialog'))
  assert(source.includes('submitResetPassword'))
})

test('平台用户页关闭重置密码弹窗后清理密码表单', () => {
  const source = readProjectFile('src/views/PlatformUsers.vue')

  assert(source.includes('@closed="resetPasswordForm"'))
  assert(source.includes('createDefaultResetForm'))
  assert(source.includes('this.resetForm = createDefaultResetForm()'))
})
