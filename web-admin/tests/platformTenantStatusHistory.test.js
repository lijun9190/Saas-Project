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

test('平台租户 API 提供状态变更历史查询和导出方法并透传筛选参数', () => {
  const source = readProjectFile('src/api/platform.js')

  assert(source.includes('export function fetchPlatformTenantStatusHistory(tenantId, params = {})'))
  assert(source.includes('request.get(`/api/platform/tenants/${tenantId}/status-history`, { params })'))
  assert(source.includes('export function exportPlatformTenantStatusHistory(tenantId, params = {})'))
  assert(source.includes('request.get(`/api/platform/tenants/${tenantId}/status-history/export`, { params })'))
})

test('平台租户详情弹窗引用状态历史接口和导出接口并与详情一起加载', () => {
  const source = readProjectFile('src/views/PlatformTenants.vue')

  assert(source.includes('fetchPlatformTenantStatusHistory'))
  assert(source.includes('exportPlatformTenantStatusHistory'))
  assert(source.includes('statusHistoryLoading'))
  assert(source.includes('statusHistoryExportLoading'))
  assert(source.includes('tenantStatusHistory'))
  assert(source.includes('statusHistoryFilters'))
  assert(source.includes('loadTenantStatusHistory'))
  assert(source.includes('Promise.all(['))
  assert(source.includes('fetchPlatformTenantDetail(row.tenantId)'))
  assert(source.includes('fetchPlatformTenantStatusHistory(tenantId, this.buildStatusHistoryParams())'))
})

test('平台租户详情弹窗展示状态变更历史筛选控件、表格核心字段和空状态', () => {
  const source = readProjectFile('src/views/PlatformTenants.vue')

  assert(source.includes('状态变更历史'))
  assert(source.includes('placeholder="状态筛选"'))
  assert(source.includes('type="datetimerange"'))
  assert(source.includes('value-format="yyyy-MM-dd HH:mm:ss"'))
  assert(source.includes('查询'))
  assert(source.includes('重置'))
  assert(source.includes('导出'))
  assert(source.includes('empty-text="暂无状态变更记录"'))
  assert(source.includes('prop="createdAt"'))
  assert(source.includes('prop="actionLabel"'))
  assert(source.includes('prop="detail"'))
  assert(source.includes('prop="actor"'))
  assert(source.includes('label="时间"'))
  assert(source.includes('label="动作"'))
  assert(source.includes('label="原因/详情"'))
  assert(source.includes('label="操作者"'))
  assert(!source.includes('password'))
  assert(!source.includes('token'))
  assert(!source.includes('secret'))
})

test('平台租户详情展示当前订阅到期状态和剩余天数', () => {
  const source = readProjectFile('src/views/PlatformTenants.vue')

  assert(source.includes('label="订阅到期状态"'))
  assert(source.includes('tenantDetail.subscription.expiryStatus'))
  assert(source.includes('subscriptionExpiryTagType(tenantDetail.subscription.expiryStatus)'))
  assert(source.includes('expiryStatusText(status)'))
  assert(source.includes('expiringSoon'))
  assert(source.includes('即将到期'))
  assert(source.includes('expired'))
  assert(source.includes('已到期'))
  assert(source.includes('active'))
  assert(source.includes('未到期'))
  assert(source.includes('unknown'))
  assert(source.includes('待核对'))
  assert(source.includes('label="剩余天数"'))
  assert(source.includes('tenantDetail.subscription.remainingDays'))
  assert(source.includes('label="到期时间"'))
  assert(source.includes('tenantDetail.subscription.expiresAt'))
})

test('平台租户详情关闭或重新打开时清理上一租户状态历史', () => {
  const source = readProjectFile('src/views/PlatformTenants.vue')

  assert(source.includes('@closed="resetTenantDetail"'))
  assert(source.includes('resetTenantDetail'))
  assert(source.includes('this.tenantDetail = null'))
  assert(source.includes('this.tenantStatusHistory = []'))
  assert(source.includes('this.statusHistoryFilters = createDefaultStatusHistoryFilters()'))
  assert(source.includes('this.statusHistoryExportLoading = false'))
  assert(source.includes('this.statusHistoryLoading = false'))
})

test('平台租户状态历史按状态和时间范围传参并使用后端内容导出 CSV', () => {
  const source = readProjectFile('src/views/PlatformTenants.vue')
  const csvDownloadSource = readProjectFile('src/utils/csvDownload.js')

  assert(source.includes('buildStatusHistoryParams'))
  assert(source.includes('status: this.statusHistoryFilters.status || undefined'))
  assert(source.includes('startTime: range[0] || undefined'))
  assert(source.includes('endTime: range[1] || undefined'))
  assert(source.includes('queryTenantStatusHistory'))
  assert(source.includes('resetTenantStatusHistoryFilters'))
  assert(source.includes('exportTenantStatusHistory'))
  assert(source.includes('exportPlatformTenantStatusHistory(this.currentDetailTenantId, this.buildStatusHistoryParams())'))
  assert(source.includes("import { downloadCsvFile } from '../utils/csvDownload'"))
  assert(source.includes("downloadCsvFile(exportResult.filename, exportResult.content, 'platform-tenant-status-history.csv')"))
  assert(csvDownloadSource.includes('window.URL.createObjectURL'))
  assert(csvDownloadSource.includes("link.download = filename || fallbackFilename || 'export.csv'"))
  assert(source.includes('已导出'))
})

test('平台租户详情提供套餐变更预览入口并展示服务端计算结果', () => {
  const source = readProjectFile('src/views/PlatformTenants.vue')

  assert(source.includes('previewPlatformTenantPlanChange'))
  assert(source.includes('planChangeForm'))
  assert(source.includes('planChangePreview'))
  assert(source.includes('previewPlanChange'))
  assert(source.includes('套餐变更预览'))
  assert(source.includes('目标套餐'))
  assert(source.includes('支付渠道'))
  assert(source.includes('planChangePreview.currentPlanName'))
  assert(source.includes('planChangePreview.targetPlanName'))
  assert(source.includes('planChangePreview.remainingDays'))
  assert(source.includes('formatCent(planChangePreview.dueAmountCent)'))
  assert(source.includes('planChangePreview.effectivePolicy'))
  assert(source.includes('planChangePreview.accountingNote'))
})

test('平台租户详情只在升级且应补金额大于 0 时创建升级差价订单', () => {
  const source = readProjectFile('src/views/PlatformTenants.vue')

  assert(source.includes('createPlatformTenantUpgradeOrder'))
  assert(source.includes('canCreateUpgradeOrder'))
  assert(source.includes("planChangePreview.changeType === 'upgrade'"))
  assert(source.includes('Number(this.planChangePreview.dueAmountCent || 0) > 0'))
  assert(source.includes('createUpgradeOrder'))
  assert(source.includes('targetPlanCode: this.planChangeForm.targetPlanCode'))
  assert(source.includes('channel: this.planChangeForm.channel'))
  assert(!source.includes('amountCent: this.planChangePreview.dueAmountCent'))
  assert(source.includes('升级且需补差价时可创建订单'))
  assert(source.includes('升级差价订单已创建'))
})
