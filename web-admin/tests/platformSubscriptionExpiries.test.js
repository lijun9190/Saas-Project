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

test('平台订阅到期 API 提供列表、导出和提醒记录方法', () => {
  const source = readProjectFile('src/api/platform.js')

  assert(source.includes('export function fetchPlatformSubscriptionExpiries(params = {})'))
  assert(source.includes("request.get('/api/platform/subscription-expiries', { params })"))
  assert(source.includes('export function exportPlatformSubscriptionExpiries(params = {})'))
  assert(source.includes("request.get('/api/platform/subscription-expiries/export', { params })"))
  assert(source.includes('export function recordPlatformSubscriptionExpiryReminder(tenantId, data)'))
  assert(source.includes('request.post(`/api/platform/subscription-expiries/${tenantId}/reminders`, data)'))
})

test('平台订阅到期页面注册路由和侧边栏入口', () => {
  const routerSource = readProjectFile('src/router/index.js')
  const appSource = readProjectFile('src/App.vue')

  assert(routerSource.includes("import PlatformSubscriptionExpiries from '../views/PlatformSubscriptionExpiries.vue'"))
  assert(routerSource.includes("{ path: '/platform/subscription-expiries', component: PlatformSubscriptionExpiries"))
  assert(appSource.includes("{ path: '/platform/subscription-expiries', label: '订阅到期' }"))
})

test('平台订阅到期页面包含筛选、导出、提醒和状态展示', () => {
  const source = readProjectFile('src/views/PlatformSubscriptionExpiries.vue')

  assert(source.includes('订阅到期'))
  assert(source.includes('fetchPlatformSubscriptionExpiries'))
  assert(source.includes('exportPlatformSubscriptionExpiries'))
  assert(source.includes('recordPlatformSubscriptionExpiryReminder'))
  assert(source.includes('expiryStatus'))
  assert(source.includes('planCode'))
  assert(source.includes('keyword'))
  assert(source.includes('placeholder="到期状态"'))
  assert(source.includes('placeholder="套餐编码"'))
  assert(source.includes('placeholder="租户名称或编号"'))
  assert(source.includes('导出'))
  assert(source.includes('记录提醒'))
  assert(source.includes('reminderDialogVisible'))
  assert(source.includes('remindChannel'))
  assert(source.includes('note'))
  assert(source.includes('empty-text="暂无订阅到期记录"'))
  assert(source.includes('expiryStatusText(status)'))
  assert(source.includes('subscriptionExpiryTagType(status)'))
  assert(!source.toLowerCase().includes('password'))
  assert(!source.toLowerCase().includes('token'))
  assert(!source.toLowerCase().includes('secret'))
  assert(!source.includes('providerTradeNo'))
})

test('平台订阅到期页面导出和提醒后刷新列表', () => {
  const source = readProjectFile('src/views/PlatformSubscriptionExpiries.vue')

  assert(source.includes('buildFilters'))
  assert(source.includes('loadSubscriptions'))
  assert(source.includes('exportSubscriptions'))
  assert(source.includes('submitReminder'))
  assert(source.includes('downloadCsvFile(exportResult.filename, exportResult.content)'))
  assert(source.includes('recordPlatformSubscriptionExpiryReminder(this.currentReminderTenant.tenantId, this.reminderForm)'))
  assert(source.includes('await this.loadSubscriptions()'))
  assert(source.includes('this.$message.success'))
})
