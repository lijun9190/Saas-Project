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

test('租户分配配置 API 不允许前端提交租户编号', () => {
  const source = readProjectFile('src/api/tenant.js')

  assert(source.includes('fetchTenantAssignmentConfigOverview'))
  assert(source.includes("request.get('/api/tenant/crm/assignment-config/overview'"))
  assert(!source.includes('tenantId: params.tenantId'))
})

test('租户分配配置页注册路由、菜单和规则影响字段', () => {
  const source = readProjectFile('src/views/TenantAssignmentConfig.vue')
  const router = readProjectFile('src/router/index.js')
  const app = readProjectFile('src/App.vue')

  assert(source.includes('区域配置'))
  assert(source.includes('线索队列'))
  assert(source.includes('队列成员'))
  assert(source.includes('规则影响范围'))
  assert(source.includes('claimLimit'))
  assert(source.includes('roundRobinWeight'))
  assert(source.includes('fetchTenantAssignmentConfigOverview'))
  assert(source.includes('@media (max-width: 768px)'))
  assert(router.includes('/tenant/crm/assignment-config'))
  assert(router.includes('TenantAssignmentConfig'))
  assert(app.includes("label: '分配规则'"))
  assert(app.includes("permission: 'crm.assignment.manage'"))
})
