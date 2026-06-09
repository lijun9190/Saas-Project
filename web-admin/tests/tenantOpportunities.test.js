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

test('租户商机 API 封装支持高级筛选和编辑接口', () => {
  const calls = []
  const api = loadTenantApi({
    get(url, options) {
      calls.push({ method: 'get', url, options })
      return Promise.resolve({ data: { data: [] } })
    },
    post() {},
    patch(url, data) {
      calls.push({ method: 'patch', url, data })
      return Promise.resolve({ data: { data } })
    },
    delete() {}
  })

  api.fetchTenantOpportunities({
    pipelineCode: 'renewal',
    stage: 'proposal',
    status: 'open',
    ownerUserId: 10,
    minAmountCent: 1000000,
    maxAmountCent: 2000000,
    expectedCloseStart: '2026-06-01',
    expectedCloseEnd: '2026-06-30'
  })
  api.updateTenantOpportunity(901, {
    name: '年度采购二期',
    amountCent: 1500000,
    stage: 'proposal',
    expectedCloseDate: '2026-06-30',
    nextFollowAt: '2026-05-24T15:00:00'
  })

  assert.deepStrictEqual(calls, [
    {
      method: 'get',
      url: '/api/tenant/crm/opportunities',
      options: {
        params: {
          stage: 'proposal',
          pipelineCode: 'renewal',
          status: 'open',
          ownerUserId: 10,
          minAmountCent: 1000000,
          maxAmountCent: 2000000,
          expectedCloseStart: '2026-06-01',
          expectedCloseEnd: '2026-06-30'
        }
      }
    },
    {
      method: 'patch',
      url: '/api/tenant/crm/opportunities/901',
      data: {
        name: '年度采购二期',
        amountCent: 1500000,
        stage: 'proposal',
        expectedCloseDate: '2026-06-30',
        nextFollowAt: '2026-05-24T15:00:00'
      }
    }
  ])
})

test('租户商机看板 API 封装复用列表筛选参数', () => {
  const calls = []
  const api = loadTenantApi({
    get(url, options) {
      calls.push({ method: 'get', url, options })
      return Promise.resolve({ data: { data: {} } })
    },
    post() {},
    patch() {},
    delete() {}
  })

  api.fetchTenantOpportunityKanban({
    pipelineCode: 'renewal',
    stage: 'proposal',
    status: 'open',
    ownerUserId: 10,
    minAmountCent: 1000000,
    maxAmountCent: 2000000,
    expectedCloseStart: '2026-06-01',
    expectedCloseEnd: '2026-06-30'
  })

  assert.deepStrictEqual(calls, [
    {
      method: 'get',
      url: '/api/tenant/crm/opportunities/kanban',
      options: {
        params: {
          stage: 'proposal',
          pipelineCode: 'renewal',
          status: 'open',
          ownerUserId: 10,
          minAmountCent: 1000000,
          maxAmountCent: 2000000,
          expectedCloseStart: '2026-06-01',
          expectedCloseEnd: '2026-06-30'
        }
      }
    }
  ])
})

test('租户商机批量阶段 API 透传阶段准入字段', () => {
  const calls = []
  const api = loadTenantApi({
    get() {},
    post() {},
    patch(url, data) {
      calls.push({ method: 'patch', url, data })
      return Promise.resolve({ data: { data } })
    },
    delete() {}
  })

  api.bulkChangeTenantOpportunityStage({
    opportunityIds: [901, 902],
    stage: 'lost',
    lossReason: '价格过高',
    lostCompetitor: '竞品A',
    lostReview: '客户预算不足且竞品价格更低',
    lostNextStep: '下季度预算释放后重新跟进',
    closeReason: '价格过高',
    closeCompetitor: '竞品A',
    closeReview: '客户预算不足且竞品价格更低',
    closeNextStep: '下季度预算释放后重新跟进',
    expectedCloseDate: '2026-06-30',
    nextFollowAt: '2026-06-10T09:00:00'
  })
  api.bulkCloseInvalidTenantOpportunities({
    opportunityIds: [903],
    lossReason: '无效商机',
    lostCompetitor: '无明确竞品',
    lostReview: '客户需求不匹配，关闭前已完成复盘',
    lostNextStep: '保留历史记录，不再继续推进',
    closeReason: '客户需求不匹配',
    closeCompetitor: '无明确竞品',
    closeReview: '客户需求不匹配，关闭前已完成复盘',
    closeNextStep: '保留历史记录，不再继续推进'
  })

  assert.deepStrictEqual(calls, [
    {
      method: 'patch',
      url: '/api/tenant/crm/opportunities/bulk/stage',
      data: {
        opportunityIds: [901, 902],
        stage: 'lost',
        lossReason: '价格过高',
        lostCompetitor: '竞品A',
        lostReview: '客户预算不足且竞品价格更低',
        lostNextStep: '下季度预算释放后重新跟进',
        closeReason: '价格过高',
        closeCompetitor: '竞品A',
        closeReview: '客户预算不足且竞品价格更低',
        closeNextStep: '下季度预算释放后重新跟进',
        expectedCloseDate: '2026-06-30',
        nextFollowAt: '2026-06-10T09:00:00'
      }
    },
    {
      method: 'patch',
      url: '/api/tenant/crm/opportunities/bulk/invalid',
      data: {
        opportunityIds: [903],
        lossReason: '无效商机',
        lostCompetitor: '无明确竞品',
        lostReview: '客户需求不匹配，关闭前已完成复盘',
        lostNextStep: '保留历史记录，不再继续推进',
        closeReason: '客户需求不匹配',
        closeCompetitor: '无明确竞品',
        closeReview: '客户需求不匹配，关闭前已完成复盘',
        closeNextStep: '保留历史记录，不再继续推进'
      }
    }
  ])
})

test('租户销售流程 API 封装支持读取和保存', () => {
  const calls = []
  const api = loadTenantApi({
    get(url) {
      calls.push({ method: 'get', url })
      return Promise.resolve({ data: { data: {} } })
    },
    post() {},
    patch(url, data) {
      calls.push({ method: 'patch', url, data })
      return Promise.resolve({ data: { data } })
    },
    delete() {}
  })

  api.fetchTenantSalesProcess()
  api.updateTenantSalesProcess({
    tenantId: 999,
    defaultPipelineCode: 'default',
    pipelines: [
      {
        pipelineCode: 'default',
        pipelineName: '企业软件销售',
        stages: [{ stageCode: 'contract', stageName: '合同确认', stageType: 'open', winProbability: 80, stayLimitDays: 21, sortOrder: 20 }]
      }
    ],
    pipelineName: '企业软件销售',
    stages: [{ stageCode: 'contract', stageName: '合同确认', stageType: 'open', winProbability: 80, stayLimitDays: 21, sortOrder: 20 }],
    lossReasons: [{ reasonCode: 'price', reasonName: '价格过高', sortOrder: 10 }]
  })

  assert.deepStrictEqual(calls, [
    { method: 'get', url: '/api/tenant/crm/sales-process' },
    {
      method: 'patch',
      url: '/api/tenant/crm/sales-process',
      data: {
        pipelineName: '企业软件销售',
        defaultPipelineCode: 'default',
        pipelines: [
          {
            pipelineCode: 'default',
            pipelineName: '企业软件销售',
            stages: [{ stageCode: 'contract', stageName: '合同确认', stageType: 'open', winProbability: 80, stayLimitDays: 21, sortOrder: 20 }]
          }
        ],
        stages: [{ stageCode: 'contract', stageName: '合同确认', stageType: 'open', winProbability: 80, stayLimitDays: 21, sortOrder: 20 }],
        lossReasons: [{ reasonCode: 'price', reasonName: '价格过高', sortOrder: 10 }]
      }
    }
  ])
})

test('商机管理独立页接入高级筛选栏和编辑弹窗', () => {
  const source = readProjectFile('src/views/TenantOpportunities.vue')
  const routerSource = readProjectFile('src/router/index.js')
  const appSource = readProjectFile('src/App.vue')

  assert(source.includes('opportunityFilters'))
  assert(source.includes('applyOpportunityFilters'))
  assert(source.includes('resetOpportunityFilters'))
  assert(source.includes('openEditOpportunityDialog'))
  assert(source.includes('updateTenantOpportunity'))
  assert(source.includes('fetchTenantSalesProcess'))
  assert(source.includes('fetchTenantOpportunityKanban'))
  assert(source.includes('loadSalesProcess'))
  assert(source.includes('viewMode'))
  assert(source.includes('kanbanPipelines'))
  assert(source.includes('opportunity-kanban'))
  assert(source.includes('stalledDays'))
  assert(source.includes('lastFollowAt'))
  assert(source.includes('列表'))
  assert(source.includes('看板'))
  assert(source.includes('defaultOpenStage'))
  assert(source.includes('pipelineCode'))
  assert(source.includes('pipelineStages'))
  assert(source.includes('stageAdvanceDialog'))
  assert(source.includes('requiredStageFields'))
  assert(source.includes('requiredFields'))
  assert(source.includes('lossReason'))
  assert(source.includes('lostCompetitor'))
  assert(source.includes('lostReview'))
  assert(source.includes('lostNextStep'))
  assert(source.includes('closeReason'))
  assert(source.includes('closeCompetitor'))
  assert(source.includes('closeReview'))
  assert(source.includes('closeNextStep'))
  assert(source.includes('赢单复盘'))
  assert(source.includes('关闭复盘'))
  assert(source.includes('bulkRequiredStageFields'))
  assert(source.includes('bulkTargetStageDefinition'))
  assert(source.includes('请填写批量输单复盘说明和下一步建议'))
  assert(source.includes('isLostStage'))
  assert(source.includes('请填写输单复盘说明和下一步建议'))
  assert(source.includes('编辑商机'))
  assert(source.includes('minAmountYuan'))
  assert(source.includes('expectedCloseRange'))
  assert(source.includes('openOpportunityDialogFromRoute'))
  assert(routerSource.includes('/tenant/crm/opportunities'))
  assert(appSource.includes('商机管理'))
})

test('企业设置页提供销售流程配置维护入口', () => {
  const source = readProjectFile('src/views/TenantSettings.vue')

  assert(source.includes('销售流程'))
  assert(source.includes('salesProcessForm'))
  assert(source.includes('activePipelineCode'))
  assert(source.includes('addPipeline'))
  assert(source.includes('stayLimitDays'))
  assert(source.includes('建议停留天数'))
  assert(source.includes('requiredFields'))
  assert(source.includes('推进必填字段'))
  assert(source.includes('fetchTenantSalesProcess'))
  assert(source.includes('updateTenantSalesProcess'))
  assert(source.includes('addStage'))
  assert(source.includes('addLossReason'))
  assert(source.includes('submitSalesProcess'))
})

test('销售工作台不再直接承载完整商机管理页', () => {
  const source = readProjectFile('src/views/SalesWorkbench.vue')

  assert(source.includes('openOpportunitiesPage'))
  assert(source.includes('summary.stageStats'))
  assert(source.includes('funnel-list'))
  assert(source.includes('stagnantOpportunityCount'))
  assert(source.includes('stagnantOpportunities'))
  assert(source.includes('停滞商机'))
  assert(source.includes("path: '/tenant/crm/opportunities'"))
  assert(!source.includes('<strong>商机列表</strong>'))
  assert(!source.includes('opportunityFilters'))
  assert(!source.includes('openEditOpportunityDialog'))
  assert(!source.includes('updateTenantOpportunity'))
})
