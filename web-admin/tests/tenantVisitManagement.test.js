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

test('租户 API 提供集团汇总、关系导入和拜访签到能力', () => {
  const apiSource = readProjectFile('src/api/tenant.js')

  assert(apiSource.includes('fetchTenantCustomerGroupSummary'))
  assert(apiSource.includes('previewTenantCustomerRelationshipImport'))
  assert(apiSource.includes('importTenantCustomerRelationships'))
  assert(apiSource.includes('downloadTenantCustomerRelationshipImportErrors'))
  assert(apiSource.includes('createTenantVisitPlan'))
  assert(apiSource.includes('fetchTenantTodayVisitPlans'))
  assert(apiSource.includes('createTenantVisitCheckin'))
  assert(apiSource.includes('uploadTenantAttachment'))
  assert(apiSource.includes('/group-summary'))
  assert(apiSource.includes('/relationship-import/preview'))
  assert(apiSource.includes('/visit-plans/today'))
  assert(apiSource.includes('/visit-checkins'))
})

test('客户页和销售工作台展示集团汇总与移动拜访入口', () => {
  const customers = readProjectFile('src/views/TenantCustomers.vue')
  const workbench = readProjectFile('src/views/SalesWorkbench.vue')

  assert(customers.includes('集团客户汇总'))
  assert(customers.includes('relationshipImportForm'))
  assert(customers.includes('createVisitPlanForm'))
  assert(customers.includes('visitCheckinForm'))
  assert(customers.includes('loadObjectAttachments(\'contract\''))
  assert(customers.includes('loadObjectAttachments(\'visit_checkin\''))
  assert(customers.includes('loadObjectAttachments(\'visit_result\''))
  assert(customers.includes('objectAttachmentState'))
  assert(customers.includes('attachment-row-name'))
  assert(workbench.includes('今日拜访'))
  assert(workbench.includes('todayVisitPlans'))
  assert(workbench.includes('submitVisitCheckin'))
})
