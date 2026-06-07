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

test('租户初始化和配置历史 API 覆盖状态、应用、历史、影响范围和恢复原因', () => {
  const source = readProjectFile('src/api/tenant.js')

  assert(source.includes("request.get('/api/tenant/crm/initialization/status'"))
  assert(source.includes("request.get('/api/tenant/crm/initialization-template'"))
  assert(source.includes("request.post('/api/tenant/crm/initialization/apply'"))
  assert(source.includes("request.get('/api/tenant/crm/config-history'"))
  assert(source.includes("request.get('/api/tenant/crm/config-impact'"))
  assert(source.includes('reason: data.reason'))
  assert(!source.includes('tenantId: data.tenantId'))
})

test('租户配置中心页面展示初始化状态、配置来源、历史和恢复确认入口', () => {
  const source = readProjectFile('src/views/TenantBusinessConfig.vue')

  assert(source.includes('initializationStatus'))
  assert(source.includes('applyTenantInitialization'))
  assert(source.includes('fetchTenantInitializationStatus'))
  assert(source.includes('fetchTenantInitializationTemplate'))
  assert(source.includes('fetchTenantConfigHistory'))
  assert(source.includes('fetchTenantConfigImpact'))
  assert(source.includes('historyDialogVisible'))
  assert(source.includes('configHistoryRows'))
  assert(source.includes('showConfigHistory'))
  assert(source.includes('impactScope'))
  assert(source.includes('$confirm'))
  assert(source.includes('恢复默认值'))
  assert(source.includes('平台默认'))
  assert(source.includes('租户覆盖'))
  assert(source.includes('用户视图'))
  assert(source.includes('@media (max-width: 768px)'))
})
