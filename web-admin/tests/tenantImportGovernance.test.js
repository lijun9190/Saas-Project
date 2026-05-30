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

test('租户导入治理 API 覆盖预览、模板、错误下载和批量清洗', () => {
  const source = readProjectFile('src/api/tenant.js')

  assert(source.includes('export function previewTenantCrmImport'))
  assert(source.includes("request.post('/api/tenant/crm/import/preview'"))
  assert(source.includes('export function fetchTenantImportMappingTemplates'))
  assert(source.includes('export function saveTenantImportMappingTemplate'))
  assert(source.includes('export function downloadTenantImportErrors'))
  assert(source.includes('export function batchCleanTenantCustomers'))
})

test('客户页提供导入预览、字段映射模板、错误下载和批量清洗入口', () => {
  const source = readProjectFile('src/views/TenantCustomers.vue')

  assert(source.includes('previewTenantCrmImport'))
  assert(source.includes('fetchTenantImportMappingTemplates'))
  assert(source.includes('saveTenantImportMappingTemplate'))
  assert(source.includes('downloadTenantImportErrors'))
  assert(source.includes('batchCleanTenantCustomers'))
  assert(source.includes('导入预览'))
  assert(source.includes('字段映射模板'))
  assert(source.includes('下载错误行'))
  assert(source.includes('批量清洗'))
})

test('销售工作台展示合同续约提醒和续约商机入口', () => {
  const source = readProjectFile('src/views/SalesWorkbench.vue')
  const api = readProjectFile('src/api/tenant.js')

  assert(api.includes('createTenantContractRenewalTasks'))
  assert(api.includes('createTenantRenewalOpportunity'))
  assert(source.includes('expiringContracts'))
  assert(source.includes('合同续约'))
  assert(source.includes('生成续约商机'))
})
