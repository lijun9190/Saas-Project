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

test('客户交接 API 覆盖预览创建确认退回且不提交租户编号', () => {
  const api = readProjectFile('src/api/tenant.js')
  const controller = readBackendFile('backend/saas-admin-api/src/main/java/com/aicode/saas/api/TenantConsoleController.java')

  assert(api.includes('previewTenantCustomerHandoff'))
  assert(api.includes('createTenantCustomerHandoff'))
  assert(api.includes('confirmTenantCustomerHandoff'))
  assert(api.includes('rejectTenantCustomerHandoff'))
  assert(api.includes("request.get('/api/tenant/crm/customer-handoffs/preview'"))
  assert(api.includes("request.post('/api/tenant/crm/customer-handoffs'"))
  assert(api.includes("request.patch(`/api/tenant/crm/customer-handoffs/${handoffId}/confirm`"))
  assert(api.includes("request.patch(`/api/tenant/crm/customer-handoffs/${handoffId}/reject`"))
  assert(!api.includes('tenantId: data.tenantId'))
  assert(controller.includes('@GetMapping("/crm/customer-handoffs/preview")'))
  assert(controller.includes('@PostMapping("/crm/customer-handoffs")'))
  assert(controller.includes('@PatchMapping("/crm/customer-handoffs/{handoffId}/confirm")'))
  assert(controller.includes('@PatchMapping("/crm/customer-handoffs/{handoffId}/reject")'))
})

test('交接批次脚本持久化状态备注和复核人', () => {
  const schema = readBackendFile('backend/saas-admin-api/src/main/resources/db/schema.sql')
  const patch = readBackendFile('backend/saas-admin-api/src/main/resources/db/crm_handover_review_schema_patch.sql')

  assert(schema.includes("status VARCHAR(32) NOT NULL DEFAULT 'pending' COMMENT '交接状态：pending待确认，confirmed已确认，rejected已退回'"))
  assert(schema.includes("review_remark VARCHAR(500) NULL COMMENT '确认或退回备注'"))
  assert(schema.includes("reviewed_by_user_id BIGINT NULL COMMENT '复核人用户ID'"))
  assert(schema.includes("reviewed_at DATETIME NULL COMMENT '复核时间'"))
  assert(patch.includes('CALL add_column_if_missing'))
  assert(patch.includes('status'))
  assert(patch.includes('review_remark'))
})

test('客户成功工作台提供交接清单预览创建确认和退回入口', () => {
  const source = readProjectFile('src/views/TenantCustomerSuccess.vue')

  assert(source.includes('客户交接清单'))
  assert(source.includes('handoffForm'))
  assert(source.includes('handoffPreview'))
  assert(source.includes('loadHandoffPreview'))
  assert(source.includes('submitCustomerHandoff'))
  assert(source.includes('confirmCustomerHandoff'))
  assert(source.includes('rejectCustomerHandoff'))
  assert(source.includes('退回备注'))
  assert(source.includes('确认交接'))
})

test('客户成功负责人筛选和交接使用成员选择器', () => {
  const source = readProjectFile('src/views/TenantCustomerSuccess.vue')

  assert(source.includes('TenantMemberSelect'))
  assert(source.includes('<tenant-member-select v-model="filters.ownerUserId"'))
  assert(source.includes('<tenant-member-select v-model="handoffForm.fromOwnerUserId"'))
  assert(source.includes('<tenant-member-select v-model="handoffForm.toOwnerUserId"'))
  assert(source.includes('scope="assignable"'))
  assert(!source.includes('placeholder="用户ID"'))
})
