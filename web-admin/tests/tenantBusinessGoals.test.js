const assert = require('assert')
const fs = require('fs')
const path = require('path')

function readProjectFile(relativePath) {
  return fs.readFileSync(path.resolve(__dirname, '..', relativePath), 'utf8')
}

function readRepoFile(relativePath) {
  return fs.readFileSync(path.resolve(__dirname, '..', '..', relativePath), 'utf8')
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

test('经营目标前端 API 覆盖目标列表、进度、创建、编辑和停用且不提交租户编号', () => {
  const api = readProjectFile('src/api/tenant.js')

  ;[
    'fetchTenantBusinessGoals',
    'fetchTenantBusinessGoalProgress',
    'createTenantBusinessGoal',
    'updateTenantBusinessGoal',
    'disableTenantBusinessGoal'
  ].forEach(name => assert(api.includes(name)))
  assert(api.includes("request.get('/api/tenant/crm/business-goals'"))
  assert(api.includes("request.get('/api/tenant/crm/business-goals/progress'"))
  assert(api.includes("request.post('/api/tenant/crm/business-goals'"))
  assert(api.includes("request.patch(`/api/tenant/crm/business-goals/${goalId}`"))
  assert(api.includes("request.patch(`/api/tenant/crm/business-goals/${goalId}/status`"))
  assert(!api.includes('tenantId: data.tenantId'))
})

test('经营目标页面注册租户路由和侧边栏入口', () => {
  const router = readProjectFile('src/router/index.js')
  const app = readProjectFile('src/App.vue')

  assert(router.includes("path: '/tenant/crm/business-goals'"))
  assert(router.includes("component: view('TenantBusinessGoals')"))
  assert(app.includes("path: '/tenant/crm/business-goals'"))
  assert(app.includes("label: '经营目标'"))
})

test('经营目标页面展示目标、达成率、差距、排名和金额脱敏状态', () => {
  const source = readProjectFile('src/views/TenantBusinessGoals.vue')

  ;[
    'goalRows',
    'progressRows',
    'completionRate',
    'gapValue',
    'rank',
    'amountMasked',
    '需金额权限',
    'v-loading="loading"',
    'empty-text="暂无经营目标"',
    '@media (max-width: 900px)'
  ].forEach(keyword => assert(source.includes(keyword)))
})

test('经营目标页面支持创建、编辑、停用和周期指标筛选', () => {
  const source = readProjectFile('src/views/TenantBusinessGoals.vue')

  ;[
    'loadBusinessGoals()',
    'loadGoalProgress()',
    'submitBusinessGoal()',
    'editBusinessGoal(row)',
    'disableBusinessGoal(row)',
    'filters.periodType',
    'filters.periodKey',
    'filters.metricCode',
    'goalForm.metricCode',
    'goalForm.dimensionType'
  ].forEach(keyword => assert(source.includes(keyword)))
})

test('经营目标后端控制器暴露租户内目标和进度接口', () => {
  const controller = readRepoFile('backend/saas-admin-api/src/main/java/com/aicode/saas/api/TenantConsoleController.java')

  assert(controller.includes('@GetMapping("/crm/business-goals")'))
  assert(controller.includes('@GetMapping("/crm/business-goals/progress")'))
  assert(controller.includes('@PostMapping("/crm/business-goals")'))
  assert(controller.includes('@PatchMapping("/crm/business-goals/{goalId}")'))
  assert(controller.includes('@PatchMapping("/crm/business-goals/{goalId}/status")'))
  assert(controller.includes('tenantBusinessGoalService'))
  assert(controller.includes('tenantBusinessGoalProgressService'))
})
