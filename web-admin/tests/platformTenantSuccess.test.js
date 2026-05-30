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

test('平台客户成功页面接入功能使用统计和跟进列表', () => {
  const source = readProjectFile('src/views/PlatformTenantSuccess.vue')

  assert(source.includes('fetchPlatformFeatureUsageSummary'))
  assert(source.includes('fetchPlatformCustomerSuccessFollowUps'))
  assert(source.includes('exportPlatformFeatureUsageSummary'))
  assert(source.includes('功能使用统计'))
  assert(source.includes('客户成功跟进'))
  assert(source.includes('totalUsageCount'))
  assert(source.includes('followUpPriority'))
  assert(!source.includes('contactEmail'))
  assert(!source.includes('contactPhone'))
})

test('平台客户成功路由和菜单已注册', () => {
  const routerSource = readProjectFile('src/router/index.js')
  const appSource = readProjectFile('src/App.vue')

  assert(routerSource.includes('PlatformTenantSuccess'))
  assert(routerSource.includes("path: '/platform/customer-success'"))
  assert(appSource.includes("path: '/platform/customer-success', label: '客户成功'"))
})

test('平台功能使用统计 API 提供查询和导出方法', () => {
  const source = readProjectFile('src/api/platform.js')

  assert(source.includes('export function fetchPlatformFeatureUsageSummary(params = {})'))
  assert(source.includes("request.get('/api/platform/feature-usage/summary'"))
  assert(source.includes('export function exportPlatformFeatureUsageSummary(params = {})'))
  assert(source.includes("request.get('/api/platform/feature-usage/export'"))
  assert(source.includes('export function fetchPlatformCustomerSuccessFollowUps()'))
  assert(source.includes("request.get('/api/platform/customer-success/follow-ups')"))
})
