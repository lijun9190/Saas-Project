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

test('CRM 配置 API 覆盖对象布局和字段规则', () => {
  const source = readProjectFile('src/api/tenant.js')

  assert(source.includes("request.get('/api/tenant/crm/object-layouts'"))
  assert(source.includes("request.post('/api/tenant/crm/object-layouts'"))
  assert(source.includes("request.get('/api/tenant/crm/field-rules'"))
  assert(source.includes("request.post('/api/tenant/crm/field-rules'"))
})

test('CRM 配置页面读取布局和字段规则且注册菜单路由', () => {
  const source = readProjectFile('src/views/TenantCrmConfiguration.vue')
  const router = readProjectFile('src/router/index.js')
  const app = readProjectFile('src/App.vue')

  assert(source.includes('对象布局'))
  assert(source.includes('字段规则'))
  assert(source.includes('fetchTenantObjectLayouts'))
  assert(source.includes('fetchTenantFieldRules'))
  assert(router.includes('/tenant/crm/configuration'))
  assert(app.includes("label: 'CRM 配置'"))
  assert(!source.includes('外部服务'))
})
