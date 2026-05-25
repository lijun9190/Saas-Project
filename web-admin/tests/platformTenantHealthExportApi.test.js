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

test('平台租户健康度 API 提供摘要和导出方法', () => {
  const source = readProjectFile('src/api/platform.js')

  assert(source.includes('export function fetchPlatformTenantHealthSummary()'))
  assert(source.includes("request.get('/api/platform/tenant-health/summary')"))
  assert(source.includes('export function exportPlatformTenantHealthSummary()'))
  assert(source.includes("request.get('/api/platform/tenant-health/export')"))
})
