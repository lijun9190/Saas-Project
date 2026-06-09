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

function methodBody(source, methodName) {
  const start = source.indexOf(`${methodName}(`)
  assert(start >= 0, `${methodName} not found`)
  const functionOpen = source.indexOf(') {', start)
  assert(functionOpen >= 0, `${methodName} signature not found`)
  const bodyStart = functionOpen + 2
  assert(bodyStart >= 0, `${methodName} body not found`)
  let depth = 0
  for (let index = bodyStart; index < source.length; index++) {
    if (source[index] === '{') {
      depth++
    } else if (source[index] === '}') {
      depth--
      if (depth === 0) {
        return source.slice(start, index + 1)
      }
    }
  }
  return source.slice(start)
}

test('报表导出 API 只提交筛选字段和字段偏好', () => {
  const api = readProjectFile('src/api/tenant.js')
  const exportBody = methodBody(api, 'exportTenantReport')

  assert(api.includes('fetchTenantReportExportTasks'))
  assert(api.includes("'/api/tenant/crm/reports/exports'"))
  assert(api.includes("`/api/tenant/crm/reports/${pathSegment(reportType)}/export`"))
  assert(exportBody.includes('filters: data.filters || {}'))
  assert(exportBody.includes('fields: data.fields || []'))
  assert(exportBody.includes('metricDefinitions: data.metricDefinitions || []'))
  assert(!exportBody.includes('detailRows'))
  assert(!exportBody.includes('storageKey'))
  assert(!exportBody.includes('token'))
})

test('报表中心页面提供导出动作、错误提示和最近导出记录', () => {
  const source = readProjectFile('src/views/TenantReportCenter.vue')
  const exportBody = methodBody(source, 'exportReportCenter')

  assert(source.includes('exportTenantReport'))
  assert(source.includes('fetchTenantReportExportTasks'))
  assert(source.includes('@click="exportReportCenter"'))
  assert(source.includes('exporting'))
  assert(source.includes('exportErrorMessage'))
  assert(source.includes('exportTasks'))
  assert(source.includes('最近导出'))
  assert(source.includes('downloadExportContent'))
  assert(exportBody.includes('filters: { ...this.filters }'))
  assert(exportBody.includes('fields: this.exportFields'))
  assert(exportBody.includes('metricDefinitions: this.metricDefinitions'))
  assert(!exportBody.includes('detailRows'))
  assert(!exportBody.includes('storageKey'))
  assert(!exportBody.includes('token'))
})
