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

test('平台租户运营备注 API 提供生命周期、备注和待办方法', () => {
  const source = readProjectFile('src/api/platform.js')

  assert(source.includes('export function updatePlatformTenantLifecycleStatus(tenantId, data)'))
  assert(source.includes('request.patch(`/api/platform/tenant-delivery/tenants/${tenantId}/lifecycle-status`, data)'))
  assert(source.includes('export function fetchPlatformTenantLifecycleHistory(tenantId)'))
  assert(source.includes('request.get(`/api/platform/tenant-delivery/tenants/${tenantId}/lifecycle-history`)'))
  assert(source.includes('export function createPlatformTenantOpsNote(tenantId, data)'))
  assert(source.includes('request.post(`/api/platform/tenant-delivery/tenants/${tenantId}/ops-notes`, data)'))
  assert(source.includes('export function fetchPlatformTenantOpsNotes(tenantId)'))
  assert(source.includes('request.get(`/api/platform/tenant-delivery/tenants/${tenantId}/ops-notes`)'))
  assert(source.includes('export function deletePlatformTenantOpsNote(tenantId, noteId)'))
  assert(source.includes('request.delete(`/api/platform/tenant-delivery/tenants/${tenantId}/ops-notes/${noteId}`)'))
  assert(source.includes('export function updatePlatformTenantOpsNoteFollowTime(tenantId, noteId, data)'))
  assert(source.includes('request.patch(`/api/platform/tenant-delivery/tenants/${tenantId}/ops-notes/${noteId}/follow-time`, data)'))
  assert(source.includes('export function fetchPlatformTenantOpsTodos(tenantId, params = {})'))
  assert(source.includes('request.get(`/api/platform/tenant-delivery/tenants/${tenantId}/ops-todos`, { params })'))
  assert(source.includes('export function completePlatformTenantOpsTodo(tenantId, todoId)'))
  assert(source.includes('request.patch(`/api/platform/tenant-delivery/tenants/${tenantId}/ops-todos/${todoId}/complete`)'))
})

test('平台租户交付工作台展示生命周期、交付状态和内部运营提示', () => {
  const source = readProjectFile('src/views/PlatformTenantDeliveryWorkbench.vue')

  assert(source.includes('openOpsDetail'))
  assert(source.includes('运营详情'))
  assert(source.includes('生命周期状态'))
  assert(source.includes('交付状态'))
  assert(source.includes('仅为内部运营状态，不代表真实支付或外部合同状态'))
  assert(source.includes('updatePlatformTenantLifecycleStatus'))
  assert(source.includes('fetchPlatformTenantLifecycleHistory'))
  assert(source.includes('lifecycleStatusForm'))
  assert(source.includes('lifecycleStatusOptions'))
  assert(source.includes('saveLifecycleStatus'))
  assert(source.includes('生命周期状态变更原因不能为空'))
})

test('平台租户交付工作台支持运营备注新增、软删除和跟进时间更新', () => {
  const source = readProjectFile('src/views/PlatformTenantDeliveryWorkbench.vue')

  assert(source.includes('createPlatformTenantOpsNote'))
  assert(source.includes('fetchPlatformTenantOpsNotes'))
  assert(source.includes('deletePlatformTenantOpsNote'))
  assert(source.includes('updatePlatformTenantOpsNoteFollowTime'))
  assert(source.includes('opsNoteForm'))
  assert(source.includes('noteType'))
  assert(source.includes('nextFollowAt'))
  assert(source.includes('新增备注'))
  assert(source.includes('软删除'))
  assert(source.includes('更新跟进时间'))
  assert(source.includes('备注内容不能为空'))
  assert(source.includes('密码、Token、密钥或外部凭据'))
  assert(!source.includes('customerNoteId'))
  assert(!source.includes('customerId:'))
})

test('平台租户交付工作台支持待办筛选和标记完成', () => {
  const source = readProjectFile('src/views/PlatformTenantDeliveryWorkbench.vue')

  assert(source.includes('fetchPlatformTenantOpsTodos'))
  assert(source.includes('completePlatformTenantOpsTodo'))
  assert(source.includes('todoStatusFilter'))
  assert(source.includes('loadOpsTodos'))
  assert(source.includes('completeOpsTodo'))
  assert(source.includes('逾期'))
  assert(source.includes('已完成'))
  assert(source.includes('已取消'))
  assert(source.includes('标记完成'))
})

test('平台租户运营详情不展示租户敏感业务明细或外部通知承诺', () => {
  const source = readProjectFile('src/views/PlatformTenantDeliveryWorkbench.vue')

  assert(!source.includes('contactEmail'))
  assert(!source.includes('contactPhone'))
  assert(!source.includes('contractNo'))
  assert(!source.includes('externalTicket'))
  assert(!source.includes('sendEmail'))
  assert(!source.includes('notifyTenant'))
})
