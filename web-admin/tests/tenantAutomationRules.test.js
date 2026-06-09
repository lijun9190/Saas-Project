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

function loadTenantApi(request) {
  const sourcePath = path.resolve(__dirname, '../src/api/tenant.js')
  const source = fs.readFileSync(sourcePath, 'utf8')
    .replace(/import request from '.\/request'\r?\n/, '')
    .replace(/import \{ pathSegment } from '.\/path'\r?\n/, '')
    .replace(/export function /g, 'function ')

  const exportedNames = Array.from(source.matchAll(/function\s+([A-Za-z0-9_]+)\s*\(/g)).map(match => match[1])
  const factory = new Function('request', 'pathSegment', `${source}\nreturn { ${exportedNames.join(', ')} }`)
  return factory(request, value => encodeURIComponent(String(value)))
}

test('自动化规则 API 封装支持列表、创建、启停、试运行和执行记录', () => {
  const calls = []
  const api = loadTenantApi({
    get(url, options) {
      calls.push({ method: 'get', url, params: options && options.params })
      return Promise.resolve({ data: { data: [] } })
    },
    post(url, data) {
      calls.push({ method: 'post', url, data })
      return Promise.resolve({ data: { data } })
    },
    patch(url, data) {
      calls.push({ method: 'patch', url, data })
      return Promise.resolve({ data: { data } })
    },
    delete() {}
  })

  assert.strictEqual(typeof api.fetchTenantAutomationRules, 'function')
  assert.strictEqual(typeof api.createTenantAutomationRule, 'function')
  assert.strictEqual(typeof api.updateTenantAutomationRuleStatus, 'function')
  assert.strictEqual(typeof api.previewTenantAutomationRule, 'function')
  assert.strictEqual(typeof api.fetchTenantAutomationExecutionLogs, 'function')

  api.fetchTenantAutomationRules({ triggerType: 'lead_created' })
  api.createTenantAutomationRule({
    name: '新线索自动分配',
    triggerType: 'lead_created',
    triggerConfig: '{"source":"官网"}',
    conditionConfig: '{}',
    actionType: 'assign_lead',
    actionConfig: '{"strategy":"load"}',
    enabled: true,
    priority: 20,
    repeatProtectKey: 'lead_assign_load'
  })
  api.updateTenantAutomationRuleStatus(301, { enabled: false })
  api.previewTenantAutomationRule(301)
  api.fetchTenantAutomationExecutionLogs({ ruleCode: 'lead_assign_load' })

  assert.deepStrictEqual(calls, [
    { method: 'get', url: '/api/tenant/crm/automation-rules', params: { triggerType: 'lead_created' } },
    {
      method: 'post',
      url: '/api/tenant/crm/automation-rules',
      data: {
        name: '新线索自动分配',
        triggerType: 'lead_created',
        triggerConfig: '{"source":"官网"}',
        conditionConfig: '{}',
        actionType: 'assign_lead',
        actionConfig: '{"strategy":"load"}',
        enabled: true,
        priority: 20,
        repeatProtectKey: 'lead_assign_load'
      }
    },
    { method: 'patch', url: '/api/tenant/crm/automation-rules/301/status', data: { enabled: false } },
    { method: 'post', url: '/api/tenant/crm/automation-rules/301/preview', data: {} },
    { method: 'get', url: '/api/tenant/crm/automation-execution-logs', params: { ruleCode: 'lead_assign_load' } }
  ])
})

test('自动化规则管理页面提供三类常用规则配置和执行记录', () => {
  const source = readProjectFile('src/views/TenantAutomationRules.vue')
  const routerSource = readProjectFile('src/router/index.js')
  const appSource = readProjectFile('src/App.vue')

  assert(source.includes('TenantAutomationRules'))
  assert(source.includes('ruleTemplates'))
  assert(source.includes('opportunity_stage_changed'))
  assert(source.includes('customer_inactive'))
  assert(source.includes('lead_created'))
  assert(source.includes('customer_lifecycle_changed'))
  assert(source.includes('customer_stale'))
  assert(source.includes('contract_expiring'))
  assert(source.includes('opportunity_close_due'))
  assert(source.includes('task_overdue'))
  assert(source.includes('customer_score_changed'))
  assert(source.includes('renewal_risk_high'))
  assert(source.includes('assign_lead'))
  assert(source.includes('create_follow_task'))
  assert(source.includes('create_notification'))
  assert(source.includes('tag_object'))
  assert(source.includes('change_customer_lifecycle'))
  assert(source.includes('assign_owner'))
  assert(source.includes('create_renewal_opportunity'))
  assert(source.includes('条件构建器'))
  assert(source.includes('未跟进天数'))
  assert(source.includes('金额区间'))
  assert(source.includes('重复保护窗口'))
  assert(source.includes('阶段变化建任务'))
  assert(source.includes('长期未跟进提醒'))
  assert(source.includes('线索自动分配'))
  assert(source.includes('续约高风险提醒'))
  assert(source.includes('fetchTenantAutomationRules'))
  assert(source.includes('createTenantAutomationRule'))
  assert(source.includes('updateTenantAutomationRuleStatus'))
  assert(source.includes('previewTenantAutomationRule'))
  assert(source.includes('previewTenantAutomationDraftRule'))
  assert(source.includes('fetchTenantAutomationExecutionLogs'))
  assert(source.includes('automationExecutionLogs'))
  assert(source.includes('openRuleDialog'))
  assert(source.includes('submitRule'))
  assert(source.includes('toggleRuleStatus'))
  assert(source.includes('previewRule'))
  assert(source.includes('previewDraftRule'))
  assert(source.includes('试运行结果'))
  assert(source.includes('estimatedActionCount'))
  assert(source.includes('loadAutomationRules'))
  assert(source.includes('loadExecutionLogs'))
  assert(source.includes('最近执行结果'))
  assert(source.includes('executionStatusName'))
  assert(source.includes('actionType'))
  assert(source.includes('objectType'))
  assert(source.includes('objectId'))
  assert(source.includes('skipped'))
  assert(source.includes('failed'))
  assert(source.includes('triggerConfigText'))
  assert(source.includes('conditionConfigText'))
  assert(source.includes('actionConfigText'))
  assert(routerSource.includes('TenantAutomationRules'))
  assert(routerSource.includes('/tenant/crm/automation-rules'))
  assert(appSource.includes('自动化规则'))
  assert(appSource.includes("path: '/tenant/crm/automation-rules'"))
  assert(appSource.includes("label: '自动化规则'"))
  assert(appSource.includes("permission: 'crm.opportunity.manage'"))
  assert(appSource.includes("entitlement: 'automation.enabled'"))
})
