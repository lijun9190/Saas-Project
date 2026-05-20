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

test('平台租户 API 提供状态变更历史查询方法', () => {
  const source = readProjectFile('src/api/platform.js')

  assert(source.includes('export function fetchPlatformTenantStatusHistory(tenantId)'))
  assert(source.includes('request.get(`/api/platform/tenants/${tenantId}/status-history`)'))
})

test('平台租户详情弹窗引用状态历史接口并与详情一起加载', () => {
  const source = readProjectFile('src/views/PlatformTenants.vue')

  assert(source.includes('fetchPlatformTenantStatusHistory'))
  assert(source.includes('statusHistoryLoading'))
  assert(source.includes('tenantStatusHistory'))
  assert(source.includes('loadTenantStatusHistory'))
  assert(source.includes('Promise.all(['))
  assert(source.includes('fetchPlatformTenantDetail(row.tenantId)'))
  assert(source.includes('fetchPlatformTenantStatusHistory(tenantId)'))
})

test('平台租户详情弹窗展示状态变更历史表格核心字段和空状态', () => {
  const source = readProjectFile('src/views/PlatformTenants.vue')

  assert(source.includes('状态变更历史'))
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

test('平台租户详情关闭或重新打开时清理上一租户状态历史', () => {
  const source = readProjectFile('src/views/PlatformTenants.vue')

  assert(source.includes('@closed="resetTenantDetail"'))
  assert(source.includes('resetTenantDetail'))
  assert(source.includes('this.tenantDetail = null'))
  assert(source.includes('this.tenantStatusHistory = []'))
  assert(source.includes('this.statusHistoryLoading = false'))
})
