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

test('平台套餐 API 提供正式商用套餐创建、编辑、启停和权益维护接口', () => {
  const source = readProjectFile('src/api/platform.js')

  assert(source.includes('export function fetchPlatformPlans'))
  assert(source.includes("request.get('/api/platform/plans'"))
  assert(source.includes('export function createPlatformPlan'))
  assert(source.includes("request.post('/api/platform/plans'"))
  assert(source.includes('export function updatePlatformPlan'))
  assert(source.includes("request.put(`/api/platform/plans/${encodeURIComponent(planCode)}`"))
  assert(source.includes('export function updatePlatformPlanStatus'))
  assert(source.includes("request.patch(`/api/platform/plans/${encodeURIComponent(planCode)}/status`"))
  assert(source.includes('export function savePlatformPlanEntitlement'))
  assert(source.includes("request.put(`/api/platform/plans/${encodeURIComponent(planCode)}/entitlements`"))
})

test('套餐配置页面支持创建编辑启停套餐并维护权益定义', () => {
  const source = readProjectFile('src/views/PlatformPlans.vue')

  assert(source.includes("name: 'PlatformPlans'"))
  assert(source.includes('createPlatformPlan'))
  assert(source.includes('updatePlatformPlan'))
  assert(source.includes('updatePlatformPlanStatus'))
  assert(source.includes('savePlatformPlanEntitlement'))
  assert(source.includes('openCreatePlan'))
  assert(source.includes('openEditPlan'))
  assert(source.includes('submitPlan'))
  assert(source.includes('changePlanStatus'))
  assert(source.includes('openEntitlementDialog'))
  assert(source.includes('submitEntitlement'))
  assert(source.includes('platform.plan.manage'))
  assert(source.includes('el-dialog'))
  assert(source.includes('el-switch'))
})

test('套餐配置页面展示价格周期限额和权益列表', () => {
  const source = readProjectFile('src/views/PlatformPlans.vue')

  assert(source.includes('billingCycle'))
  assert(source.includes('priceMode'))
  assert(source.includes('priceCent'))
  assert(source.includes('memberLimit'))
  assert(source.includes('customerLimit'))
  assert(source.includes('leadLimit'))
  assert(source.includes('monthlyExportLimit'))
  assert(source.includes('automationRuleLimit'))
  assert(source.includes('reportLevel'))
  assert(source.includes('entitlements'))
  assert(source.includes('entitlementCode'))
  assert(source.includes('entitlementName'))
  assert(source.includes('entitlementType'))
  assert(source.includes('limitValue'))
  assert(source.includes('allowOverage'))
  assert(source.includes('适用周期'))
  assert(source.includes('限额说明'))
})

test('平台菜单入口按平台套餐维护权限展示', () => {
  const appSource = readProjectFile('src/App.vue')
  const routerSource = readProjectFile('src/router/index.js')

  assert(appSource.includes("path: '/platform/plans', label: '套餐配置', permission: 'platform.plan.manage'"))
  assert(appSource.includes('hasPlatformPermission'))
  assert(routerSource.includes("path: '/platform/plans'"))
})

test('套餐配置页面不包含真实支付收款发票或外部财务入口', () => {
  const source = readProjectFile('src/views/PlatformPlans.vue')
  const forbiddenTerms = [
    '微信支付',
    '支付宝',
    'Stripe',
    '收款码',
    '支付渠道',
    '真实支付入口',
    '发票开具',
    '外部财务同步'
  ]

  forbiddenTerms.forEach(term => {
    assert(!source.includes(term), `页面不应包含 ${term}`)
  })
})
