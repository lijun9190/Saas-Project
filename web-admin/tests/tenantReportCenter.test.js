const assert = require('assert')
const fs = require('fs')
const path = require('path')

function readProjectFile(relativePath) {
  return fs.readFileSync(path.resolve(__dirname, '..', relativePath), 'utf8')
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

test('报表中心 API 使用后端统一查询入口且不提交租户编号', () => {
  const api = readProjectFile('src/api/tenant.js')

  assert(api.includes('fetchTenantReportCenter'))
  assert(api.includes("`/api/tenant/crm/reports/center/${pathSegment(reportType)}`"))
  assert(api.includes('fetchTenantReportDrillDetail'))
  assert(api.includes("`/api/tenant/crm/reports/center/${pathSegment(reportType)}/drill`"))
  assert(api.includes('downloadTenantReportExportTask'))
  assert(api.includes("`/api/tenant/crm/reports/exports/${pathSegment(taskId)}/download`"))
  assert(api.includes('params: {'))
  assert(!api.includes('tenantId: params.tenantId'))
})

test('报表中心页面注册租户路由和侧边栏入口', () => {
  const router = readProjectFile('src/router/index.js')
  const app = readProjectFile('src/App.vue')

  assert(router.includes("path: '/tenant/crm/report-center'"))
  assert(router.includes("component: view('TenantReportCenter')"))
  assert(router.includes("space: 'tenant'"))
  assert(app.includes("path: '/tenant/crm/report-center'"))
  assert(app.includes("label: '报表中心'"))
})

test('报表中心页面覆盖筛选、核心指标、状态和移动端布局', () => {
  const source = readProjectFile('src/views/TenantReportCenter.vue')

  assert(source.includes('fetchTenantReportCenter'))
  assert(source.includes('reportTypes'))
  assert(source.includes('metricCards'))
  assert(source.includes('trendRows'))
  assert(source.includes('distributionRows'))
  assert(source.includes('detailRows'))
  assert(source.includes('filter-panel'))
  assert(source.includes('report-center-grid'))
  assert(source.includes('empty-text="暂无报表明细"'))
  assert(source.includes('errorMessage'))
  assert(source.includes('v-loading="loading"'))
  assert(source.includes('@media (max-width: 900px)'))
})

test('报表中心页面支持指标、分布和明细钻取动作', () => {
  const source = readProjectFile('src/views/TenantReportCenter.vue')

  assert(source.includes('drillContext'))
  assert(source.includes('openMetricDrill(metric)'))
  assert(source.includes('openDistributionDrill(row)'))
  assert(source.includes('openDetailRow(row)'))
  assert(source.includes('loadDrillDetail(context)'))
  assert(source.includes('fetchTenantReportDrillDetail(this.activeReportType'))
  assert(source.includes('@click="openMetricDrill(metric)"'))
  assert(source.includes('@click="openDistributionDrill(row)"'))
  assert(source.includes('@click="openDetailRow(row)"'))
  assert(source.includes('row.path'))
  assert(source.includes('objectType: row.objectType'))
  assert(source.includes('objectId: row.objectId'))
  assert(source.includes('detailType: row.detailType'))
  assert(source.includes('drillReason'))
  assert(source.includes('metricCode: context.metricCode'))
  assert(source.includes('dimensionKey: context.dimensionKey'))
  assert(source.includes('dimensionValue: context.dimensionValue'))
  assert(source.includes('filterConfig'))
  assert(source.includes('amountPermissionCode'))
  assert(source.includes('amountVisible'))
  assert(source.includes('amountMasked'))
  assert(source.includes('crm.metrics.amount.view'))
})

test('报表中心负责人和部门筛选使用选择器组件', () => {
  const source = readProjectFile('src/views/TenantReportCenter.vue')

  assert(source.includes('TenantMemberSelect'))
  assert(source.includes('TenantDepartmentSelect'))
  assert(source.includes('<tenant-member-select v-model="filters.ownerUserId"'))
  assert(source.includes('<tenant-department-select v-model="filters.departmentId"'))
  assert(!source.includes('placeholder="用户ID"'))
  assert(!source.includes('placeholder="部门ID"'))
})

test('报表中心导出任务支持状态、过期时间、失败原因和站内下载', () => {
  const source = readProjectFile('src/views/TenantReportCenter.vue')

  assert(source.includes('downloadTenantReportExportTask'))
  assert(source.includes('downloadReportExportTask(task)'))
  assert(source.includes('exportTaskExpireText(task)'))
  assert(source.includes('task.errorMessage'))
  assert(source.includes('task.expiresAt'))
  assert(source.includes('task.downloadStatus'))
  assert(source.includes('task.taskId'))
  assert(source.includes('@click="downloadReportExportTask(task)"'))
  assert(source.includes('downloadExportContent(downloaded)'))
  assert(source.includes('result.taskId'))
})

test('报表中心支持销售过程指标、钻取和导出字段', () => {
  const source = readProjectFile('src/views/TenantReportCenter.vue')

  assert(source.includes("value: 'sales_process'"))
  assert(source.includes('销售过程'))
  assert(source.includes('stage_stay_duration'))
  assert(source.includes('activity_completion_rate'))
  assert(source.includes('lead_response_duration'))
  assert(source.includes('quote_approval_rate'))
  assert(source.includes('renewal_progress_rate'))
  assert(source.includes('stayDays'))
  assert(source.includes('avgStayDays'))
  assert(source.includes('responseMinutes'))
  assert(source.includes('avgResponseMinutes'))
  assert(source.includes('confirmedCount'))
  assert(source.includes('progressedCount'))
  assert(source.includes('formatMetricValue(metric)'))
})
