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

test('平台概览页面展示最近 7 天收入趋势并保留加载态', () => {
  const source = readProjectFile('src/views/PlatformDashboard.vue')

  assert(source.includes('v-loading="loading"'))
  assert(source.includes('revenueTrend'))
  assert(source.includes('el-table'))
  assert(source.includes('最近 7 天收入趋势'))
  assert(source.includes('amountCent'))
  assert(source.includes('paidOrderCount'))
})

test('平台概览页面引用渠道和套餐收入统计字段', () => {
  const source = readProjectFile('src/views/PlatformDashboard.vue')

  assert(source.includes('revenueByChannel'))
  assert(source.includes('revenueByPlan'))
  assert(source.includes('渠道收入分布'))
  assert(source.includes('套餐收入分布'))
  assert(source.includes('channel'))
  assert(source.includes('planCode'))
  assert(source.includes('paidOrderCount'))
})

test('平台概览页面展示支付成功率、异常订单率和平均客单价', () => {
  const source = readProjectFile('src/views/PlatformDashboard.vue')

  assert(source.includes('paymentSuccessRate'))
  assert(source.includes('failedOrderRate'))
  assert(source.includes('averagePaidOrderAmountCent'))
  assert(source.includes('支付成功率'))
  assert(source.includes('异常订单率'))
  assert(source.includes('平均客单价'))
})

test('平台概览页面展示租户启停用占比指标', () => {
  const source = readProjectFile('src/views/PlatformDashboard.vue')

  assert(source.includes('inactiveTenantCount'))
  assert(source.includes('activeTenantRate'))
  assert(source.includes('inactiveTenantRate'))
  assert(source.includes('停用租户'))
  assert(source.includes('活跃租户占比'))
  assert(source.includes('停用租户占比'))
})

test('平台概览页面展示最近 7 天付费租户指标', () => {
  const source = readProjectFile('src/views/PlatformDashboard.vue')

  assert(source.includes('recent7PaidTenantCount'))
  assert(source.includes('recent7PaidTenantRate'))
  assert(source.includes('最近 7 天付费租户'))
  assert(source.includes('最近 7 天付费租户占比'))
})

test('平台概览页面展示最近 7 天续费转化指标', () => {
  const source = readProjectFile('src/views/PlatformDashboard.vue')

  assert(source.includes("import { buildRenewalMetricCards } from '../utils/platformDashboardMetrics'"))
  assert(source.includes('renewalMetricCards'))
  assert(source.includes('buildRenewalMetricCards(this.overview)'))
  assert(source.includes('recent7RenewalOrderCount'))
  assert(source.includes('recent7RenewalAmountCent'))
  assert(source.includes('recent7RenewalTenantCount'))
  assert(source.includes('recent7RenewalOrderRate'))
})

test('平台概览页面展示订阅到期提醒效果指标并提供空值兜底', () => {
  const source = readProjectFile('src/views/PlatformDashboard.vue')

  assert(source.includes('recent7ExpiryReminderCount'))
  assert(source.includes('recent7ExpiryReminderTenantCount'))
  assert(source.includes('recent7ExpiryReminderRenewalOrderCount'))
  assert(source.includes('recent7ExpiryReminderRenewalAmountCent'))
  assert(source.includes('recent7ExpiryReminderRenewalTenantCount'))
  assert(source.includes('recent7ExpiryReminderRenewalRate'))
  assert(source.includes('buildRenewalMetricCards'))
  assert(source.includes('card.label'))
  assert(source.includes('card.value'))
})
