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
  assert(source.includes('export function updatePlatformRolePermissions'))
  assert(source.includes("request.put(`/api/platform/rbac/roles/${encodeURIComponent(roleCode)}/permissions`"))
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
