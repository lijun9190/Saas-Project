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

test('租户视图偏好 API 支持列宽排序和团队共享', () => {
  const source = readProjectFile('src/api/tenant.js')

  assert(source.includes('sortConfig'))
  assert(source.includes('columnWidthConfig'))
  assert(source.includes('shared'))
  assert(source.includes("request.post('/api/tenant/crm/view-preferences'"))
  assert(source.includes("request.get('/api/tenant/crm/view-preferences'"))
})
