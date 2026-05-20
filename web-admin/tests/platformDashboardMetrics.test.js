const assert = require('assert')
const fs = require('fs')
const path = require('path')

function test(name, fn) {
  try {
    fn()
    console.log(`PASS ${name}`)
  } catch (error) {
    console.error(`FAIL ${name}`)
    throw error
  }
}

function loadMetricsUtils() {
  const sourcePath = path.resolve(__dirname, '../src/utils/platformDashboardMetrics.js')
  const source = fs.readFileSync(sourcePath, 'utf8')
    .replace(/export function /g, 'function ')

  const exportedNames = Array.from(source.matchAll(/function\s+([A-Za-z0-9_]+)\s*\(/g)).map(match => match[1])
  const factory = new Function(`${source}\nreturn { ${exportedNames.join(', ')} }`)
  return factory()
}

test('平台概览续费指标格式化空值并保留百分比后缀', () => {
  const { formatPlatformMetricValue } = loadMetricsUtils()

  assert.strictEqual(formatPlatformMetricValue(null), '-')
  assert.strictEqual(formatPlatformMetricValue(undefined), '-')
  assert.strictEqual(formatPlatformMetricValue(''), '-')
  assert.strictEqual(formatPlatformMetricValue(0, '%'), '0%')
  assert.strictEqual(formatPlatformMetricValue(18, '%'), '18%')
})

test('平台概览续费和提醒后转化指标使用稳定卡片顺序', () => {
  const { buildRenewalMetricCards } = loadMetricsUtils()

  const cards = buildRenewalMetricCards({
    recent7RenewalOrderCount: 3,
    recent7RenewalAmountCent: null,
    recent7RenewalTenantCount: 2,
    recent7RenewalOrderRate: 25,
    recent7ExpiryReminderRenewalRate: undefined,
    recent7ExpiryReminderCount: 9,
    recent7ExpiryReminderTenantCount: 4,
    recent7ExpiryReminderRenewalOrderCount: 1,
    recent7ExpiryReminderRenewalAmountCent: '',
    recent7ExpiryReminderRenewalTenantCount: 1
  })

  assert.deepStrictEqual(cards.map(card => card.label), [
    '最近 7 天续费订单',
    '最近 7 天续费收入（分）',
    '最近 7 天续费租户',
    '最近 7 天续费订单占比',
    '提醒后续费转化率',
    '提醒次数',
    '提醒租户',
    '提醒后续费订单',
    '提醒后续费收入（分）',
    '提醒后续费租户'
  ])
  assert.deepStrictEqual(cards.map(card => card.value), [
    3,
    '-',
    2,
    '25%',
    '-',
    9,
    4,
    1,
    '-',
    1
  ])
})
