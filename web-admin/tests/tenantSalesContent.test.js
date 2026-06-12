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

test('销售内容 API 覆盖管理、对象推荐、Playbook 执行和效果指标', () => {
  const source = readProjectFile('src/api/tenant.js')

  assert(source.includes("request.get('/api/tenant/crm/sales-content'"))
  assert(source.includes("request.post('/api/tenant/crm/sales-content'"))
  assert(source.includes("request.get('/api/tenant/crm/sales-content/recommendations'"))
  assert(source.includes("request.post('/api/tenant/crm/playbooks/materialize'"))
  assert(source.includes("request.patch(`/api/tenant/crm/playbook-executions/${executionId}`"))
  assert(source.includes("request.get('/api/tenant/crm/sales-content/metrics')"))
  assert(!source.includes('tenantId: data.tenantId'))
})

test('销售内容页面提供四类模板、七类对象上下文和四类 Playbook 场景', () => {
  const source = readProjectFile('src/views/TenantSalesContent.vue')
  const router = readProjectFile('src/router/index.js')
  const app = readProjectFile('src/App.vue')

  ;['销售话术', '报价说明', '续约模板', '工单模板'].forEach(label => assert(source.includes(label)))
  ;['线索', '客户', '商机', '报价', '合同', '续约', '工单'].forEach(label => assert(source.includes(`label: '${label}'`)))
  ;['阶段推进', '报价确认', '续约处理', '工单关闭'].forEach(label => assert(source.includes(label)))
  assert(source.includes('fetchTenantSalesContentRecommendations'))
  assert(source.includes('materializeTenantPlaybook'))
  assert(source.includes('updateTenantPlaybookExecution'))
  assert(source.includes('跳过原因不能为空'))
  assert(source.includes('第一版不使用 AI 生成'))
  assert(source.includes('@media (max-width: 768px)'))
  assert(router.includes('/tenant/crm/sales-content'))
  assert(app.includes("label: '销售内容'"))
})

test('销售内容页面使用对象结果和使用动作，不把前端作为权限边界', () => {
  const source = readProjectFile('src/views/TenantSalesContent.vue')
  const assistant = readProjectFile('src/components/crm/SalesPlaybookAssistant.vue')
  const leads = readProjectFile('src/views/TenantLeads.vue')
  const customers = readProjectFile('src/views/TenantCustomers.vue')
  const opportunities = readProjectFile('src/views/TenantOpportunities.vue')

  assert(source.includes('对象不存在或当前角色无权读取'))
  assert(source.includes('recordTenantSalesContentUsage'))
  assert(source.includes('recordTenantSalesContentObjectResult'))
  assert(source.includes('对象结果已记录'))
  assert(assistant.includes('SalesPlaybookAssistant'))
  assert(assistant.includes('第一版不使用 AI 生成'))
  assert(leads.includes('openSalesPlaybook'))
  assert(customers.includes('openSalesPlaybook'))
  assert(opportunities.includes("openSalesPlaybook(row, 'quote', 'quote')"))
  assert(opportunities.includes("this.openSalesPlaybook(contract, 'contract', 'renewal')"))
  assert(!source.includes('tenantId'))
  assert(!source.includes('AI 生成按钮'))
  assert(!source.includes('外部知识库同步'))
})
