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

test('CRM 配置页面接入行业模板、对象布局和字段规则', () => {
  const source = readProjectFile('src/views/TenantCrmConfiguration.vue')
  const api = readProjectFile('src/api/tenant.js')

  assert(source.includes('行业模板'))
  assert(source.includes('applyTenantIndustryTemplate'))
  assert(source.includes('fetchTenantIndustryTemplates'))
  assert(source.includes('fetchTenantObjectLayouts'))
  assert(source.includes('fetchTenantFieldRules'))
  assert(api.includes('/api/tenant/crm/industry-templates'))
  assert(api.includes('/api/tenant/crm/industry-templates/apply'))
  assert(!source.includes('邮件'))
  assert(!source.includes('企微'))
})
