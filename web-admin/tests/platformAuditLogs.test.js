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

test('平台审计日志页支持结构化筛选和风险字段展示', () => {
  const source = readProjectFile('src/views/PlatformAuditLogs.vue')
  const apiSource = readProjectFile('src/api/platform.js')

  assert(source.includes('filters'))
  assert(source.includes('objectType'))
  assert(source.includes('objectId'))
  assert(source.includes('actorUserId'))
  assert(source.includes('createdRange'))
  assert(source.includes('riskLevel'))
  assert(source.includes('buildParams'))
  assert(apiSource.includes('fetchPlatformAuditLogs(params = {})'))
  assert(apiSource.includes("request.get('/api/platform/audit-logs', { params })"))
})
