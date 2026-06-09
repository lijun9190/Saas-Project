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

test('租户附件 API 覆盖客户合同工单和拜访资料上传下载删除', () => {
  const source = readProjectFile('src/api/tenant.js')
  const uploadBlock = source.slice(
    source.indexOf('export function uploadTenantAttachment'),
    source.indexOf('export function downloadTenantAttachment')
  )

  assert(source.includes('fetchTenantAttachments'))
  assert(source.includes('uploadTenantAttachment'))
  assert(source.includes('downloadTenantAttachment'))
  assert(source.includes('deleteTenantAttachment'))
  assert(source.includes('pathSegment(objectType)'))
  assert(source.includes('`/api/tenant/crm/${pathSegment(objectType)}/${pathSegment(objectId)}/attachments`'))
  assert(source.includes('`/api/tenant/crm/${pathSegment(objectType)}/${pathSegment(objectId)}/attachments/${pathSegment(attachmentId)}/download`'))
  assert(source.includes('const formData = new FormData()'))
  assert(source.includes("formData.append('file', data.file)"))
  assert(source.includes('responseType: \'blob\''))
  assert(!source.includes('storageKey: data.storageKey'))
  assert(!uploadBlock.includes('content: data.content'))
  assert(!uploadBlock.includes('fileName: data.fileName'))
  assert(!uploadBlock.includes('contentType: data.contentType'))
  assert(!source.includes('rootPath'))
})

test('客户详情 360 展示附件摘要但不展示本地路径', () => {
  const source = readProjectFile('src/views/TenantCustomers.vue')

  assert(source.includes('customerDetail.attachments'))
  assert(source.includes('attachmentCount'))
  assert(source.includes('资料'))
  assert(source.includes('ref="attachmentFileInput"'))
  assert(source.includes('type="file"'))
  assert(source.includes('triggerObjectAttachmentPicker(\'customer\''))
  assert(source.includes('handleObjectAttachmentFileChange'))
  assert(source.includes('downloadAttachmentBlob'))
  assert(source.includes('loadCustomerAttachmentLanes(true)'))
  assert(source.includes("this.extractErrorMessage(error, '客户详情加载失败')"))
  assert(source.includes('loadObjectAttachments(\'customer\''))
  assert(source.includes('downloadObjectAttachment(objectType, objectId, attachment)'))
  assert(source.includes('deleteObjectAttachment(objectType, objectId, attachment)'))
  assert(source.includes("key: 'customer'"))
  assert(source.includes('暂无附件'))
  assert(!source.includes('placeholder="MIME 类型，如 application/pdf"'))
  assert(!source.includes('placeholder="测试文件内容"'))
  assert(!source.includes('readAttachmentFileContent(file)'))
  assert(!source.includes('data.bytes'))
  assert(!source.includes('storageKey'))
  assert(!source.includes('data/uploads'))
})

test('客户详情使用无遮罩右侧抽屉避免列表页压暗', () => {
  const source = readProjectFile('src/views/tenant-customers/CustomerDetailDrawer.vue')

  assert(source.includes('<el-drawer'))
  assert(source.includes('title="客户详情"'))
  assert(source.includes('custom-class="customer-detail-drawer"'))
  assert(source.includes(':modal="false"'))
  assert(source.includes('size="min(760px, 92vw)"'))
  assert(!source.includes('<el-dialog title="客户详情"'))
})
