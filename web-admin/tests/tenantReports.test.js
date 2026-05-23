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

function readProjectFile(relativePath) {
  return fs.readFileSync(path.join(__dirname, '..', relativePath), 'utf8')
}

test('租户侧菜单和路由提供独立报表中心入口', () => {
  const appSource = readProjectFile('src/App.vue')
  const routerSource = readProjectFile('src/router/index.js')

  assert(appSource.includes("path: '/tenant/crm/reports'"))
  assert(appSource.includes("label: '报表中心'"))
  assert(appSource.includes("permission: 'crm.opportunity.manage'"))
  assert(routerSource.includes("import TenantReports from '../views/TenantReports.vue'"))
  assert(routerSource.includes("path: '/tenant/crm/reports'"))
  assert(routerSource.includes('component: TenantReports'))
  assert(routerSource.includes("space: 'tenant'"))
})

test('报表中心复用销售工作台和老板看板统计接口', () => {
  const source = readProjectFile('src/views/TenantReports.vue')

  assert(source.includes('fetchTenantSalesWorkbench'))
  assert(source.includes('fetchTenantBossDashboardSummary'))
  assert(source.includes('fetchTenantBossDashboardMemberRanking'))
  assert(source.includes('fetchTenantBossDashboardLossReasonStats'))
  assert(source.includes('loadReports'))
  assert(source.includes('loadProfessionalReports'))
  assert(source.includes('professionalLimited'))
})

test('报表中心展示目标、趋势、成员排行、输单原因和风险摘要', () => {
  const source = readProjectFile('src/views/TenantReports.vue')

  assert(source.includes('报表中心'))
  assert(source.includes('目标达成'))
  assert(source.includes('成员目标'))
  assert(source.includes('最近 7 天销售趋势'))
  assert(source.includes('预计收入趋势'))
  assert(source.includes('成员排行'))
  assert(source.includes('输单原因'))
  assert(source.includes('风险摘要'))
  assert(source.includes('summary.salesGoal'))
  assert(source.includes('summary.memberGoalBreakdown'))
  assert(source.includes('summary.salesTrend'))
  assert(source.includes('summary.expectedRevenueTrend'))
  assert(source.includes('bossDashboard.memberRanking'))
  assert(source.includes('bossDashboard.lossReasonStats'))
  assert(source.includes('summary.crmRiskSummary'))
})
