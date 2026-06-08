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

test('平台商业运营 API 提供订阅用量内部账单和商务跟进接口', () => {
  const source = readProjectFile('src/api/platform.js')

  assert(source.includes('export function fetchPlatformCommercialBillingWorkbench(params = {})'))
  assert(source.includes("request.get('/api/platform/commercial-billing/workbench', { params })"))
  assert(source.includes('export function fetchPlatformTenantCommercialUsage(tenantId)'))
  assert(source.includes("request.get(`/api/platform/commercial-billing/tenants/${tenantId}/usage`)"))
  assert(source.includes('export function fetchPlatformTenantInternalBills(tenantId)'))
  assert(source.includes("request.get(`/api/platform/commercial-billing/tenants/${tenantId}/internal-bills`)"))
  assert(source.includes('export function fetchPlatformCommercialFollowups(tenantId)'))
  assert(source.includes("request.get(`/api/platform/commercial-billing/tenants/${tenantId}/followups`)"))
  assert(source.includes('export function createPlatformTenantInternalBill(tenantId, data)'))
  assert(source.includes("request.post(`/api/platform/commercial-billing/tenants/${tenantId}/internal-bills`, data)"))
  assert(source.includes('export function confirmPlatformTenantInternalBill(billId, data)'))
  assert(source.includes("request.patch(`/api/platform/commercial-billing/internal-bills/${billId}/confirm`, data)"))
  assert(source.includes('export function voidPlatformTenantInternalBill(billId, data)'))
  assert(source.includes("request.patch(`/api/platform/commercial-billing/internal-bills/${billId}/void`, data)"))
  assert(source.includes('export function createPlatformCommercialFollowup(data)'))
  assert(source.includes("request.post('/api/platform/commercial-billing/followups', data)"))
  assert(source.includes('export function createPlatformPendingBillFollowup(billId, data)'))
  assert(source.includes("request.post(`/api/platform/commercial-billing/internal-bills/${billId}/followup-todo`, data)"))
})

test('平台商业运营页面接入路由和平台菜单入口', () => {
  const appSource = readProjectFile('src/App.vue')
  const routerSource = readProjectFile('src/router/index.js')

  assert(routerSource.includes("path: '/platform/commercial-billing'"))
  assert(routerSource.includes("view('PlatformCommercialBilling')"))
  assert(appSource.includes("path: '/platform/commercial-billing', label: '商业运营', permission: 'platform.tenant.manage'"))
})

test('平台商业运营页面展示订阅用量内部账单超限状态和商务跟进', () => {
  const source = readProjectFile('src/views/PlatformCommercialBilling.vue')

  assert(source.includes("name: 'PlatformCommercialBilling'"))
  assert(source.includes('fetchPlatformCommercialBillingWorkbench'))
  assert(source.includes('fetchPlatformTenantCommercialUsage'))
  assert(source.includes('fetchPlatformTenantInternalBills'))
  assert(source.includes('createPlatformTenantInternalBill'))
  assert(source.includes('confirmPlatformTenantInternalBill'))
  assert(source.includes('voidPlatformTenantInternalBill'))
  assert(source.includes('createPlatformCommercialFollowup'))
  assert(source.includes('createPlatformPendingBillFollowup'))
  assert(source.includes('租户订阅'))
  assert(source.includes('用量明细'))
  assert(source.includes('内部账单'))
  assert(source.includes('超限状态'))
  assert(source.includes('商务跟进'))
  assert(source.includes('empty-text="暂无内部账单"'))
  assert(source.includes('empty-text="暂无商务跟进"'))
})

test('平台商业运营页面提供账单和跟进动作且按平台动作权限控制', () => {
  const source = readProjectFile('src/views/PlatformCommercialBilling.vue')

  assert(source.includes('requiredPermission: \'platform.tenant.manage\''))
  assert(source.includes('canManageCommercialBilling'))
  assert(source.includes(':disabled="!canManageCommercialBilling"'))
  assert(source.includes('openBillDialog'))
  assert(source.includes('submitBill'))
  assert(source.includes('confirmBill'))
  assert(source.includes('voidBill'))
  assert(source.includes('openFollowupDialog'))
  assert(source.includes('submitFollowup'))
  assert(source.includes('createPendingBillFollowup'))
  assert(source.includes('planAmountCent'))
  assert(source.includes('discountCent'))
  assert(source.includes('receivableAmountCent'))
  assert(source.includes('pendingItems'))
  assert(source.includes('nextFollowAt'))
})

test('平台商业运营页面不包含真实支付发票税务或外部财务入口', () => {
  const source = readProjectFile('src/views/PlatformCommercialBilling.vue')
  const forbiddenTerms = [
    '微信支付',
    '支付宝',
    'Stripe',
    '收款码',
    '真实支付入口',
    '发票开具',
    '税务系统',
    '外部财务同步',
    'invoiceNo',
    'taxNo',
    'externalFinanceId',
    'paymentChannel'
  ]

  forbiddenTerms.forEach(term => {
    assert(!source.includes(term), `页面不应包含 ${term}`)
  })
  assert(source.includes('内部账单不是发票'))
  assert(source.includes('不接真实支付'))
})
