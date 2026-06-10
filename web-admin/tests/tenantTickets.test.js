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

test('租户工单 API 覆盖创建流转、详情、处理记录和客户工单查询', () => {
  const source = readProjectFile('src/api/tenant.js')

  assert(source.includes("request.get(`/api/tenant/crm/customers/${customerId}/tickets`)"))
  assert(source.includes("request.get(`/api/tenant/crm/tickets/${ticketId}`)"))
  assert(source.includes("request.get(`/api/tenant/crm/tickets/${ticketId}/records`)"))
  assert(source.includes("request.post('/api/tenant/crm/tickets'"))
  assert(source.includes("request.patch(`/api/tenant/crm/tickets/${ticketId}/status`"))
  assert(source.includes('uploadTenantAttachment'))
  assert(source.includes('downloadTenantAttachment'))
  assert(!source.includes('tenantId: data.tenantId'))
})

test('客户详情页展示工单和未关闭工单摘要', () => {
  const source = readProjectFile('src/views/TenantCustomers.vue')

  assert(source.includes('customerDetail.tickets'))
  assert(source.includes('ticketCount'))
  assert(source.includes('openTicketCount'))
  assert(source.includes('工单'))
  assert(source.includes('loadObjectAttachments(\'ticket\''))
  assert(source.includes("key: 'ticket'"))
  assert(source.includes('submitObjectAttachmentUpload(objectType, objectId)'))
  assert(source.includes('downloadObjectAttachment(objectType, objectId, attachment)'))
  assert(source.includes('deleteObjectAttachment(objectType, objectId, attachment)'))
})

test('销售工作台展示工单 SLA 风险且不承诺外部沟通系统', () => {
  const source = readProjectFile('src/views/SalesWorkbench.vue')

  assert(source.includes('ticketRiskRows'))
  assert(source.includes('工单 SLA'))
  assert(!source.includes('邮件同步'))
  assert(!source.includes('电话外呼'))
  assert(!source.includes('企微'))
})
