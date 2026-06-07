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

test('平台租户交付工作台路由和菜单已注册', () => {
  const routerSource = readProjectFile('src/router/index.js')
  const appSource = readProjectFile('src/App.vue')

  assert(routerSource.includes('PlatformTenantDeliveryWorkbench'))
  assert(routerSource.includes("path: '/platform/tenant-delivery'"))
  assert(routerSource.includes("meta: { requiresAuth: true, space: 'platform' }"))
  assert(appSource.includes("path: '/platform/tenant-delivery', label: '交付工作台'"))
})

test('平台租户交付工作台 API 提供列表和单租户聚合查询方法', () => {
  const source = readProjectFile('src/api/platform.js')

  assert(source.includes('export function fetchPlatformTenantDeliveryWorkbench(params = {})'))
  assert(source.includes("request.get('/api/platform/tenant-delivery/workbench', { params })"))
  assert(source.includes('export function fetchPlatformTenantDeliveryReadiness(tenantId)'))
  assert(source.includes('request.get(`/api/platform/tenants/${tenantId}/delivery-readiness`)'))
  assert(source.includes('export function updatePlatformTenantDeliveryStatus(tenantId, data)'))
  assert(source.includes('request.patch(`/api/platform/tenant-delivery/tenants/${tenantId}/status`, data)'))
  assert(source.includes('export function fetchPlatformTenantDeliveryStatusHistory(tenantId)'))
  assert(source.includes('request.get(`/api/platform/tenant-delivery/tenants/${tenantId}/status-history`)'))
})

test('平台租户交付工作台展示交付、初始化、配置和管理员聚合字段', () => {
  const source = readProjectFile('src/views/PlatformTenantDeliveryWorkbench.vue')

  assert(source.includes("name: 'PlatformTenantDeliveryWorkbench'"))
  assert(source.includes('租户交付工作台'))
  assert(source.includes('fetchPlatformTenantDeliveryWorkbench'))
  assert(source.includes('fetchPlatformTenantDeliveryReadiness'))
  assert(source.includes('deliveryStatus'))
  assert(source.includes('initializationStatus'))
  assert(source.includes('configurationCompletionPercent'))
  assert(source.includes('administratorStatus'))
  assert(source.includes('recentOperation'))
  assert(source.includes('configurationCategories'))
  assert(source.includes('keyModules'))
  assert(source.includes('suggestions'))
})

test('平台租户交付工作台提供状态流转操作和原因校验', () => {
  const source = readProjectFile('src/views/PlatformTenantDeliveryWorkbench.vue')

  assert(source.includes('updatePlatformTenantDeliveryStatus'))
  assert(source.includes('deliveryStatusDialogVisible'))
  assert(source.includes('deliveryStatusForm'))
  assert(source.includes('targetDeliveryStatus'))
  assert(source.includes('statusReason'))
  assert(source.includes('openDeliveryStatusDialog'))
  assert(source.includes('saveDeliveryStatus'))
  assert(source.includes('状态变更原因不能为空'))
  assert(source.includes('暂停'))
  assert(source.includes('归档'))
  assert(source.includes('调整状态'))
})

test('平台租户交付工作台展示交付状态流转历史', () => {
  const source = readProjectFile('src/views/PlatformTenantDeliveryWorkbench.vue')

  assert(source.includes('fetchPlatformTenantDeliveryStatusHistory'))
  assert(source.includes('deliveryStatusHistory'))
  assert(source.includes('historyDialogVisible'))
  assert(source.includes('openDeliveryStatusHistory'))
  assert(source.includes('交付状态流转历史'))
  assert(source.includes('prop="fromStatus"'))
  assert(source.includes('prop="toStatus"'))
  assert(source.includes('prop="reason"'))
  assert(source.includes('prop="changedByUserId"'))
  assert(source.includes('prop="changedAt"'))
  assert(source.includes('empty-text="暂无交付状态流转记录"'))
})

test('平台租户交付工作台提供交付状态、风险状态、创建时间和运营负责人筛选', () => {
  const source = readProjectFile('src/views/PlatformTenantDeliveryWorkbench.vue')

  assert(source.includes('deliveryStatusFilter'))
  assert(source.includes('riskStatusFilter'))
  assert(source.includes('createdTimeRange'))
  assert(source.includes('operatorUserId'))
  assert(source.includes('placeholder="交付状态"'))
  assert(source.includes('placeholder="风险状态"'))
  assert(source.includes('start-placeholder="创建开始"'))
  assert(source.includes('end-placeholder="创建结束"'))
  assert(source.includes('placeholder="运营负责人ID"'))
  assert(source.includes('buildWorkbenchParams'))
  assert(source.includes('resetFilters'))
})

test('平台租户交付工作台不展示租户敏感业务明细', () => {
  const source = readProjectFile('src/views/PlatformTenantDeliveryWorkbench.vue')

  assert(!source.includes('contactEmail'))
  assert(!source.includes('contactPhone'))
  assert(!source.includes('customerName'))
  assert(!source.includes('contractNo'))
  assert(!source.includes('attachment'))
  assert(!source.includes('token'))
  assert(!source.includes('secret'))
  assert(!source.includes('password'))
})
