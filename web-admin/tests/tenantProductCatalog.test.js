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

test('租户产品、报价和合同 API 覆盖成交闭环', () => {
  const source = readProjectFile('src/api/tenant.js')

  assert(source.includes('export function fetchTenantProducts'))
  assert(source.includes("request.get('/api/tenant/crm/products'"))
  assert(source.includes('export function createTenantProduct'))
  assert(source.includes('export function updateTenantProductStatus'))
  assert(source.includes('export function fetchTenantOpportunityLineItems'))
  assert(source.includes('export function saveTenantOpportunityLineItems'))
  assert(source.includes('export function fetchTenantQuotes'))
  assert(source.includes('export function createTenantQuoteFromOpportunity'))
  assert(source.includes('export function reviseTenantQuote'))
  assert(source.includes('export function updateTenantQuoteStatus'))
  assert(source.includes('export function fetchTenantContracts'))
  assert(source.includes('export function createTenantContractFromOpportunity'))
  assert(source.includes('export function createTenantContractVersion'))
  assert(source.includes('export function updateTenantContractStatus'))
})

test('租户产品目录页面提供产品维护入口并接入路由菜单', () => {
  const view = readProjectFile('src/views/TenantProducts.vue')
  const router = readProjectFile('src/router/index.js')
  const app = readProjectFile('src/App.vue')

  assert(view.includes('name: \'TenantProducts\''))
  assert(view.includes('fetchTenantProducts'))
  assert(view.includes('createTenantProduct'))
  assert(view.includes('updateTenantProductStatus'))
  assert(view.includes('产品目录'))
  assert(router.includes('TenantProducts'))
  assert(router.includes('/tenant/crm/products'))
  assert(app.includes('产品目录'))
})

test('租户产品目录页面展示价格版本、组合成员和启停历史', () => {
  const view = readProjectFile('src/views/TenantProducts.vue')
  const api = readProjectFile('src/api/tenant.js')

  assert(view.includes('价格版本'))
  assert(view.includes('组合成员'))
  assert(view.includes('启停历史'))
  assert(view.includes('currentVersionNo'))
  assert(view.includes('priceVersionCount'))
  assert(view.includes('bundleItems'))
  assert(view.includes('statusHistory'))
  assert(view.includes('bundleItemDrafts'))
  assert(view.includes('addBundleItem'))
  assert(view.includes('removeBundleItem'))
  assert(view.includes('bundleItems: this.normalizedBundleItems()'))
  assert(api.includes('bundleItems: data.bundleItems || []'))
})

test('商机页面支持产品明细、报价和合同入口', () => {
  const source = readProjectFile('src/views/TenantOpportunities.vue')

  assert(source.includes('fetchTenantOpportunityLineItems'))
  assert(source.includes('saveTenantOpportunityLineItems'))
  assert(source.includes('fetchTenantQuotes'))
  assert(source.includes('createTenantQuoteFromOpportunity'))
  assert(source.includes('updateTenantQuoteStatus'))
  assert(source.includes('reviseTenantQuote'))
  assert(source.includes('createTenantContractFromOpportunity'))
  assert(source.includes('attachmentTemplateCode'))
  assert(source.includes('产品明细'))
  assert(source.includes('报价单'))
  assert(source.includes('报价版本'))
  assert(source.includes('有效期'))
  assert(source.includes('折扣原因'))
  assert(source.includes('状态历史'))
  assert(source.includes('复制修订'))
  assert(source.includes('生成合同'))
})

test('报价合同动作继续使用商机行上下文且不新增手填对象 ID', () => {
  const source = readProjectFile('src/views/TenantOpportunities.vue')
  const api = readProjectFile('src/api/tenant.js')

  assert(source.includes('createTenantQuoteFromOpportunity(row.id'))
  assert(source.includes('createTenantContractFromOpportunity(row.id'))
  assert(source.includes('updateTenantQuoteStatus(quotes[0].id'))
  assert(source.includes('reviseTenantQuote(quotes[0].id'))
  assert(api.includes('export function createTenantContractVersion'))
  assert(api.includes('request.post(`/api/tenant/crm/contracts/${contractId}/versions`, data)'))
  assert(api.includes('voidReason: body.voidReason'))
  assert(api.includes('terminateReason: body.terminateReason'))
  assert(source.includes('approvalStatusText'))
  assert(source.includes('approvalTriggerText'))
  assert(source.includes('submitResult.data.data'))
  assert(api.includes('status: typeof data === \'string\' ? data : data.status'))
  assert(!api.includes('approvalRequired:'))
  assert(!api.includes('approvalStatus:'))
  assert(!source.includes('v-model="quoteId"'))
  assert(!source.includes('v-model="contractId"'))
  assert(!source.includes('v-model="ticketId"'))
  assert(!source.includes('placeholder="报价ID"'))
  assert(!source.includes('placeholder="合同ID"'))
  assert(!source.includes('placeholder="工单ID"'))
})
