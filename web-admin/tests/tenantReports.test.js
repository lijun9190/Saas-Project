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
  const reportsSource = readProjectFile('src/views/TenantReports.vue')
  const teamSource = readProjectFile('src/views/TenantTeamReports.vue')

  assert(reportsSource.includes('fetchTenantSalesWorkbench'))
  assert(reportsSource.includes('loadReports'))
  assert(reportsSource.includes('openRevenueReports'))
  assert(reportsSource.includes('openTeamReports'))
  assert(teamSource.includes('fetchTenantBossDashboardSummary'))
  assert(teamSource.includes('fetchTenantBossDashboardMemberRanking'))
  assert(teamSource.includes('fetchTenantBossDashboardLossReasonStats'))
  assert(teamSource.includes('loadProfessionalReports'))
  assert(teamSource.includes('professionalLimited'))
})

test('报表中心展示目标、趋势、成员排行、输单原因和风险摘要', () => {
  const reportsSource = readProjectFile('src/views/TenantReports.vue')
  const revenueSource = readProjectFile('src/views/TenantRevenueReports.vue')
  const teamSource = readProjectFile('src/views/TenantTeamReports.vue')

  assert(reportsSource.includes('报表中心'))
  assert(revenueSource.includes('目标达成'))
  assert(teamSource.includes('成员目标'))
  assert(revenueSource.includes('最近 7 天销售趋势'))
  assert(revenueSource.includes('预计收入趋势'))
  assert(teamSource.includes('成员排行'))
  assert(teamSource.includes('输单原因'))
  assert(revenueSource.includes('风险摘要'))
  assert(revenueSource.includes('summary.salesGoal'))
  assert(teamSource.includes('summary.memberGoalBreakdown'))
  assert(revenueSource.includes('summary.salesTrend'))
  assert(revenueSource.includes('summary.expectedRevenueTrend'))
  assert(teamSource.includes('bossDashboard.memberRanking'))
  assert(teamSource.includes('bossDashboard.lossReasonStats'))
  assert(revenueSource.includes('summary.crmRiskSummary'))
})
