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
  assert(source.includes('export function recordPlatformSubscriptionExpiryBatchReminder(data)'))
  assert(source.includes("request.post('/api/platform/subscription-expiries/reminders/batch', data)"))
  assert(source.includes('export function fetchPlatformSubscriptionExpiryReminderHistory(tenantId)'))
  assert(source.includes('request.get(`/api/platform/subscription-expiries/${tenantId}/reminders`)'))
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
  assert(source.includes('提醒历史'))
  assert(source.includes('reminderDialogVisible'))
  assert(source.includes('reminderHistoryDialogVisible'))
  assert(source.includes('reminderHistoryLoading'))
  assert(source.includes('reminderHistory'))
  assert(source.includes('remindChannel'))
  assert(source.includes('noteSummary'))
  assert(source.includes('channelText(row.channel)'))
  assert(source.includes('empty-text="暂无提醒历史"'))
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
  assert(source.includes("import { downloadCsvFile } from '../utils/csvDownload'"))
  assert(source.includes("downloadCsvFile(exportResult.filename, exportResult.content, 'platform-subscription-expiries.csv')"))
  assert(source.includes('recordPlatformSubscriptionExpiryReminder(this.currentReminderTenant.tenantId, this.reminderForm)'))
  assert(source.includes('await this.loadSubscriptions()'))
  assert(source.includes('this.$message.success'))
})

test('平台订阅到期页面可查看单租户提醒历史并保持脱敏字段', () => {
  const source = readProjectFile('src/views/PlatformSubscriptionExpiries.vue')

  assert(source.includes('fetchPlatformSubscriptionExpiryReminderHistory'))
  assert(source.includes('openReminderHistoryDialog(row)'))
  assert(source.includes('loadReminderHistory'))
  assert(source.includes('currentReminderHistoryTenant'))
  assert(source.includes('fetchPlatformSubscriptionExpiryReminderHistory(this.currentReminderHistoryTenant.tenantId)'))
  assert(source.includes('prop="createdAt" label="提醒时间"'))
  assert(source.includes('prop="actor" label="操作者"'))
  assert(source.includes('prop="noteSummary" label="备注摘要"'))
  assert(source.includes('channelText(channel)'))
  assert(!source.includes('providerTradeNo'))
  assert(!source.toLowerCase().includes('password'))
  assert(!source.toLowerCase().includes('token'))
  assert(!source.toLowerCase().includes('secret'))
})

test('平台订阅到期页面支持多选租户并批量提醒', () => {
  const source = readProjectFile('src/views/PlatformSubscriptionExpiries.vue')

  assert(source.includes('recordPlatformSubscriptionExpiryBatchReminder'))
  assert(source.includes('type="selection"'))
  assert(source.includes('@selection-change="handleSelectionChange"'))
  assert(source.includes('selectedSubscriptions'))
  assert(source.includes('批量提醒'))
  assert(source.includes('batchReminderDialogVisible'))
  assert(source.includes('batchReminderForm'))
  assert(source.includes('openBatchReminderDialog'))
  assert(source.includes('submitBatchReminder'))
  assert(source.includes('tenantIds: this.selectedSubscriptions.map(row => row.tenantId)'))
  assert(source.includes('recordPlatformSubscriptionExpiryBatchReminder(payload)'))
  assert(source.includes('已批量保存'))
  assert(!source.toLowerCase().includes('password'))
  assert(!source.toLowerCase().includes('token'))
  assert(!source.toLowerCase().includes('secret'))
})
