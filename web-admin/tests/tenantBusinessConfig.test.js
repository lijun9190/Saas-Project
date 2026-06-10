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

test('租户业务配置中心 API 覆盖配置、字典、阶段和字段显示', () => {
  const source = readProjectFile('src/api/tenant.js')

  assert(source.includes("request.get('/api/tenant/crm/business-configs'"))
  assert(source.includes("request.get('/api/tenant/crm/business-config-metadata'"))
  assert(source.includes("request.post('/api/tenant/crm/business-configs'"))
  assert(source.includes("request.post('/api/tenant/crm/business-configs/restore-default'"))
  assert(source.includes("request.get('/api/tenant/crm/business-rules'"))
  assert(source.includes("request.post('/api/tenant/crm/business-rules'"))
  assert(source.includes("request.get('/api/tenant/crm/dictionary-configs'"))
  assert(source.includes("request.post('/api/tenant/crm/dictionary-configs'"))
  assert(source.includes("request.get('/api/tenant/crm/stage-configs'"))
  assert(source.includes("request.post('/api/tenant/crm/stage-configs'"))
  assert(source.includes("request.get('/api/tenant/crm/field-configs'"))
  assert(source.includes("request.post('/api/tenant/crm/field-configs/list-fields'"))
  assert(source.includes("request.get('/api/tenant/crm/field-rules'"))
  assert(source.includes("request.post('/api/tenant/crm/field-rules'"))
  assert(source.includes("request.get('/api/tenant/crm/numbering-rules'"))
  assert(source.includes("request.post('/api/tenant/crm/numbering-rules'"))
  assert(!source.includes('tenantId: data.tenantId'))
})

test('租户业务配置中心页面注册路由、菜单和权限入口', () => {
  const source = readProjectFile('src/views/TenantBusinessConfig.vue')
  const router = readProjectFile('src/router/index.js')
  const app = readProjectFile('src/App.vue')

  assert(source.includes('业务配置中心'))
  assert(source.includes('字典配置'))
  assert(source.includes('阶段配置'))
  assert(source.includes('字段显示'))
  assert(source.includes('表单规则'))
  assert(source.includes('编号规则'))
  assert(source.includes('fetchTenantNumberingRules'))
  assert(source.includes('saveTenantNumberingRule'))
  assert(source.includes('prefix'))
  assert(source.includes('datePattern'))
  assert(source.includes('minWidth'))
  assert(source.includes('fetchTenantFieldRules'))
  assert(source.includes('fetchTenantBusinessRules'))
  assert(source.includes('saveTenantBusinessRule'))
  assert(source.includes('ruleKey'))
  assert(source.includes('minValue'))
  assert(source.includes('maxValue'))
  assert(source.includes('saveTenantFieldRule'))
  assert(source.includes('readonly'))
  assert(source.includes('required'))
  assert(source.includes('restoreTenantBusinessConfigDefault'))
  assert(source.includes('fetchTenantBusinessConfigMetadata'))
  assert(source.includes('metadataGroups'))
  assert(source.includes('business-config-overview'))
  assert(source.includes('安全边界'))
  assert(source.includes('allowSql'))
  assert(source.includes('inputType'))
  assert(source.includes('impact-warning'))
  assert(source.includes('@media (max-width: 768px)'))
  assert(router.includes('/tenant/crm/business-config'))
  assert(app.includes("label: '配置中心'"))
  assert(app.includes("permission: 'crm.config.view'"))
  assert(!source.includes('外部 HR'))
  assert(!source.includes('任意 SQL'))
  assert(!source.includes('<el-input type="textarea" v-model="row.ruleConfig"'))
})
