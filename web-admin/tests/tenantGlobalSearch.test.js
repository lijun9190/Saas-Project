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

test('租户后台提供全局搜索入口和分类跳转', () => {
  const app = readProjectFile('src/App.vue')
  const api = readProjectFile('src/api/tenant.js')

  assert(api.includes('fetchTenantGlobalSearch'))
  assert(api.includes('/api/tenant/crm/global-search'))
  assert(app.includes('globalSearchKeyword'))
  assert(app.includes('loadGlobalSearch'))
  assert(app.includes('globalSearchResults'))
  assert(app.includes('openGlobalSearchResult'))
})
