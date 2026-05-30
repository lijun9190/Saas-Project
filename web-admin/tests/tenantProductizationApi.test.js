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

test('租户产品化配置 API 覆盖标签、视图偏好、批量更新和回收站', () => {
  const source = readProjectFile('src/api/tenant.js')

  assert(source.includes('export function createTenantTag(data)'))
  assert(source.includes("request.post('/api/tenant/crm/tags'"))
  assert(source.includes('export function bindTenantObjectTags(data)'))
  assert(source.includes("request.post('/api/tenant/crm/tags/bind'"))
  assert(source.includes('export function fetchTenantObjectIdsByTag(tagId, objectType)'))
  assert(source.includes('export function saveTenantViewPreference(data)'))
  assert(source.includes("request.post('/api/tenant/crm/view-preferences'"))
  assert(source.includes('export function batchAssignTenantCustomers(data)'))
  assert(source.includes("request.post('/api/tenant/crm/customers/batch-assign'"))
  assert(source.includes('export function batchUpdateTenantLeadStatus(data)'))
  assert(source.includes("request.post('/api/tenant/crm/leads/batch-status'"))
  assert(source.includes('export function moveTenantObjectToRecycleBin(data)'))
  assert(source.includes('export function restoreTenantRecycleBinRecord(recordId)'))
})

test('可配置表格组件支持列配置和保存视图事件', () => {
  const source = readProjectFile('src/components/ConfigurableTable.vue')

  assert(source.includes('name: \'ConfigurableTable\''))
  assert(source.includes('activeColumnKeys'))
  assert(source.includes('visibleColumns'))
  assert(source.includes("this.$emit('column-change'"))
  assert(source.includes("this.$emit('save-view'"))
})
