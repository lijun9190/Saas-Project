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

test('平台和租户订阅 API 提供正式商用订阅读取、历史和状态动作接口', () => {
  const platformSource = readProjectFile('src/api/platform.js')
  const tenantSource = readProjectFile('src/api/tenant.js')

  assert(platformSource.includes('export function fetchPlatformCommercialSubscriptions'))
  assert(platformSource.includes("request.get('/api/platform/commercial-subscriptions'"))
  assert(platformSource.includes('export function fetchPlatformCommercialSubscriptionHistory'))
  assert(platformSource.includes("request.get(`/api/platform/tenants/${tenantId}/commercial-subscriptions/status-history`"))
  assert(platformSource.includes('export function convertPlatformTenantSubscriptionToFormal'))
  assert(platformSource.includes("request.post(`/api/platform/tenants/${tenantId}/commercial-subscriptions/convert-formal`"))
  assert(platformSource.includes('export function updatePlatformCommercialSubscriptionStatus'))
  assert(platformSource.includes("request.patch(`/api/platform/tenants/${tenantId}/commercial-subscriptions/status`"))
  assert(tenantSource.includes('export function fetchTenantCommercialSubscriptionSummary'))
  assert(tenantSource.includes("request.get('/api/tenant/commercial-subscription/summary')"))
})

test('平台订阅页面展示当前套餐状态到期权益用量和状态历史', () => {
  const source = readProjectFile('src/views/PlatformCommercialSubscriptions.vue')

  assert(source.includes("name: 'PlatformCommercialSubscriptions'"))
  assert(source.includes('fetchPlatformCommercialSubscriptions'))
  assert(source.includes('fetchPlatformTenantDetail'))
  assert(source.includes('fetchPlatformCommercialSubscriptionHistory'))
  assert(source.includes('convertPlatformTenantSubscriptionToFormal'))
  assert(source.includes('updatePlatformCommercialSubscriptionStatus'))
  assert(source.includes('当前套餐'))
  assert(source.includes('订阅状态'))
  assert(source.includes('到期时间'))
  assert(source.includes('权益用量'))
  assert(source.includes('状态历史'))
  assert(source.includes('试用转正式'))
  assert(source.includes('暂停'))
  assert(source.includes('恢复'))
  assert(source.includes('取消'))
  assert(source.includes('不支持在线支付'))
  assert(source.includes('reason'))
  assert(source.includes('planCode'))
  assert(source.includes('endedAt'))
  assert(source.includes('renewalReminderAt'))
})

test('租户设置页展示当前套餐权益摘要用量和到期提醒', () => {
  const source = readProjectFile('src/views/TenantSettings.vue')

  assert(source.includes('fetchTenantCommercialSubscriptionSummary'))
  assert(source.includes('loadCommercialSubscriptionSummary'))
  assert(source.includes('subscriptionSummary'))
  assert(source.includes('当前套餐'))
  assert(source.includes('权益摘要'))
  assert(source.includes('用量'))
  assert(source.includes('到期提醒'))
  assert(source.includes('不支持在线支付'))
})

test('平台订阅入口接入路由和平台菜单', () => {
  const appSource = readProjectFile('src/App.vue')
  const routerSource = readProjectFile('src/router/index.js')

  assert(routerSource.includes("path: '/platform/commercial-subscriptions'"))
  assert(routerSource.includes("view('PlatformCommercialSubscriptions')"))
  assert(appSource.includes("path: '/platform/commercial-subscriptions', label: '订阅管理', permission: 'platform.tenant.manage'"))
})

test('订阅管理相关前端页面不包含真实支付收款发票或外部财务入口', () => {
  const sources = [
    readProjectFile('src/views/PlatformCommercialSubscriptions.vue'),
    readProjectFile('src/views/TenantSettings.vue')
  ]
  const forbiddenTerms = [
    '微信支付',
    '支付宝',
    'Stripe',
    '收款码',
    '真实支付入口',
    '发票开具',
    '外部财务同步'
  ]

  sources.forEach(source => {
    forbiddenTerms.forEach(term => {
      assert(!source.includes(term), `页面不应包含 ${term}`)
    })
  })
})
