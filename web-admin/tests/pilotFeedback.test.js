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

test('租户试点反馈 API 提供站内提交和本租户查询入口', () => {
  const source = readProjectFile('src/api/tenant.js')

  assert(source.includes('export function submitTenantPilotFeedback(data)'))
  assert(source.includes("request.post('/api/tenant/pilot-feedback', data)"))
  assert(source.includes('export function fetchTenantPilotFeedbacks()'))
  assert(source.includes("request.get('/api/tenant/pilot-feedback')"))
})

test('平台试点反馈 API 提供代租户登记反馈和问题入口', () => {
  const source = readProjectFile('src/api/platform.js')

  assert(source.includes('export function createPlatformPilotFeedback(tenantId, data)'))
  assert(source.includes('request.post(`/api/platform/pilot-feedback/tenants/${tenantId}/feedback`, data)'))
  assert(source.includes('export function fetchPlatformPilotFeedbacks(tenantId)'))
  assert(source.includes('request.get(`/api/platform/pilot-feedback/tenants/${tenantId}/feedback`)'))
  assert(source.includes('export function createPlatformPilotIssue(tenantId, data)'))
  assert(source.includes('request.post(`/api/platform/pilot-feedback/tenants/${tenantId}/issues`, data)'))
  assert(source.includes('export function fetchPlatformPilotIssues(tenantId)'))
  assert(source.includes('request.get(`/api/platform/pilot-feedback/tenants/${tenantId}/issues`)'))
  assert(source.includes('export function updatePlatformPilotIssueHandling(tenantId, issueId, data)'))
  assert(source.includes('request.patch(`/api/platform/pilot-feedback/tenants/${tenantId}/issues/${issueId}/handling`, data)'))
})

test('后端控制器提供租户提交和平台登记接口', () => {
  const tenantController = readProjectFile('../backend/saas-admin-api/src/main/java/com/aicode/saas/api/TenantConsoleController.java')
  const platformController = readProjectFile('../backend/saas-admin-api/src/main/java/com/aicode/saas/api/PlatformConsoleController.java')

  assert(tenantController.includes('@PostMapping("/pilot-feedback")'))
  assert(tenantController.includes('@GetMapping("/pilot-feedback")'))
  assert(tenantController.includes('submitTenantFeedback'))
  assert(tenantController.includes('tenantFeedbackRows'))
  assert(platformController.includes('@PostMapping("/pilot-feedback/tenants/{tenantId}/feedback")'))
  assert(platformController.includes('@GetMapping("/pilot-feedback/tenants/{tenantId}/feedback")'))
  assert(platformController.includes('@PostMapping("/pilot-feedback/tenants/{tenantId}/issues")'))
  assert(platformController.includes('@GetMapping("/pilot-feedback/tenants/{tenantId}/issues")'))
  assert(platformController.includes('@PatchMapping("/pilot-feedback/tenants/{tenantId}/issues/{issueId}/handling")'))
})

test('试点反馈入口不接外部工单或外部 IM', () => {
  const platformSource = readProjectFile('src/api/platform.js')
  const tenantSource = readProjectFile('src/api/tenant.js')

  const pilotApiText = [
    'submitTenantPilotFeedback',
    'fetchTenantPilotFeedbacks',
    'createPlatformPilotFeedback',
    'fetchPlatformPilotFeedbacks',
    'createPlatformPilotIssue',
    'fetchPlatformPilotIssues'
  ].map(name => {
    const source = platformSource.includes(name) ? platformSource : tenantSource
    const start = source.indexOf(name)
    return source.slice(Math.max(0, start - 80), start + 260)
  }).join('\n')
  assert(!pilotApiText.includes('externalTicket'))
  assert(!pilotApiText.includes('webhook'))
  assert(!pilotApiText.includes('sendEmail'))
  assert(!pilotApiText.includes('dingtalk'))
  assert(!pilotApiText.includes('feishu'))
})

test('试点反馈平台和租户页面路由菜单已注册', () => {
  const routerSource = readProjectFile('src/router/index.js')
  const appSource = readProjectFile('src/App.vue')

  assert(routerSource.includes('PlatformPilotFeedback'))
  assert(routerSource.includes("path: '/platform/pilot-feedback'"))
  assert(routerSource.includes('TenantPilotFeedback'))
  assert(routerSource.includes("path: '/tenant/pilot-feedback'"))
  assert(appSource.includes("path: '/platform/pilot-feedback', label: '试点反馈'"))
  assert(appSource.includes("path: '/tenant/pilot-feedback', label: '试点反馈'"))
})

test('平台试点反馈页面展示反馈列表、问题列表、筛选、详情和处理入口', () => {
  const source = readProjectFile('src/views/PlatformPilotFeedback.vue')

  assert(source.includes("name: 'PlatformPilotFeedback'"))
  assert(source.includes('试点反馈'))
  assert(source.includes('fetchPlatformPilotFeedbacks'))
  assert(source.includes('fetchPlatformPilotIssues'))
  assert(source.includes('createPlatformPilotFeedback'))
  assert(source.includes('createPlatformPilotIssue'))
  assert(source.includes('updatePlatformPilotIssueHandling'))
  assert(source.includes('feedbackRows'))
  assert(source.includes('issueRows'))
  assert(source.includes('categoryFilter'))
  assert(source.includes('statusFilter'))
  assert(source.includes('detailDialogVisible'))
  assert(source.includes('handlingDialogVisible'))
  assert(source.includes('processingRemark'))
  assert(source.includes('closeReason'))
})

test('租户试点反馈页面提供提交和本租户反馈查看入口', () => {
  const source = readProjectFile('src/views/TenantPilotFeedback.vue')

  assert(source.includes("name: 'TenantPilotFeedback'"))
  assert(source.includes('submitTenantPilotFeedback'))
  assert(source.includes('fetchTenantPilotFeedbacks'))
  assert(source.includes('feedbackRows'))
  assert(source.includes('submitFeedback'))
  assert(source.includes('containsSensitiveCredential'))
  assert(source.includes('不得包含明显凭据、连接串或内部堆栈'))
})

test('试点反馈页面移动端样式避免详情、状态按钮和备注输入遮挡', () => {
  const platformSource = readProjectFile('src/views/PlatformPilotFeedback.vue')
  const tenantSource = readProjectFile('src/views/TenantPilotFeedback.vue')

  assert(platformSource.includes('@media (max-width: 900px)'))
  assert(platformSource.includes('.pilot-feedback-actions'))
  assert(platformSource.includes('.handling-form'))
  assert(tenantSource.includes('@media (max-width: 900px)'))
  assert(tenantSource.includes('.tenant-feedback-form'))
  assert(tenantSource.includes('.tenant-feedback-actions'))
})
