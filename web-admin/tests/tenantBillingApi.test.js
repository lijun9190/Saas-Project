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

function loadTenantApi(request) {
  const sourcePath = path.resolve(__dirname, '../src/api/tenant.js')
  const source = fs.readFileSync(sourcePath, 'utf8')
    .replace(/import request from '.\/request'\r?\n/, '')
    .replace(/import \{ pathSegment } from '.\/path'\r?\n/, '')
    .replace(/export function /g, 'function ')

  const exportedNames = Array.from(source.matchAll(/function\s+([A-Za-z0-9_]+)\s*\(/g)).map(match => match[1])
  const factory = new Function('request', 'pathSegment', `${source}\nreturn { ${exportedNames.join(', ')} }`)
  return factory(request, pathSegment)
}

function loadPlatformApi(request) {
  const sourcePath = path.resolve(__dirname, '../src/api/platform.js')
  const source = fs.readFileSync(sourcePath, 'utf8')
    .replace(/import request from '.\/request'\r?\n/, '')
    .replace(/import \{ pathSegment } from '.\/path'\r?\n/, '')
    .replace(/export function /g, 'function ')

  const exportedNames = Array.from(source.matchAll(/function\s+([A-Za-z0-9_]+)\s*\(/g)).map(match => match[1])
  const factory = new Function('request', 'pathSegment', `${source}\nreturn { ${exportedNames.join(', ')} }`)
  return factory(request, pathSegment)
}

function pathSegment(value) {
  return encodeURIComponent(String(value))
}

test('创建续费订单调用租户续费订单接口且只提交支付渠道', () => {
  const calls = []
  const api = loadTenantApi({
    post(url, data) {
      calls.push({ url, data })
      return Promise.resolve({ data: { data: { orderNo: 'SO-RENEW-001' } } })
    }
  })

  api.createTenantRenewalOrder({ channel: 'wechat' })

  assert.deepStrictEqual(calls, [
    {
      url: '/api/tenant/billing/renewal-orders',
      data: { channel: 'wechat' }
    }
  ])
})

test('租户订单支付页调用当前租户订单详情和 mock 支付成功接口', () => {
  const calls = []
  const api = loadTenantApi({
    get(url, options) {
      calls.push({ method: 'get', url, options })
      return Promise.resolve({ data: { data: { orderNo: 'SO-RENEW-001' } } })
    },
    post(url, data) {
      calls.push({ method: 'post', url, data })
      return Promise.resolve({ data: { data: { status: 'paid' } } })
    }
  })

  api.fetchTenantBillingOrder('SO/RENEW 001')
  api.markTenantOrderPaid('SO/RENEW 001', { providerTradeNo: 'mock-pay-SO-RENEW-001' })
  api.markTenantOrderFailed('SO/RENEW 001', { failReason: '用户取消' })

  assert.deepStrictEqual(calls, [
    {
      method: 'get',
      url: '/api/tenant/billing/orders/SO%2FRENEW%20001',
      options: undefined
    },
    {
      method: 'post',
      url: '/api/tenant/billing/orders/SO%2FRENEW%20001/pay-success',
      data: { providerTradeNo: 'mock-pay-SO-RENEW-001' }
    },
    {
      method: 'post',
      url: '/api/tenant/billing/orders/SO%2FRENEW%20001/pay-failed',
      data: { failReason: '用户取消' }
    }
  ])
})

test('平台异常订单处理接口编码订单号 path segment', () => {
  const calls = []
  const api = loadPlatformApi({
    patch(url, data) {
      calls.push({ url, data })
      return Promise.resolve({ data: { data: { handlingStatus: 'resolved' } } })
    }
  })

  api.updatePlatformOrderHandling('SO/ERR 001', { handlingStatus: 'resolved' })

  assert.deepStrictEqual(calls, [
    {
      url: '/api/platform/orders/SO%2FERR%20001/handling',
      data: { handlingStatus: 'resolved' }
    }
  ])
})

test('租户套餐中心创建续费订单后跳转订单支付页', () => {
  const source = fs.readFileSync(path.resolve(__dirname, '../src/views/BillingCenter.vue'), 'utf8')

  assert(source.includes("this.$router.push({"))
  assert(source.includes("name: 'TenantBillingOrderPayment'"))
  assert(source.includes('params: { orderNo: this.renewalOrder.orderNo }'))
})

test('租户订单支付页展示确认支付和取消支付的 mock 支付流程', () => {
  const source = fs.readFileSync(path.resolve(__dirname, '../src/views/TenantBillingOrderPayment.vue'), 'utf8')
  const routerSource = fs.readFileSync(path.resolve(__dirname, '../src/router/index.js'), 'utf8')

  assert(routerSource.includes("name: 'TenantBillingOrderPayment'"))
  assert(routerSource.includes("path: '/tenant/billing/orders/:orderNo'"))
  assert(source.includes('确认支付'))
  assert(source.includes('取消支付'))
  assert(source.includes('支付有效期'))
  assert(source.includes('不会真实扣款'))
  assert(source.includes('markTenantOrderPaid'))
  assert(source.includes('fetchTenantBillingOrder'))
  assert(source.includes('订单保持待支付，可在有效期内继续支付'))
})

test('租户订单支付成功后不能再取消支付', () => {
  const source = fs.readFileSync(path.resolve(__dirname, '../src/views/TenantBillingOrderPayment.vue'), 'utf8')

  assert(source.includes(':disabled="paying || order.status === \'paid\'"'))
  assert(source.includes("if (!this.order || this.order.status === 'paid') {"))
  assert(source.includes("this.$message.info('订单已支付，不能再取消支付')"))
})

test('平台订单页展示订单类型文案', () => {
  const source = fs.readFileSync(path.resolve(__dirname, '../src/views/PlatformOrders.vue'), 'utf8')

  assert(source.includes('label="类型"'))
  assert(source.includes('orderTypeLabel(row.orderType)'))
  assert(source.includes('orderTypeLabel(orderDetail.orderType)'))
  assert(source.includes("orderType === 'upgrade'"))
  assert(source.includes("return '升级'"))
  assert(source.includes("return '续费'"))
  assert(source.includes("return '新购'"))
})

test('平台订单页展示自动关单状态文案', () => {
  const source = fs.readFileSync(path.resolve(__dirname, '../src/views/PlatformOrders.vue'), 'utf8')

  assert(source.includes('<el-option label="已关单" value="closed" />'))
  assert(source.includes("status === 'closed'"))
  assert(source.includes("return '已关单'"))
  assert(source.includes("return 'info'"))
})

test('平台订单详情展示退款轨迹且不展示敏感支付凭证', () => {
  const source = fs.readFileSync(path.resolve(__dirname, '../src/views/PlatformOrders.vue'), 'utf8')

  assert(source.includes('退款轨迹'))
  assert(source.includes('orderDetail ? orderDetail.refundRecords : []'))
  assert(source.includes('empty-text="暂无退款记录"'))
  assert(source.includes('refundStatusLabel(row.refundStatus)'))
  assert(source.includes('prop="refundAmountCent" label="退款金额（分）"'))
  assert(!source.includes('refundProviderTradeNo'))
  assert(!source.includes('refundToken'))
})

test('平台订单详情展示支付回调对账状态和回调唯一键', () => {
  const source = fs.readFileSync(path.resolve(__dirname, '../src/views/PlatformOrders.vue'), 'utf8')

  assert(source.includes('reconciliationStatusLabel(row.reconciliationStatus)'))
  assert(source.includes('reconciliationStatusTagType(row.reconciliationStatus)'))
  assert(source.includes('prop="callbackKey" label="回调唯一键"'))
  assert(source.includes("status === 'matched'"))
  assert(source.includes("return '匹配'"))
  assert(source.includes("status === 'duplicate'"))
  assert(source.includes("return '重复'"))
  assert(source.includes("status === 'conflict'"))
  assert(source.includes("return '冲突'"))
  assert(source.includes("return '待核对'"))
  assert(!source.includes('callbackSignature'))
  assert(!source.includes('paymentSecret'))
})

test('平台订单详情展示结构化异常处理历史', () => {
  const source = fs.readFileSync(path.resolve(__dirname, '../src/views/PlatformOrders.vue'), 'utf8')

  assert(source.includes('处理时间线'))
  assert(source.includes('orderDetail ? orderDetail.handlingTimeline : []'))
  assert(source.includes('handlingLabel(row.handlingStatus)'))
  assert(source.includes('prop="handlingNote" label="处理说明"'))
})

test('平台支付回调对账摘要调用平台对账接口', () => {
  const calls = []
  const api = loadPlatformApi({
    get(url, options) {
      calls.push({ url, options })
      return Promise.resolve({ data: { data: { issueCallbackCount: 3 } } })
    }
  })

  api.fetchPlatformPaymentReconciliationSummary()

  assert.deepStrictEqual(calls, [
    {
      url: '/api/platform/payment-reconciliation/summary',
      options: undefined
    }
  ])
})

test('平台退款审核调用平台退款审核接口', () => {
  const calls = []
  const api = loadPlatformApi({
    patch(url, data) {
      calls.push({ url, data })
      return Promise.resolve({ data: { data: { refundStatus: 'approved' } } })
    }
  })

  api.reviewPlatformRefund(1001, {
    reviewStatus: 'approved',
    reviewNote: '已核对线下退款凭证'
  })

  assert.deepStrictEqual(calls, [
    {
      url: '/api/platform/refunds/1001/review',
      data: {
        reviewStatus: 'approved',
        reviewNote: '已核对线下退款凭证'
      }
    }
  ])
})

test('平台付费试用运营检查摘要调用平台检查接口', () => {
  const calls = []
  const api = loadPlatformApi({
    get(url, options) {
      calls.push({ url, options })
      return Promise.resolve({ data: { data: { failedPendingOrderCount: 1 } } })
    }
  })

  api.fetchPlatformTrialOperationChecklist()

  assert.deepStrictEqual(calls, [
    {
      url: '/api/platform/trial-operation/checklist',
      options: undefined
    }
  ])
})

test('平台订单详情支持退款审核状态文案', () => {
  const source = fs.readFileSync(path.join(__dirname, '../src/views/PlatformOrders.vue'), 'utf8')

  assert(source.includes("status === 'approved'"))
  assert(source.includes("status === 'rejected'"))
  assert(source.includes("status === 'needs_info'"))
  assert(source.includes('审核通过'))
  assert(source.includes('审核拒绝'))
  assert(source.includes('待补材料'))
})

test('平台套餐差价预览调用服务端计算接口且不传前端金额', () => {
  const calls = []
  const api = loadPlatformApi({
    post(url, data) {
      calls.push({ url, data })
      return Promise.resolve({ data: { data: { dueAmountCent: 6667 } } })
    }
  })

  api.previewPlatformTenantPlanChange(88, { targetPlanCode: 'professional' })

  assert.deepStrictEqual(calls, [
    {
      url: '/api/platform/tenants/88/plan-change-preview',
      data: { targetPlanCode: 'professional' }
    }
  ])
})

test('平台升级差价订单调用服务端订单接口且不传前端金额', () => {
  const calls = []
  const api = loadPlatformApi({
    post(url, data) {
      calls.push({ url, data })
      return Promise.resolve({ data: { data: { orderType: 'upgrade', amountCent: 6667 } } })
    }
  })

  api.createPlatformTenantUpgradeOrder(88, { targetPlanCode: 'professional', channel: 'wechat' })

  assert.deepStrictEqual(calls, [
    {
      url: '/api/platform/tenants/88/upgrade-orders',
      data: { targetPlanCode: 'professional', channel: 'wechat' }
    }
  ])
})
