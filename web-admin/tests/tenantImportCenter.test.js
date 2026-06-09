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

test('租户导入中心 API 使用模板和新版 CSV 预检接口', () => {
  const source = readProjectFile('src/api/tenant.js')

  assert(source.includes('export function fetchTenantImportTemplates'))
  assert(source.includes("request.get('/api/tenant/crm/import/templates'"))
  assert(source.includes('export function previewTenantImportCsv'))
  assert(source.includes("request.post('/api/tenant/crm/import/preview-csv'"))
  assert(source.includes('fieldMapping: data.fieldMapping || {}'))
  assert(source.includes('export function downloadTenantImportErrorReport'))
  assert(source.includes("request.get(`/api/tenant/crm/import/jobs/${jobId}/error-report`)"))
  assert(source.includes('export function retryTenantImportJob'))
  assert(source.includes("request.post(`/api/tenant/crm/import/jobs/${jobId}/retry`, data)"))
})

test('租户导入中心路由和侧边栏入口已注册', () => {
  const routerSource = readProjectFile('src/router/index.js')
  const appSource = readProjectFile('src/App.vue')

  assert(routerSource.includes("path: '/tenant/crm/import-center'"))
  assert(routerSource.includes("component: view('TenantImportCenter')"))
  assert(appSource.includes("path: '/tenant/crm/import-center'"))
  assert(appSource.includes("label: '导入中心'"))
  assert(appSource.includes("permission: 'crm.customer.manage'"))
})

test('租户导入中心页面覆盖对象选择、模板下载、文件预检和错误脱敏', () => {
  const source = readProjectFile('src/views/TenantImportCenter.vue')

  assert(source.includes('fetchTenantImportTemplates'))
  assert(source.includes('previewTenantImportCsv'))
  assert(source.includes('downloadTenantImportErrorReport'))
  assert(source.includes('retryTenantImportJob'))
  assert(source.includes('canUseTenantButton'))
  assert(source.includes("canUseTenantButton('crm.data.import')"))
  assert(source.includes('downloadCurrentTemplate'))
  assert(source.includes('handleCsvFileChange'))
  assert(source.includes('submitPreview'))
  assert(source.includes('downloadErrorReport'))
  assert(source.includes('retryImportJob'))
  assert(source.includes('sanitizeFileName'))
  assert(source.includes('sanitizeErrorMessage'))
  assert(source.includes('storageKey'))
  assert(source.includes('rowErrors'))
  assert(source.includes('headerErrors'))
  assert(source.includes('recognizedFields'))
  assert(source.includes('totalRows'))
  assert(source.includes('validRows'))
  assert(source.includes('errorRows'))
  assert(source.includes('skippedRows'))
  assert(source.includes('导入中心'))
  assert(source.includes('下载模板'))
  assert(source.includes('开始预检'))
  assert(source.includes('下载错误报告'))
  assert(source.includes('重新上传修正文件'))
})

test('租户导入中心移动端布局避免文件名和操作按钮遮挡', () => {
  const source = readProjectFile('src/views/TenantImportCenter.vue')

  assert(source.includes('@media (max-width: 720px)'))
  assert(source.includes('.import-center__actions'))
  assert(source.includes('flex-wrap: wrap'))
  assert(source.includes('word-break: break-all'))
  assert(source.includes('min-width: 0'))
})

test('导入中心使用后端返回任务上下文而不是手填 jobId', () => {
  const source = readProjectFile('src/views/TenantImportCenter.vue')

  assert(source.includes('previewResult.jobId'))
  assert(source.includes('downloadErrorReport(previewResult.jobId)'))
  assert(source.includes('retryImportJob(previewResult.jobId)'))
  assert(!source.includes('v-model="jobId"'))
  assert(!source.includes('v-model.trim="jobId"'))
  assert(!source.includes('placeholder="jobId"'))
})
