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

test('数据质量和图表化报表 API 覆盖仪表盘、筛选、漏斗、趋势和成员钻取', () => {
  const api = readProjectFile('src/api/tenant.js')

  assert(api.includes('fetchTenantDataQualityDashboard'))
  assert(api.includes('/api/tenant/crm/data-quality/dashboard'))
  assert(api.includes('createTenantDataQualityTasks'))
  assert(api.includes('fetchTenantReportFilters'))
  assert(api.includes('fetchTenantFunnelStageDrillDown'))
  assert(api.includes('fetchTenantSalesTrendReport'))
  assert(api.includes('fetchTenantMemberPerformanceDetail'))
})

test('报表中心提供统一筛选栏、数据质量仪表盘、漏斗钻取、趋势图表和成员业绩钻取入口', () => {
  const reports = readProjectFile('src/views/TenantReports.vue')
  const revenue = readProjectFile('src/views/TenantRevenueReports.vue')
  const team = readProjectFile('src/views/TenantTeamReports.vue')

  assert(reports.includes('统一筛选'))
  assert(reports.includes('数据质量仪表盘'))
  assert(reports.includes('fetchTenantDataQualityDashboard'))
  assert(revenue.includes('fetchTenantReportFilters'))
  assert(revenue.includes('fetchTenantFunnelStageDrillDown'))
  assert(revenue.includes('fetchTenantSalesTrendReport'))
  assert(revenue.includes('漏斗钻取'))
  assert(revenue.includes('销售趋势图表'))
  assert(team.includes('fetchTenantMemberPerformanceDetail'))
  assert(team.includes('成员业绩钻取'))
})
