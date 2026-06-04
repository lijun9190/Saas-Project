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

test('报表视图 API 覆盖列表、保存、重命名和删除且不提交租户编号', () => {
  const api = readProjectFile('src/api/tenant.js')

  assert(api.includes('fetchTenantReportViews'))
  assert(api.includes('saveTenantReportView'))
  assert(api.includes('updateTenantReportView'))
  assert(api.includes('deleteTenantReportView'))
  assert(api.includes("request.patch(`/api/tenant/crm/reports/views/${viewId}`"))
  assert(api.includes("request.delete(`/api/tenant/crm/reports/views/${viewId}`"))
  assert(!api.includes('tenantId: data.tenantId'))
})

test('报表中心页面可保存当前筛选并加载已保存视图刷新数据', () => {
  const source = readProjectFile('src/views/TenantReportCenter.vue')

  assert(source.includes('loadReportViews()'))
  assert(source.includes('saveCurrentReportView()'))
  assert(source.includes('applyReportView(view)'))
  assert(source.includes('fieldConfig: this.currentFieldConfig'))
  assert(source.includes('filterConfig: { ...this.filters }'))
  assert(source.includes('this.loadReportCenter()'))
  assert(source.includes('@click="saveCurrentReportView"'))
  assert(source.includes('@command="applyReportView"'))
})

test('报表中心页面区分个人视图和共享视图并限制他人共享视图维护', () => {
  const source = readProjectFile('src/views/TenantReportCenter.vue')

  assert(source.includes('myReportViews()'))
  assert(source.includes('sharedReportViews()'))
  assert(source.includes('canMaintainReportView(view)'))
  assert(source.includes('renameReportView(view)'))
  assert(source.includes('deleteReportView(view)'))
  assert(source.includes('currentUserId'))
  assert(source.includes('currentRoleCode'))
  assert(source.includes('tenant_admin'))
  assert(source.includes('tenant_manager'))
  assert(source.includes('无权修改他人共享视图'))
})
