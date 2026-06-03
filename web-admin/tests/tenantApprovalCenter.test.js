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

test('租户审批中心注册路由和菜单入口', () => {
  const routerSource = readProjectFile('src/router/index.js')
  const appSource = readProjectFile('src/App.vue')

  assert(routerSource.includes("import TenantApprovalCenter from '../views/TenantApprovalCenter.vue'"))
  assert(routerSource.includes("path: '/tenant/crm/approvals'"))
  assert(appSource.includes('/tenant/crm/approvals'))
  assert(appSource.includes('审批中心'))
})

test('租户审批中心页面展示待我审批我发起和已完成', () => {
  const source = readProjectFile('src/views/TenantApprovalCenter.vue')

  ;['pending', 'initiated', 'completed'].forEach(tab => {
    assert(source.includes(tab))
  })
  ;['fetchTenantApprovals', 'approveTenantApproval', 'rejectTenantApproval'].forEach(api => {
    assert(source.includes(api))
  })
  assert(source.includes('查看对象'))
  assert(source.includes('查看详情'))
  assert(source.includes('通过'))
  assert(source.includes('拒绝'))
  assert(source.includes('撤回'))
  assert(source.includes('approvalDetailVisible'))
  assert(source.includes('withdrawTenantApproval'))
  assert(source.includes('isApprovalOverdue'))
})

test('租户审批 API 不提交租户编号且覆盖审批动作', () => {
  const source = readProjectFile('src/api/tenant.js')

  assert(source.includes("request.get('/api/tenant/crm/approvals'"))
  assert(source.includes("request.post(`/api/tenant/crm/approvals/${approvalId}/approve`"))
  assert(source.includes("request.post(`/api/tenant/crm/approvals/${approvalId}/reject`"))
  assert(source.includes("request.post(`/api/tenant/crm/approvals/${approvalId}/withdraw`"))
  assert(!source.includes('tenantId: data.tenantId'))
})
