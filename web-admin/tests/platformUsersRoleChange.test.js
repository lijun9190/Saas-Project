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

test('平台用户 API 提供角色变更方法并调用平台角色接口', () => {
  const source = readProjectFile('src/api/platform.js')

  assert(source.includes('export function updatePlatformUserRole(userId, data)'))
  assert(source.includes("request.patch(`/api/platform/users/${userId}/role`, data)"))
})

test('平台用户页提供调整角色入口和弹窗', () => {
  const source = readProjectFile('src/views/PlatformUsers.vue')

  assert(source.includes('updatePlatformUserRole'))
  assert(source.includes('调整角色'))
  assert(source.includes('roleDialogVisible'))
  assert(source.includes('openRoleDialog'))
  assert(source.includes('submitRoleChange'))
  assert(source.includes('platform_admin'))
  assert(source.includes('platform_operator'))
})

test('平台用户页提交角色变更后刷新列表并关闭清理表单', () => {
  const source = readProjectFile('src/views/PlatformUsers.vue')

  assert(source.includes('@closed="resetRoleForm"'))
  assert(source.includes('createDefaultRoleForm'))
  assert(source.includes('this.roleForm = createDefaultRoleForm()'))
  assert(source.includes('await updatePlatformUserRole(this.roleForm.userId, {'))
  assert(source.includes('roleCode: this.roleForm.roleCode'))
  assert(source.includes("this.$message.success('已调整用户角色')"))
  assert(source.includes('await this.loadUsers()'))
})
