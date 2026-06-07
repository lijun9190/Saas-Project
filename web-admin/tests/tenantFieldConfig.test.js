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

test('租户字段配置 API 覆盖列表字段和表单规则', () => {
  const source = readProjectFile('src/api/tenant.js')

  assert(source.includes("request.get('/api/tenant/crm/field-configs'"))
  assert(source.includes("request.post('/api/tenant/crm/field-configs/list-fields'"))
  assert(source.includes("request.get('/api/tenant/crm/field-rules'"))
  assert(source.includes("request.post('/api/tenant/crm/field-rules'"))
  assert(!source.includes('tenantId: data.tenantId'))
})

test('租户字段配置页面展示字段显示、用户视图和表单规则入口', () => {
  const source = readProjectFile('src/views/TenantBusinessConfig.vue')

  assert(source.includes('字段显示'))
  assert(source.includes('用户视图'))
  assert(source.includes('表单规则'))
  assert(source.includes('fetchTenantFieldConfigs'))
  assert(source.includes('fetchTenantFieldRules'))
  assert(source.includes('saveTenantListFieldConfigs'))
  assert(source.includes('saveTenantFieldRule'))
  assert(source.includes('required'))
  assert(source.includes('readonly'))
  assert(source.includes('后端白名单'))
  assert(source.includes('@media (max-width: 768px)'))
})
