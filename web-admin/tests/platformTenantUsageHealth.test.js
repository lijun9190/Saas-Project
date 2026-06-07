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

test('平台租户使用健康度 API 提供工作台聚合和检查清单方法', () => {
  const source = readProjectFile('src/api/platform.js')

  assert(source.includes('export function fetchPlatformTenantUsageHealthRows()'))
  assert(source.includes("request.get('/api/platform/tenant-delivery/usage-health')"))
  assert(source.includes('export function fetchPlatformTenantOpsChecklist(tenantId)'))
  assert(source.includes('request.get(`/api/platform/tenant-delivery/tenants/${tenantId}/ops-checklist`)'))
})

test('平台租户交付工作台展示健康度关键指标并支持异常筛选排序', () => {
  const source = readProjectFile('src/views/PlatformTenantDeliveryWorkbench.vue')

  assert(source.includes('fetchPlatformTenantUsageHealthRows'))
  assert(source.includes('healthLevelFilter'))
  assert(source.includes('healthSortDescending'))
  assert(source.includes('toggleHealthSort'))
  assert(source.includes('placeholder="健康度"'))
  assert(source.includes('健康度排序'))
  assert(source.includes('healthLevel'))
  assert(source.includes('recentLoginCount'))
  assert(source.includes('activeMemberCount'))
  assert(source.includes('customerCount'))
  assert(source.includes('automationTriggerCount'))
  assert(source.includes('healthLevelLabel'))
  assert(source.includes('healthLevelTagType'))
  assert(source.includes('高风险使用'))
})

test('平台租户交付工作台展示运维检查清单详情', () => {
  const source = readProjectFile('src/views/PlatformTenantDeliveryWorkbench.vue')

  assert(source.includes('fetchPlatformTenantOpsChecklist'))
  assert(source.includes('opsChecklistDialogVisible'))
  assert(source.includes('opsChecklistRows'))
  assert(source.includes('openOpsChecklist'))
  assert(source.includes('运维检查清单'))
  assert(source.includes('prop="checkCode"'))
  assert(source.includes('prop="impact"'))
  assert(source.includes('prop="suggestedAction"'))
  assert(source.includes('prop="lastCheckedAt"'))
  assert(source.includes('empty-text="暂无运维检查项"'))
})

test('平台租户健康度控制器入口只暴露平台聚合字段', () => {
  const source = readProjectFile('../backend/saas-admin-api/src/main/java/com/aicode/saas/api/PlatformConsoleController.java')

  assert(source.includes('PlatformTenantUsageHealthService'))
  assert(source.includes('PlatformTenantOpsChecklistService'))
  assert(source.includes('@GetMapping("/tenant-delivery/usage-health")'))
  assert(source.includes('@GetMapping("/tenant-delivery/tenants/{tenantId}/ops-checklist")'))
  assert(source.includes('tenantUsageHealth'))
  assert(source.includes('tenantOpsChecklist'))
})

test('平台租户交付工作台不展示健康度敏感业务明细', () => {
  const source = readProjectFile('src/views/PlatformTenantDeliveryWorkbench.vue')

  assert(!source.includes('contactEmail'))
  assert(!source.includes('contactPhone'))
  assert(!source.includes('customerName'))
  assert(!source.includes('contractNo'))
  assert(!source.includes('attachment'))
  assert(!source.includes('noteContent'))
  assert(!source.includes('token'))
  assert(!source.includes('secret'))
  assert(!source.includes('password'))
})
