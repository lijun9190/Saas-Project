const assert = require('assert')
const fs = require('fs')
const path = require('path')

function readProjectFile(relativePath) {
  return fs.readFileSync(path.resolve(__dirname, '..', relativePath), 'utf8')
}

function readBackendFile(relativePath) {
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

test('客户成功工作台 API 接入后端聚合入口且不提交租户编号', () => {
  const api = readProjectFile('src/api/tenant.js')
  const controller = readBackendFile('backend/saas-admin-api/src/main/java/com/aicode/saas/api/TenantConsoleController.java')

  assert(api.includes('fetchTenantCustomerSuccessWorkbench'))
  assert(api.includes("request.get('/api/tenant/crm/customer-success/workbench'"))
  assert(!api.includes('tenantId: params.tenantId'))
  assert(controller.includes('TenantCustomerSuccessWorkbenchService'))
  assert(controller.includes('@GetMapping("/crm/customer-success/workbench")'))
  assert(controller.includes('tenantCustomerSuccessWorkbenchService.workbench'))
})

test('客户成功工作台页面展示风险续约工单待办和最近活动', () => {
  const source = readProjectFile('src/views/TenantCustomerSuccess.vue')

  assert(source.includes('fetchTenantCustomerSuccessWorkbench'))
  assert(source.includes('highRiskCustomers'))
  assert(source.includes('expiringContracts'))
  assert(source.includes('renewalOpportunitySuggestions'))
  assert(source.includes('openTickets'))
  assert(source.includes('overdueFollowTasks'))
  assert(source.includes('recentVisits'))
  assert(source.includes('客户成功工作台'))
  assert(source.includes('高风险客户'))
  assert(source.includes('续约建议'))
  assert(source.includes('未处理工单'))
  assert(source.includes('逾期待办'))
  assert(source.includes('最近拜访'))
})

test('客户成功工作台支持负责人风险等级和到期窗口筛选', () => {
  const source = readProjectFile('src/views/TenantCustomerSuccess.vue')

  assert(source.includes('ownerUserId'))
  assert(source.includes('riskLevel'))
  assert(source.includes('expireWindowDays'))
  assert(source.includes('successStage'))
  assert(source.includes('ticketStatus'))
  assert(source.includes('queueCode'))
  assert(source.includes('buildWorkbenchParams'))
  assert(source.includes('empty-text="暂无高风险客户"'))
  assert(source.includes('empty-text="暂无续约建议"'))
})

test('客户成功工作台展示 SLA、升级、复开和续约 playbook 批量处理入口', () => {
  const source = readProjectFile('src/views/TenantCustomerSuccess.vue')

  assert(source.includes('selection-change="handleTicketSelectionChange"'))
  assert(source.includes('batchMarkRiskProcessing'))
  assert(source.includes('batchCreateRenewalPlaybookTasks'))
  assert(source.includes('slaBreached'))
  assert(source.includes('escalationLevel'))
  assert(source.includes('reopenCount'))
  assert(source.includes('queueCode'))
  assert(source.includes('firstResponseDueAt'))
  assert(source.includes('filterTicketsForOperations'))
})
