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

test('平台留存 API 提供摘要、单租户钻取和导出方法', () => {
  const source = readProjectFile('src/api/platform.js')

  assert(source.includes('export function fetchPlatformRetentionSummary()'))
  assert(source.includes("request.get('/api/platform/retention/summary')"))
  assert(source.includes('export function fetchPlatformTenantRetentionDetail(tenantId)'))
  assert(source.includes('request.get(`/api/platform/retention/tenants/${tenantId}`)'))
  assert(source.includes('export function exportPlatformRetentionSummary()'))
  assert(source.includes("request.get('/api/platform/retention/export')"))
})
