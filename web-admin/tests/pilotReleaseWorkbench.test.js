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

test('平台试点发布工作台路由和菜单已注册', () => {
  const routerSource = readProjectFile('src/router/index.js')
  const appSource = readProjectFile('src/App.vue')

  assert(routerSource.includes('PlatformPilotReleaseWorkbench'))
  assert(routerSource.includes("path: '/platform/pilot-release'"))
  assert(routerSource.includes("meta: { requiresAuth: true, space: 'platform' }"))
  assert(appSource.includes("path: '/platform/pilot-release', label: '试点发布'"))
})

test('平台试点发布 API 提供工作台、门禁、准入检查和版本摘要方法', () => {
  const source = readProjectFile('src/api/platform.js')

  assert(source.includes('export function fetchPlatformPilotReleaseWorkbench(params = {})'))
  assert(source.includes("request.get('/api/platform/pilot-release/workbench', { params })"))
  assert(source.includes('export function fetchPlatformPilotTenantGates(tenantId)'))
  assert(source.includes('request.get(`/api/platform/pilot-release/tenants/${tenantId}/gates`)'))
  assert(source.includes('export function fetchPlatformPilotTenantReadiness(tenantId)'))
  assert(source.includes('request.get(`/api/platform/pilot-release/tenants/${tenantId}/readiness`)'))
  assert(source.includes('export function fetchPlatformPilotTenantVersionSummary(tenantId)'))
  assert(source.includes('request.get(`/api/platform/pilot-release/tenants/${tenantId}/versions`)'))
})

test('平台试点发布工作台展示试点租户、门禁、当前版本、阻塞项和最近升级记录', () => {
  const source = readProjectFile('src/views/PlatformPilotReleaseWorkbench.vue')

  assert(source.includes("name: 'PlatformPilotReleaseWorkbench'"))
  assert(source.includes('试点发布工作台'))
  assert(source.includes('fetchPlatformPilotReleaseWorkbench'))
  assert(source.includes('fetchPlatformPilotTenantGates'))
  assert(source.includes('fetchPlatformPilotTenantReadiness'))
  assert(source.includes('fetchPlatformPilotTenantVersionSummary'))
  assert(source.includes('tenantName'))
  assert(source.includes('readinessStatus'))
  assert(source.includes('currentVersionNo'))
  assert(source.includes('blockingItems'))
  assert(source.includes('recentUpgrades'))
  assert(source.includes('gateChecklistRows'))
  assert(source.includes('versionHistoryRows'))
})

test('平台试点发布工作台提供门禁状态、版本、运营负责人和试点状态筛选', () => {
  const source = readProjectFile('src/views/PlatformPilotReleaseWorkbench.vue')

  assert(source.includes('gateStatusFilter'))
  assert(source.includes('versionNoFilter'))
  assert(source.includes('operatorUserId'))
  assert(source.includes('pilotStatusFilter'))
  assert(source.includes('placeholder="门禁状态"'))
  assert(source.includes('placeholder="当前版本"'))
  assert(source.includes('placeholder="运营负责人ID"'))
  assert(source.includes('placeholder="试点状态"'))
  assert(source.includes('buildWorkbenchParams'))
  assert(source.includes('resetFilters'))
})

test('平台试点发布工作台按平台权限展示且不承诺真实发布动作', () => {
  const source = readProjectFile('src/views/PlatformPilotReleaseWorkbench.vue')

  assert(source.includes('平台管理后台'))
  assert(source.includes('内部试点准入'))
  assert(source.includes('不触发生产部署、计费或外部通知'))
  assert(!source.includes('生产部署按钮'))
  assert(!source.includes('灰度发布'))
  assert(!source.includes('应用商店发布'))
})

test('平台试点发布工作台不展示租户敏感业务明细', () => {
  const source = readProjectFile('src/views/PlatformPilotReleaseWorkbench.vue')

  assert(!source.includes('contactEmail'))
  assert(!source.includes('contactPhone'))
  assert(!source.includes('customerName'))
  assert(!source.includes('contractNo'))
  assert(!source.includes('attachment'))
  assert(!source.includes('noteContent'))
  assert(!source.includes('filePath'))
  assert(!source.includes('storageKey'))
  assert(!source.includes('password'))
  assert(!source.includes('token'))
  assert(!source.includes('secret'))
  assert(!source.includes('jdbc:mysql'))
})
