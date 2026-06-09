const assert = require('assert')
const fs = require('fs')
const path = require('path')

function readProjectFile(relativePath) {
  return fs.readFileSync(path.resolve(__dirname, '..', relativePath), 'utf8')
}

function readRepoFile(relativePath) {
  return fs.readFileSync(path.resolve(__dirname, '..', '..', relativePath), 'utf8')
}

function extractFunction(source, name) {
  const start = source.indexOf(`export function ${name}`)
  assert(start >= 0, `${name} should exist`)
  const end = source.indexOf('\n}\n', start)
  assert(end > start, `${name} should have a function body`)
  return source.slice(start, end + 3)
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

test('预测提交前端 API 提供提交方法且不提交租户编号', () => {
  const api = readProjectFile('src/api/tenant.js')
  const fn = extractFunction(api, 'submitTenantOpportunityForecastCommit')

  assert(fn.includes("request.post('/api/tenant/crm/opportunity-forecast/commits'"))
  ;[
    'periodType: data.periodType',
    'periodKey: data.periodKey',
    'scopeType: data.scopeType',
    'ownerUserId: data.ownerUserId || null',
    'departmentId: data.departmentId || null',
    'pipelineCode: data.pipelineCode || null',
    'commitAmountCent: data.commitAmountCent',
    'bestCaseAmountCent: data.bestCaseAmountCent',
    'conservativeAmountCent: data.conservativeAmountCent',
    'note: data.note'
  ].forEach(keyword => assert(fn.includes(keyword)))
  assert(!fn.includes('tenantId'))
})

test('预测提交页面注册租户路由和侧边栏入口', () => {
  const router = readProjectFile('src/router/index.js')
  const app = readProjectFile('src/App.vue')

  assert(router.includes("path: '/tenant/crm/forecast-commit'"))
  assert(router.includes("component: view('TenantForecastCommit')"))
  assert(app.includes("path: '/tenant/crm/forecast-commit'"))
  assert(app.includes("label: '预测提交'"))
})

test('预测提交页面支持周期范围管道金额备注和提交结果展示', () => {
  const source = readProjectFile('src/views/TenantForecastCommit.vue')

  ;[
    "name: 'TenantForecastCommit'",
    'TenantMemberSelect',
    'TenantDepartmentSelect',
    'submitTenantOpportunityForecastCommit',
    'fetchTenantSalesProcess',
    'commitForm.periodType',
    'commitForm.periodKey',
    'commitForm.scopeType',
    'commitForm.ownerUserId',
    'commitForm.departmentId',
    'commitForm.pipelineCode',
    'commitForm.commitAmountCent',
    'commitForm.bestCaseAmountCent',
    'commitForm.conservativeAmountCent',
    'commitForm.note',
    'validateCommitForm',
    'submitForecastCommit',
    'lastCommitResult',
    'snapshotCount',
    '@media (max-width: 900px)'
  ].forEach(keyword => assert(source.includes(keyword)))
  assert(source.includes('<tenant-member-select v-if="commitForm.scopeType === \'owner\'"'))
  assert(source.includes('<tenant-department-select v-if="commitForm.scopeType === \'department\'"'))
})

test('预测提交后端控制器暴露租户内提交接口', () => {
  const controller = readRepoFile('backend/saas-admin-api/src/main/java/com/aicode/saas/api/TenantConsoleController.java')

  assert(controller.includes('@PostMapping("/crm/opportunity-forecast/commits")'))
  assert(controller.includes('submitOpportunityForecastCommit'))
  assert(controller.includes('tenantOpportunityForecastCommitService'))
  assert(controller.includes('context.getTenantId(), context.getUserId(), context.getRoleCode()'))
})
