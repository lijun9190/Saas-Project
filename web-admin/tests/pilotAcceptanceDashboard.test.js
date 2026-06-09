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

test('平台试点验收 API 提供指标、阻塞问题、状态和回归清单入口', () => {
  const source = readProjectFile('src/api/platform.js')

  assert(source.includes('export function fetchPlatformPilotAcceptanceMetrics(tenantId)'))
  assert(source.includes('request.get(`/api/platform/pilot-acceptance/tenants/${tenantId}/metrics`)'))
  assert(source.includes('export function fetchPlatformPilotAcceptanceBlockingIssues(tenantId)'))
  assert(source.includes('request.get(`/api/platform/pilot-acceptance/tenants/${tenantId}/blocking-issues`)'))
  assert(source.includes('export function updatePlatformPilotAcceptanceStatus(tenantId, data)'))
  assert(source.includes('request.patch(`/api/platform/pilot-acceptance/tenants/${tenantId}/status`, data)'))
  assert(source.includes('export function initializePlatformPilotRegressionChecklist(tenantId, versionNo)'))
  assert(source.includes('pathSegment(versionNo)'))
  assert(source.includes('request.post(`/api/platform/pilot-acceptance/tenants/${tenantId}/versions/${pathSegment(versionNo)}/regression-checklist`)'))
  assert(source.includes('export function fetchPlatformPilotRegressionChecklist(tenantId, versionNo)'))
  assert(source.includes('request.get(`/api/platform/pilot-acceptance/tenants/${tenantId}/versions/${pathSegment(versionNo)}/regression-checklist`)'))
  assert(source.includes('export function updatePlatformPilotRegressionChecklistItem(tenantId, itemId, data)'))
  assert(source.includes('request.patch(`/api/platform/pilot-acceptance/tenants/${tenantId}/regression-checklist/${itemId}`, data)'))
})

test('后端控制器提供试点验收看板接口', () => {
  const source = readProjectFile('../backend/saas-admin-api/src/main/java/com/aicode/saas/api/PlatformConsoleController.java')

  assert(source.includes('@GetMapping("/pilot-acceptance/tenants/{tenantId}/metrics")'))
  assert(source.includes('@GetMapping("/pilot-acceptance/tenants/{tenantId}/blocking-issues")'))
  assert(source.includes('@PatchMapping("/pilot-acceptance/tenants/{tenantId}/status")'))
  assert(source.includes('@PostMapping("/pilot-acceptance/tenants/{tenantId}/versions/{versionNo}/regression-checklist")'))
  assert(source.includes('@GetMapping("/pilot-acceptance/tenants/{tenantId}/versions/{versionNo}/regression-checklist")'))
  assert(source.includes('@PatchMapping("/pilot-acceptance/tenants/{tenantId}/regression-checklist/{itemId}")'))
  assert(source.includes('updateAcceptanceStatus'))
  assert(source.includes('initializeChecklist'))
  assert(source.includes('updateChecklistItem'))
})

test('试点验收看板路由菜单已注册', () => {
  const routerSource = readProjectFile('src/router/index.js')
  const appSource = readProjectFile('src/App.vue')

  assert(routerSource.includes('PlatformPilotAcceptanceDashboard'))
  assert(routerSource.includes("path: '/platform/pilot-acceptance'"))
  assert(appSource.includes("path: '/platform/pilot-acceptance', label: '试点验收'"))
})

test('试点验收看板展示状态、指标、阻塞问题、回归清单和验收结论', () => {
  const source = readProjectFile('src/views/PlatformPilotAcceptanceDashboard.vue')

  assert(source.includes("name: 'PlatformPilotAcceptanceDashboard'"))
  assert(source.includes('试点验收'))
  assert(source.includes('fetchPlatformPilotReleaseWorkbench'))
  assert(source.includes('fetchPlatformPilotAcceptanceMetrics'))
  assert(source.includes('fetchPlatformPilotAcceptanceBlockingIssues'))
  assert(source.includes('updatePlatformPilotAcceptanceStatus'))
  assert(source.includes('initializePlatformPilotRegressionChecklist'))
  assert(source.includes('fetchPlatformPilotRegressionChecklist'))
  assert(source.includes('updatePlatformPilotRegressionChecklistItem'))
  assert(source.includes('acceptanceRows'))
  assert(source.includes('tenantIdFilter'))
  assert(source.includes('versionNoFilter'))
  assert(source.includes('acceptanceStatusFilter'))
  assert(source.includes('ownerUserIdFilter'))
  assert(source.includes('metricsDialogVisible'))
  assert(source.includes('blockingDialogVisible'))
  assert(source.includes('statusDialogVisible'))
  assert(source.includes('checklistDialogVisible'))
  assert(source.includes('acceptanceStatusForm'))
  assert(source.includes('checklistRows'))
  assert(source.includes('regressionRemark'))
  assert(source.includes('linkedIssueId'))
  assert(source.includes('不展示租户客户、合同、附件或报表明细'))
})

test('试点验收看板移动端样式避免操作按钮、状态表单和清单表格遮挡', () => {
  const source = readProjectFile('src/views/PlatformPilotAcceptanceDashboard.vue')

  assert(source.includes('@media (max-width: 900px)'))
  assert(source.includes('.pilot-acceptance-actions'))
  assert(source.includes('.acceptance-status-form'))
  assert(source.includes('.regression-checklist-table'))
})
