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

test('平台 RBAC API 方法使用后端角色权限维护接口', () => {
  const source = readProjectFile('src/api/platform.js')

  assert(source.includes('export function fetchPlatformRbacRoles'))
  assert(source.includes("request.get('/api/platform/rbac/roles'"))
  assert(source.includes('export function fetchPlatformRbacPermissions'))
  assert(source.includes("request.get('/api/platform/rbac/permissions'"))
  assert(source.includes('export function createPlatformRbacPermission'))
  assert(source.includes("request.post('/api/platform/rbac/permissions'"))
  assert(source.includes('export function createPlatformRbacRole'))
  assert(source.includes("request.post('/api/platform/rbac/roles'"))
  assert(source.includes('export function updatePlatformRbacRoleStatus'))
  assert(source.includes("request.patch(`/api/platform/rbac/roles/${encodeURIComponent(roleCode)}/status`"))
  assert(source.includes('export function updatePlatformRolePermissions'))
  assert(source.includes("request.put(`/api/platform/rbac/roles/${encodeURIComponent(roleCode)}/permissions`"))
  assert(source.includes('export function updatePlatformRbacPermission'))
  assert(source.includes("request.patch(`/api/platform/rbac/permissions/${encodeURIComponent(permissionCode)}`"))
})

test('平台角色权限维护页面接入平台路由和侧边栏入口', () => {
  const routerSource = readProjectFile('src/router/index.js')
  const appSource = readProjectFile('src/App.vue')

  assert(routerSource.includes("import PlatformRolePermissions from '../views/PlatformRolePermissions.vue'"))
  assert(routerSource.includes("path: '/platform/rbac/roles'"))
  assert(appSource.includes("path: '/platform/rbac/roles', label: '角色权限'"))
})

test('平台角色权限维护页面提供加载、勾选和保存能力', () => {
  const source = readProjectFile('src/views/PlatformRolePermissions.vue')

  assert(source.includes('fetchPlatformRbacRoles'))
  assert(source.includes('fetchPlatformRbacPermissions'))
  assert(source.includes('updatePlatformRolePermissions'))
  assert(source.includes('v-loading="loading"'))
  assert(source.includes(':loading="saving"'))
  assert(source.includes('el-checkbox-group'))
  assert(source.includes('saveRolePermissions'))
  assert(!source.includes('DEFAULT_PERMISSION_OPTIONS'))
})

test('平台角色权限维护页面展示权限状态并提供字典编辑入口', () => {
  const source = readProjectFile('src/views/PlatformRolePermissions.vue')

  assert(source.includes('createPlatformRbacPermission'))
  assert(source.includes('updatePlatformRbacPermission'))
  assert(source.includes('showCreatePermissionForm'))
  assert(source.includes('showPermissionDialog'))
  assert(source.includes('permissionDialogVisible'))
  assert(source.includes('permissionForm'))
  assert(source.includes('submitPermission'))
  assert(source.includes('permissionFormMode'))
  assert(source.includes('permissionCode'))
  assert(source.includes('permission.status'))
  assert(source.includes('permission.assignable'))
  assert(source.includes('历史未知/停用'))
  assert(source.includes('新增权限'))
  assert(source.includes('权限名称'))
  assert(source.includes('权限描述'))
})

test('平台角色权限维护页面支持新增角色和启停用状态维护', () => {
  const source = readProjectFile('src/views/PlatformRolePermissions.vue')

  assert(source.includes('createPlatformRbacRole'))
  assert(source.includes('updatePlatformRbacRoleStatus'))
  assert(source.includes('showCreateRoleDialog'))
  assert(source.includes('createRoleForm'))
  assert(source.includes('submitCreateRole'))
  assert(source.includes('changeRoleStatus'))
  assert(source.includes('role.status'))
  assert(source.includes('role.status === \'active\''))
  assert(source.includes('停用'))
  assert(source.includes('启用'))
  assert(source.includes(':disabled="!selectedRole || selectedRole.status !== \'active\' || loading"'))
})
