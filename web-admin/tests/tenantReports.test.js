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
  assert(teamSource.includes('fetchTenantBossDashboardLostReviewStats'))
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
  assert(teamSource.includes('输单复盘'))
  assert(teamSource.includes('competitorStats'))
  assert(teamSource.includes('lostReview'))
  assert(revenueSource.includes('风险摘要'))
  assert(revenueSource.includes('summary.salesGoal'))
  assert(teamSource.includes('summary.memberGoalBreakdown'))
  assert(revenueSource.includes('summary.salesTrend'))
  assert(revenueSource.includes('summary.expectedRevenueTrend'))
  assert(revenueSource.includes('summary.stageStats'))
  assert(teamSource.includes('bossDashboard.memberRanking'))
  assert(teamSource.includes('bossDashboard.lossReasonStats'))
  assert(revenueSource.includes('summary.crmRiskSummary'))
})

test('报表图表组件支持柱状、折线和漏斗图，并接入销售漏斗', () => {
  const chartSource = readProjectFile('src/components/ReportChart.vue')
  const revenueSource = readProjectFile('src/views/TenantRevenueReports.vue')

  assert(chartSource.includes("default: 'bar'"))
  assert(chartSource.includes("'line'"))
  assert(chartSource.includes("'funnel'"))
  assert(chartSource.includes('chart-funnel-row'))
  assert(revenueSource.includes('ReportChart'))
  assert(revenueSource.includes("type=\"funnel\""))
  assert(revenueSource.includes('conversionRate'))
  assert(revenueSource.includes('openStageOpportunities'))
})

test('经营报表接入收入预测和来源转化报表', () => {
  const apiSource = readProjectFile('src/api/tenant.js')
  const revenueSource = readProjectFile('src/views/TenantRevenueReports.vue')

  assert(apiSource.includes('fetchTenantRevenueForecast'))
  assert(apiSource.includes('/api/tenant/crm/revenue-forecast'))
  assert(apiSource.includes('fetchTenantSourceConversionReport'))
  assert(apiSource.includes('/api/tenant/crm/source-conversions'))
  assert(revenueSource.includes('forecastRange'))
  assert(revenueSource.includes('revenueForecast'))
  assert(revenueSource.includes('sourceConversionRows'))
  assert(revenueSource.includes('openSourceLeads'))
})

test('报表中心支持保存视图和自定义指标配置', () => {
  const apiSource = readProjectFile('src/api/tenant.js')
  const reportsSource = readProjectFile('src/views/TenantReports.vue')

  assert(apiSource.includes('fetchTenantReportViews'))
  assert(apiSource.includes('saveTenantReportView'))
  assert(apiSource.includes('fetchTenantReportMetrics'))
  assert(apiSource.includes('saveTenantReportMetric'))
  assert(apiSource.includes('/api/tenant/crm/reports/views'))
  assert(apiSource.includes('/api/tenant/crm/reports/metrics'))
  assert(reportsSource.includes('我的视图'))
  assert(reportsSource.includes('共享视图'))
  assert(reportsSource.includes('自定义指标'))
  assert(reportsSource.includes('metricRows'))
})

test('报表中心支持交叉分析、快照和目标偏差分析入口', () => {
  const apiSource = readProjectFile('src/api/tenant.js')
  const reportsSource = readProjectFile('src/views/TenantReports.vue')

  assert(apiSource.includes('fetchTenantPivotReport'))
  assert(apiSource.includes('createTenantReportSnapshot'))
  assert(apiSource.includes('fetchTenantGoalVarianceReport'))
  assert(apiSource.includes('/api/tenant/crm/reports/pivot'))
  assert(apiSource.includes('/api/tenant/crm/reports/snapshots'))
  assert(apiSource.includes('/api/tenant/crm/reports/goal-variance'))
  assert(reportsSource.includes('交叉分析表'))
  assert(reportsSource.includes('CSV 导出'))
  assert(reportsSource.includes('报表快照'))
  assert(reportsSource.includes('目标偏差'))
  assert(reportsSource.includes('pivotRows'))
  assert(reportsSource.includes('goalVarianceRows'))
})
