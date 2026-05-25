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

function loadTenantApi(request) {
  const sourcePath = path.resolve(__dirname, '../src/api/tenant.js')
  const source = fs.readFileSync(sourcePath, 'utf8')
    .replace(/import request from '.\/request'\r?\n\r?\n/, '')
    .replace(/export function /g, 'function ')

  const exportedNames = Array.from(source.matchAll(/function\s+([A-Za-z0-9_]+)\s*\(/g)).map(match => match[1])
  const factory = new Function('request', `${source}\nreturn { ${exportedNames.join(', ')} }`)
  return factory(request)
}

test('租户老板看板 API 封装只访问专业版统计端点', () => {
  const calls = []
  const api = loadTenantApi({
    get(url, options) {
      calls.push({ method: 'get', url, options })
      return Promise.resolve({ data: { data: {} } })
    },
    post() {},
    patch() {},
    delete() {}
  })

  api.fetchTenantBossDashboardSummary()
  api.fetchTenantBossDashboardMemberRanking()
  api.fetchTenantBossDashboardConversionStats()
  api.fetchTenantBossDashboardLossReasonStats()

  assert.deepStrictEqual(calls, [
    { method: 'get', url: '/api/tenant/crm/boss-dashboard/summary', options: undefined },
    { method: 'get', url: '/api/tenant/crm/boss-dashboard/member-ranking', options: undefined },
    { method: 'get', url: '/api/tenant/crm/boss-dashboard/conversion-stats', options: undefined },
    { method: 'get', url: '/api/tenant/crm/boss-dashboard/loss-reasons', options: undefined }
  ])
})

test('销售工作台 API 支持为长期未跟进客户生成跟进任务', () => {
  const calls = []
  const api = loadTenantApi({
    get() {},
    post(url, data) {
      calls.push({ method: 'post', url, data })
      return Promise.resolve({ data: { data: {} } })
    },
    patch() {},
    delete() {}
  })

  assert.strictEqual(typeof api.createStaleCustomerFollowTasks, 'function')
  api.createStaleCustomerFollowTasks()

  assert.deepStrictEqual(calls, [
    { method: 'post', url: '/api/tenant/crm/sales-workbench/stale-customers/follow-tasks', data: {} }
  ])
})

test('销售工作台 API 支持读取和保存 CRM 规则设置', () => {
  const calls = []
  const api = loadTenantApi({
    get(url, options) {
      calls.push({ method: 'get', url, options })
      return Promise.resolve({ data: { data: {} } })
    },
    post() {},
    patch(url, data) {
      calls.push({ method: 'patch', url, data })
      return Promise.resolve({ data: { data: {} } })
    },
    delete() {}
  })

  assert.strictEqual(typeof api.fetchTenantCrmSettings, 'function')
  assert.strictEqual(typeof api.updateTenantCrmSettings, 'function')
  api.fetchTenantCrmSettings()
  api.updateTenantCrmSettings({
    staleCustomerDays: 45,
    monthlySalesGoalCent: 1000000,
    dueSoonTaskHours: 36,
    opportunityCloseReminderDays: 10,
    customerPriorityScoreWeight: 60,
    customerUnfollowedScoreWeight: 25,
    customerOpportunityScoreWeight: 15
  })

  assert.deepStrictEqual(calls, [
    { method: 'get', url: '/api/tenant/crm/settings', options: undefined },
    {
      method: 'patch',
      url: '/api/tenant/crm/settings',
      data: {
        staleCustomerDays: 45,
        monthlySalesGoalCent: 1000000,
        dueSoonTaskHours: 36,
        opportunityCloseReminderDays: 10,
        customerPriorityScoreWeight: 60,
        customerUnfollowedScoreWeight: 25,
        customerOpportunityScoreWeight: 15
      }
    }
  ])
})

test('销售工作台 API 支持读取和保存成员销售目标', () => {
  const calls = []
  const api = loadTenantApi({
    get(url, options) {
      calls.push({ method: 'get', url, options })
      return Promise.resolve({ data: { data: [] } })
    },
    post() {},
    patch(url, data) {
      calls.push({ method: 'patch', url, data })
      return Promise.resolve({ data: { data: [] } })
    },
    delete() {}
  })

  assert.strictEqual(typeof api.fetchTenantMemberSalesTargets, 'function')
  assert.strictEqual(typeof api.updateTenantMemberSalesTargets, 'function')
  api.fetchTenantMemberSalesTargets({ targetMonth: '2026-05' })
  api.updateTenantMemberSalesTargets({
    targetMonth: '2026-05',
    targets: [{ ownerUserId: 11, targetAmountCent: 900000 }]
  })

  assert.deepStrictEqual(calls, [
    {
      method: 'get',
      url: '/api/tenant/crm/member-sales-targets',
      options: { params: { targetMonth: '2026-05' } }
    },
    {
      method: 'patch',
      url: '/api/tenant/crm/member-sales-targets',
      data: {
        targetMonth: '2026-05',
        targets: [{ ownerUserId: 11, targetAmountCent: 900000 }]
      }
    }
  ])
})

test('报表中心展示老板看板并为非专业版保留升级引导', () => {
  const source = readProjectFile('src/views/TenantTeamReports.vue')

  assert(source.includes('老板看板'))
  assert(source.includes('bossDashboard'))
  assert(source.includes('loadProfessionalReports'))
  assert(source.includes('fetchTenantBossDashboardSummary'))
  assert(source.includes('fetchTenantBossDashboardMemberRanking'))
  assert(source.includes('fetchTenantBossDashboardLossReasonStats'))
  assert(source.includes('summary.professionalAnalytics'))
  assert(source.includes('professionalLimited = true'))
  assert(source.includes('loadProfessionalReports()'))
  assert(source.includes('memberRanking'))
  assert(source.includes('lossReasonStats'))
})

test('销售工作台展示长期未跟进客户提醒入口', () => {
  const source = readProjectFile('src/views/SalesWorkbench.vue')

  assert(source.includes('长期未跟进客户'))
  assert(source.includes('summary.staleCustomerCount'))
  assert(source.includes('summary.staleCustomers'))
  assert(source.includes('openStaleCustomer(row)'))
  assert(source.includes('createStaleCustomerFollowTasks'))
  assert(source.includes('createStaleCustomerTasks'))
  assert(source.includes('生成跟进任务'))
  assert(source.includes('staleCustomerTaskCreating'))
  assert(source.includes("path: '/tenant/crm/customers'"))
  assert(source.includes('activityStatusName'))
  assert(source.includes('unfollowedDays'))
  assert(source.includes('summary.staleCustomerThresholdDays'))
  assert(source.includes('saveCrmSettings'))
  assert(source.includes('crmSettingsForm.staleCustomerDays'))
  assert(source.includes('crmSettingsForm.dueSoonTaskHours'))
  assert(source.includes('crmSettingsForm.opportunityCloseReminderDays'))
  assert(source.includes('crmSettingsForm.customerPriorityScoreWeight'))
  assert(source.includes('crmSettingsForm.customerUnfollowedScoreWeight'))
  assert(source.includes('crmSettingsForm.customerOpportunityScoreWeight'))
})

test('销售工作台今日跟进整行展示，长期未跟进和商机推进左右布局', () => {
  const source = readProjectFile('src/views/SalesWorkbench.vue')

  assert(source.includes('class="workbench-card action-card"'))
  assert(source.includes('class="compact-follow-list"'))
  assert(source.includes('class="follow-status-dot"'))
  assert(source.includes('class="follow-state-cell"'))
  assert(source.includes('.compact-follow-item + .compact-follow-item'))
  assert(source.includes('grid-template-columns: 8px minmax(0, 1fr) 180px 132px;'))
  assert(source.includes('.follow-state-cell {'))
  assert(source.indexOf('class="follow-state-cell"') < source.indexOf('{{ followTaskStatusText(task) }}'))
  assert(!source.includes('grid-template-columns: repeat(auto-fit, minmax(300px, 1fr));'))
  assert(source.includes('visibleFollowTasks'))
  assert(source.includes('visibleStaleCustomers'))
  assert(source.includes('openCustomersPage'))
  assert(source.includes('openOpportunitiesPage'))
  assert(!source.includes('<el-table :data="summary.staleCustomers || []"'))
  assert(!source.includes('class="workbench-card stale-customer-card"'))
})

test('应用侧边栏覆盖长页面滚动背景', () => {
  const source = readProjectFile('src/styles/app.css')

  assert(source.includes('.app-shell::before {'))
  assert(source.includes('position: fixed;'))
  assert(source.includes('width: 220px;'))
  assert(source.includes('bottom: 0;'))
  assert(source.includes('z-index: 0;'))
  assert(source.includes('.sidebar {'))
  assert(source.includes('position: fixed;'))
  assert(source.includes('top: 0;'))
  assert(source.includes('left: 0;'))
  assert(source.includes('bottom: 0;'))
  assert(source.includes('height: 100vh;'))
  assert(source.includes('.sidebar .el-menu {'))
  assert(source.includes('overflow-y: auto;'))
  assert(source.includes('margin-left: 220px;'))
  assert(source.includes('min-height: 100vh;'))
})

test('报表中心承接最近七天销售趋势摘要', () => {
  const source = readProjectFile('src/views/TenantRevenueReports.vue')

  assert(source.includes('最近 7 天销售趋势'))
  assert(source.includes('summary.salesTrend'))
  assert(source.includes('newLeadCount'))
  assert(source.includes('completedFollowCount'))
  assert(source.includes('newCustomerCount'))
  assert(source.includes('暂无趋势数据'))
})

test('报表中心承接销售漏斗和商机预计收入摘要', () => {
  const source = readProjectFile('src/views/TenantRevenueReports.vue')

  assert(source.includes('销售漏斗'))
  assert(source.includes('summary.stageStats'))
  assert(source.includes('预计收入摘要'))
  assert(source.includes('summary.expectedRevenue'))
  assert(source.includes('monthExpectedAmountCent'))
  assert(source.includes('weightedExpectedAmountCent'))
  assert(source.includes('overdueExpectedAmountCent'))
  assert(source.includes('overdueExpectedCount'))
  assert(source.includes('预计收入趋势'))
  assert(source.includes('summary.expectedRevenueTrend'))
  assert(source.includes('amountCent'))
})

test('报表中心展示销售目标达成，销售工作台保留 CRM 风险摘要', () => {
  const reportSource = readProjectFile('src/views/TenantRevenueReports.vue')
  const workbenchSource = readProjectFile('src/views/SalesWorkbench.vue')

  assert(reportSource.includes('目标达成'))
  assert(reportSource.includes('summary.salesGoal'))
  assert(reportSource.includes('summary.targetWarningSummary'))
  assert(reportSource.includes('monthlyGoalAmountCent'))
  assert(reportSource.includes('attainmentRate'))
  assert(reportSource.includes('gapAmountCent'))
  assert(reportSource.includes('goalStatusText'))
  assert(workbenchSource.includes('CRM 风险摘要'))
  assert(workbenchSource.includes('summary.crmRiskSummary'))
  assert(workbenchSource.includes('noContactCustomerCount'))
  assert(workbenchSource.includes('overdueExpectedOpportunityCount'))
  assert(workbenchSource.includes('riskLevelText'))
  assert(workbenchSource.includes('openReportsPage'))
})

test('销售工作台展示重点客户摘要', () => {
  const source = readProjectFile('src/views/SalesWorkbench.vue')

  assert(source.includes('客户提醒'))
  assert(source.includes('summary.priorityCustomerSummary'))
  assert(source.includes('vipCount'))
  assert(source.includes('priorityCount'))
  assert(source.includes('openPriorityCustomersPage'))
})

test('重点客户独立页提供重点客户视图和自动化执行记录入口', () => {
  const source = readProjectFile('src/views/TenantPriorityCustomers.vue')
  const apiSource = readProjectFile('src/api/tenant.js')
  const routerSource = readProjectFile('src/router/index.js')
  const appSource = readProjectFile('src/App.vue')

  assert(source.includes('重点客户视图'))
  assert(source.includes('priorityCustomers'))
  assert(source.includes('客户评分'))
  assert(source.includes('customerScoreLevel'))
  assert(source.includes('生成重点客户跟进'))
  assert(source.includes('createPriorityCustomerFollowTasks'))
  assert(source.includes('自动化执行记录'))
  assert(source.includes('automationExecutionLogs'))
  assert(apiSource.includes('fetchTenantPriorityCustomers'))
  assert(apiSource.includes('/api/tenant/crm/priority-customers'))
  assert(apiSource.includes('createPriorityCustomerFollowTasks'))
  assert(apiSource.includes('/api/tenant/crm/priority-customers/follow-tasks'))
  assert(apiSource.includes('fetchTenantAutomationExecutionLogs'))
  assert(apiSource.includes('/api/tenant/crm/automation-execution-logs'))
  assert(routerSource.includes('/tenant/crm/priority-customers'))
  assert(appSource.includes('重点客户'))
})

test('老板看板成员排行展示最近七天成员贡献字段', () => {
  const source = readProjectFile('src/views/TenantTeamReports.vue')

  assert(source.includes('7天线索'))
  assert(source.includes('7天跟进'))
  assert(source.includes('7天客户'))
  assert(source.includes('sevenDayLeadCount'))
  assert(source.includes('sevenDayFollowCount'))
  assert(source.includes('sevenDayCustomerCount'))
})

test('报表中心拆分为入口页并提供返回工作台', () => {
  const reportSource = readProjectFile('src/views/TenantReports.vue')
  const revenueSource = readProjectFile('src/views/TenantRevenueReports.vue')
  const teamSource = readProjectFile('src/views/TenantTeamReports.vue')
  const routerSource = readProjectFile('src/router/index.js')

  assert(reportSource.includes('openSalesWorkbench'))
  assert(reportSource.includes("path: '/tenant/crm/sales-workbench'"))
  assert(reportSource.includes("path: '/tenant/crm/reports/revenue'"))
  assert(reportSource.includes("path: '/tenant/crm/reports/team'"))
  assert(revenueSource.includes('openReportsHome'))
  assert(teamSource.includes('openReportsHome'))
  assert(routerSource.includes('/tenant/crm/reports/revenue'))
  assert(routerSource.includes('/tenant/crm/reports/team'))
  assert(!reportSource.includes('<strong>成员排行</strong>'))
  assert(!reportSource.includes('<strong>输单原因</strong>'))
  assert(!reportSource.includes('<strong>最近 7 天销售趋势</strong>'))
})

test('销售工作台不再直接承载经营报表大区块', () => {
  const source = readProjectFile('src/views/SalesWorkbench.vue')

  assert(source.includes('openReportsPage'))
  assert(source.includes("path: '/tenant/crm/reports'"))
  assert(!source.includes('<strong>销售漏斗</strong>'))
  assert(!source.includes('<strong>老板看板</strong>'))
  assert(!source.includes('<strong>最近 7 天销售趋势</strong>'))
  assert(!source.includes('<strong>成员目标拆解</strong>'))
})

test('销售工作台不再直接承载完整重点客户页', () => {
  const source = readProjectFile('src/views/SalesWorkbench.vue')

  assert(source.includes('openPriorityCustomersPage'))
  assert(source.includes("path: '/tenant/crm/priority-customers'"))
  assert(source.includes('客户提醒'))
  assert(!source.includes('<strong>重点客户视图</strong>'))
  assert(!source.includes('<strong>自动化执行记录</strong>'))
})
