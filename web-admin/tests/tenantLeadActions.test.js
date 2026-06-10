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
  const absolutePath = path.join(__dirname, '..', relativePath)
  const source = fs.readFileSync(absolutePath, 'utf8')
  if (relativePath === 'src/views/TenantLeads.vue') {
    const componentDir = path.join(__dirname, '..', 'src/views/tenant-leads')
    const componentSource = fs.readdirSync(componentDir)
      .filter(file => file.endsWith('.vue'))
      .map(file => fs.readFileSync(path.join(componentDir, file), 'utf8'))
      .join('\n')
    return `${source}\n${componentSource}`
  }
  if (relativePath === 'src/views/SalesWorkbench.vue') {
    const componentDir = path.join(__dirname, '..', 'src/views/sales-workbench')
    const componentSource = fs.readdirSync(componentDir)
      .filter(file => file.endsWith('.vue'))
      .map(file => fs.readFileSync(path.join(componentDir, file), 'utf8'))
      .join('\n')
    return `${source}\n${componentSource}`
  }
  return source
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

test('租户线索 API 封装新增、分配和转客户接口', () => {
  const calls = []
  const api = loadTenantApi({
    get(url, config) {
      calls.push({ method: 'get', url, params: config && config.params })
      return Promise.resolve({ data: { data: [] } })
    },
    post(url, data) {
      calls.push({ method: 'post', url, data })
      return Promise.resolve({ data: { data } })
    },
    put(url, data) {
      calls.push({ method: 'put', url, data })
      return Promise.resolve({ data: { data } })
    },
    patch(url, data) {
      calls.push({ method: 'patch', url, data })
      return Promise.resolve({ data: { data } })
    },
    delete() {}
  })

  assert.strictEqual(typeof api.createTenantLead, 'function')
  assert.strictEqual(typeof api.assignTenantLead, 'function')
  assert.strictEqual(typeof api.batchAssignTenantLeads, 'function')
  assert.strictEqual(typeof api.autoAssignTenantLeads, 'function')
  assert.strictEqual(typeof api.fetchTenantLeadOwnerLoads, 'function')
  assert.strictEqual(typeof api.fetchTenantLeadAssignmentHistory, 'function')
  assert.strictEqual(typeof api.convertTenantLead, 'function')
  assert.strictEqual(typeof api.fetchTenantLeadQualitySummary, 'function')
  assert.strictEqual(typeof api.fetchTenantLeadDuplicates, 'function')
  assert.strictEqual(typeof api.mergeTenantLeads, 'function')
  assert.strictEqual(typeof api.previewTenantLeadImport, 'function')
  assert.strictEqual(typeof api.importTenantLeads, 'function')
  assert.strictEqual(typeof api.fetchTenantLeadForms, 'function')
  assert.strictEqual(typeof api.createTenantLeadForm, 'function')
  assert.strictEqual(typeof api.updateTenantLeadFormStatus, 'function')

  api.fetchTenantLeadQualitySummary({ tenantId: 99 })
  api.fetchTenantLeadDuplicates({ duplicateRule: 'name_phone', tenantId: 99, ownerUserId: 88 })
  api.mergeTenantLeads({ masterLeadId: 301, mergedLeadIds: [302], duplicateType: 'phone', tenantId: 99 })
  api.fetchTenantLeadsPage({
    viewScope: 'unassigned',
    followScope: 'overdue',
    createdStart: '2026-05-01',
    createdEnd: '2026-05-21'
  })
  api.createTenantLead({
    name: '官网线索',
    source: '官网表单',
    phone: '13800000001',
    email: 'lead@example.com',
    tenantId: 99,
    ownerUserId: 88,
    campaignId: 501,
    campaign: '春季投放',
    nurtureStage: 'nurturing',
    leadScore: 72,
    slaDeadlineAt: '2026-06-11T09:30:00',
    firstResponseAt: '2026-06-10T10:00:00',
    invalidReason: '无预算'
  })
  api.updateTenantLead(301, {
    name: '官网线索',
    source: '官网表单',
    phone: '13800000001',
    email: 'lead@example.com',
    status: 'following',
    tenantId: 99,
    ownerUserId: 88,
    campaignId: 501,
    campaign: '春季投放',
    nurtureStage: 'qualified',
    leadScore: 88,
    slaDeadlineAt: '2026-06-11T09:30:00',
    firstResponseAt: '2026-06-10T10:00:00'
  })
  api.assignTenantLead(301, { ownerUserId: 20, tenantId: 99 })
  api.batchAssignTenantLeads({ leadIds: [301, 302], ownerUserId: 20, tenantId: 99 })
  api.autoAssignTenantLeads({ leadIds: [301, 302], tenantId: 99 })
  api.fetchTenantLeadOwnerLoads({ tenantId: 99 })
  api.fetchTenantLeadAssignmentHistory(301)
  api.convertTenantLead(301, { contactName: '张三', tenantId: 99 })
  api.previewTenantLeadImport('公司,渠道\n重复线索,官网表单', {
    fieldMapping: {
      name: '公司',
      source: '渠道'
    }
  })
  api.importTenantLeads('公司,渠道\n重复线索,官网表单', {
    skipConflictRows: true,
    fieldMapping: {
      name: '公司',
      source: '渠道'
    }
  })
  api.fetchTenantLeadForms()
  api.createTenantLeadForm({ defaultSource: '官网表单', ownerStrategy: 'load', defaultOwnerUserId: 20 })
  api.updateTenantLeadFormStatus(101, { status: 'inactive' })

  assert.deepStrictEqual(calls, [
    {
      method: 'get',
      url: '/api/tenant/crm/leads/quality-summary',
      params: {}
    },
    {
      method: 'get',
      url: '/api/tenant/crm/leads/duplicates',
      params: {
        duplicateRule: 'name_phone'
      }
    },
    {
      method: 'post',
      url: '/api/tenant/crm/leads/merge',
      data: {
        masterLeadId: 301,
        mergedLeadIds: [302],
        duplicateType: 'phone'
      }
    },
    {
      method: 'get',
      url: '/api/tenant/crm/leads/page',
      params: {
        viewScope: 'unassigned',
        followScope: 'overdue',
        createdStart: '2026-05-01',
        createdEnd: '2026-05-21'
      }
    },
    {
      method: 'post',
      url: '/api/tenant/crm/leads',
      data: {
        name: '官网线索',
        source: '官网表单',
        phone: '13800000001',
        email: 'lead@example.com',
        campaignId: 501,
        campaign: '春季投放',
        nurtureStage: 'nurturing',
        leadScore: 72,
        slaDeadlineAt: '2026-06-11T09:30:00',
        firstResponseAt: '2026-06-10T10:00:00',
        invalidReason: '无预算'
      }
    },
    {
      method: 'put',
      url: '/api/tenant/crm/leads/301',
      data: {
        name: '官网线索',
        source: '官网表单',
        phone: '13800000001',
        email: 'lead@example.com',
        status: 'following',
        campaignId: 501,
        campaign: '春季投放',
        nurtureStage: 'qualified',
        leadScore: 88,
        slaDeadlineAt: '2026-06-11T09:30:00',
        firstResponseAt: '2026-06-10T10:00:00'
      }
    },
    {
      method: 'post',
      url: '/api/tenant/crm/leads/301/assign',
      data: {
        ownerUserId: 20
      }
    },
    {
      method: 'post',
      url: '/api/tenant/crm/leads/batch-assign',
      data: {
        leadIds: [301, 302],
        ownerUserId: 20
      }
    },
    {
      method: 'post',
      url: '/api/tenant/crm/leads/auto-assign',
      data: {
        leadIds: [301, 302]
      }
    },
    {
      method: 'get',
      url: '/api/tenant/crm/leads/owner-loads',
      params: {}
    },
    {
      method: 'get',
      url: '/api/tenant/crm/leads/301/assignment-history',
      params: undefined
    },
    {
      method: 'post',
      url: '/api/tenant/crm/leads/301/convert',
      data: {
        contactName: '张三'
      }
    },
    {
      method: 'post',
      url: '/api/tenant/crm/leads/import/preview',
      data: {
        content: '公司,渠道\n重复线索,官网表单',
        fieldMapping: {
          name: '公司',
          source: '渠道'
        }
      }
    },
    {
      method: 'post',
      url: '/api/tenant/crm/leads/import',
      data: {
        content: '公司,渠道\n重复线索,官网表单',
        skipConflictRows: true,
        fieldMapping: {
          name: '公司',
          source: '渠道'
        }
      }
    },
    {
      method: 'get',
      url: '/api/tenant/crm/lead-forms',
      params: undefined
    },
    {
      method: 'post',
      url: '/api/tenant/crm/lead-forms',
      data: {
        defaultSource: '官网表单',
        ownerStrategy: 'load',
        defaultOwnerUserId: 20
      }
    },
    {
      method: 'patch',
      url: '/api/tenant/crm/lead-forms/101/status',
      data: {
        status: 'inactive'
      }
    }
  ])
})

test('公开表单配置页面展示提交地址并支持启停', () => {
  const source = readProjectFile('src/views/TenantLeadForms.vue')
  const routerSource = readProjectFile('src/router/index.js')
  const appSource = readProjectFile('src/App.vue')

  assert(source.includes('TenantLeadForms'))
  assert(source.includes('fetchTenantLeadForms'))
  assert(source.includes('createTenantLeadForm'))
  assert(source.includes('updateTenantLeadFormStatus'))
  assert(source.includes('publicSubmitUrl'))
  assert(source.includes('/api/public/leads/'))
  assert(source.includes('默认来源'))
  assert(source.includes('负责人策略'))
  assert(source.includes('ownerStrategy'))
  assert(source.includes('defaultOwnerUserId'))
  assert(source.includes('submitLeadForm'))
  assert(source.includes('toggleLeadFormStatus'))
  assert(source.includes('启用'))
  assert(source.includes('停用'))
  assert(routerSource.includes('TenantLeadForms'))
  assert(routerSource.includes('/tenant/crm/lead-forms'))
  assert(appSource.includes('公开表单'))
})

test('线索管理页面提供新增、分配和转客户真实操作闭环', () => {
  const source = readProjectFile('src/views/TenantLeads.vue')

  assert(source.includes('leadViewScope'))
  assert(source.includes('followScope'))
  assert(source.includes('createdRange'))
  assert(source.includes('未分配线索'))
  assert(source.includes('逾期未跟进'))
  assert(source.includes('lastFollowAt'))
  assert(source.includes('unfollowedDays'))
  assert(source.includes('overdue'))
  assert(source.includes('fetchTenantLeadQualitySummary'))
  assert(source.includes('fetchTenantLeadDuplicates'))
  assert(source.includes('previewTenantLeadImport'))
  assert(source.includes('importTenantLeads'))
  assert(source.includes('qualitySummary'))
  assert(source.includes('duplicateDialog.visible'))
  assert(source.includes('duplicateDialog.selectedRule'))
  assert(source.includes('duplicateRuleOptions'))
  assert(source.includes('组合重复'))
  assert(source.includes('fetchTenantLeadDuplicates({'))
  assert(source.includes('duplicateDialog.groups'))
  assert(source.includes('duplicateDialog.merging'))
  assert(source.includes('masterLeadId'))
  assert(source.includes('mergeTenantLeads'))
  assert(source.includes('submitMergeDuplicateLeads'))
  assert(source.includes('duplicateReasonLabel'))
  assert(source.includes('手机号重复'))
  assert(source.includes('邮箱重复'))
  assert(source.includes('loadLeadDuplicates'))
  assert(source.includes('openDuplicateDialog'))
  assert(source.includes('重复原因'))
  assert(source.includes('系统会按线索名称、手机号和邮箱识别疑似重复'))
  assert(source.includes('导入清洗摘要'))
  assert(source.includes('importDialog.visible'))
  assert(source.includes('importDialog.summary'))
  assert(source.includes('submitImportLeads'))
  assert(source.includes('previewImportLeads'))
  assert(source.includes('confirmImportLeads'))
  assert(source.includes('markImportPreviewDirty'))
  assert(source.includes('skipConflictRows'))
  assert(source.includes('fieldMapping'))
  assert(source.includes('importFieldMappings'))
  assert(source.includes('recognizedFields'))
  assert(source.includes('conflictFields'))
  assert(source.includes('字段映射'))
  assert(source.includes('识别字段'))
  assert(source.includes('冲突字段'))
  assert(source.includes('skippedConflictCount'))
  assert(source.includes('跳过冲突行'))
  assert(source.includes('预览导入'))
  assert(source.includes('确认导入'))
  assert(source.includes('previewed'))
  assert(source.includes('@input="markImportPreviewDirty"'))
  assert(source.includes('CSV 表头支持 name,source,phone,email'))
  assert(source.includes('placeholder="name,source,phone,email'))
  assert(source.includes('createdCount'))
  assert(source.includes('duplicateNameCount'))
  assert(source.includes('conflictCount'))
  assert(source.includes('conflictGroups'))
  assert(source.includes('importConflictActionText'))
  assert(source.includes('skippedCount'))
  assert(source.includes('errorCount'))
  assert(source.includes('duplicateGroups'))
  assert(source.includes('sourceStats'))
  assert(source.includes('duplicateNameGroups'))
  assert(source.includes('重复线索'))
  assert(source.includes('createTenantLead'))
  assert(source.includes('updateTenantLead'))
  assert(source.includes('标记跟进中'))
  assert(source.includes('assignTenantLead'))
  assert(source.includes('batchAssignTenantLeads'))
  assert(source.includes('autoAssignTenantLeads'))
  assert(source.includes('fetchTenantLeadOwnerLoads'))
  assert(source.includes('ownerLoads'))
  assert(source.includes('成员负载'))
  assert(source.includes('pendingLeadTaskCount'))
  assert(source.includes('overdueLeadTaskCount'))
  assert(source.includes('fetchTenantLeadAssignmentHistory'))
  assert(source.includes('convertTenantLead'))
  assert(source.includes('type="selection"'))
  assert(source.includes('@selection-change="handleLeadSelectionChange"'))
  assert(source.includes('selectedLeads'))
  assert(source.includes('openBatchAssignDialog'))
  assert(source.includes('submitAutoAssignLeads'))
  assert(source.includes('自动分配'))
  assert(source.includes('@click="openCreateDialog"'))
  assert(source.includes('@click="openAssignDialog(scope.row)"'))
  assert(source.includes('@click="openConvertDialog(scope.row)"'))
  assert(source.includes('leadDialog.visible'))
  assert(source.includes('assignDialog.visible'))
  assert(source.includes('assignmentHistory'))
  assert(source.includes('批量分配'))
  assert(source.includes('convertDialog.visible'))
  assert(source.includes('saveLead'))
  assert(source.includes('leadDialog.form.phone'))
  assert(source.includes('leadDialog.form.email'))
  assert(source.includes('submitAssignLead'))
  assert(source.includes('submitBatchAssignLeads'))
  assert(source.includes('submitAutoAssignLeads'))
  assert(source.includes('submitConvertLead'))
  assert(source.includes('convertNextDialog.visible'))
  assert(source.includes('openConvertedCustomerContacts'))
  assert(source.includes('openConvertedCustomerOpportunity'))
  assert(source.includes('await this.loadLeads()'))
  assert(source.includes("nextFollowAt ? '跟进记录已保存，待办已同步'"))
})

test('线索培育工作流展示并维护 Campaign、评分、SLA 和无效原因', () => {
  const source = readProjectFile('src/views/TenantLeads.vue')

  assert(source.includes('fetchTenantCampaignOptions'))
  assert(source.includes('campaignOptions'))
  assert(source.includes('loadCampaignOptions'))
  assert(source.includes('openLeadDetail'))
  assert(source.includes('lead-detail-drawer'))
  assert(source.includes('leadDetail.visible'))
  assert(source.includes('leadDetail.lead'))
  assert(source.includes('Campaign'))
  assert(source.includes('培育阶段'))
  assert(source.includes('线索评分'))
  assert(source.includes('SLA 截止'))
  assert(source.includes('首次响应'))
  assert(source.includes('无效原因'))
  assert(source.includes('campaignId'))
  assert(source.includes('nurtureStage'))
  assert(source.includes('leadScore'))
  assert(source.includes('slaDeadlineAt'))
  assert(source.includes('firstResponseAt'))
  assert(source.includes('invalidReason'))
  assert(source.includes('nurtureStageLabel'))
  assert(source.includes('formatLeadScore'))
  assert(source.includes('isInvalidLeadStage'))
  assert(source.includes('loadCampaignOptions()'))
  assert(source.includes('campaignOptionLabel'))
  assert(source.includes('leadDialog.form.campaignId'))
  assert(source.includes('leadDialog.form.nurtureStage'))
  assert(source.includes('leadDialog.form.leadScore'))
  assert(source.includes('leadDialog.form.slaDeadlineAt'))
  assert(source.includes('leadDialog.form.firstResponseAt'))
  assert(source.includes('leadDialog.form.invalidReason'))
  assert(source.includes('saveLeadPayload'))
  assert(source.includes('openEditDialog'))
  assert(source.includes('@click="openEditDialog(scope.row)"'))
  assert(source.includes('@click="openLeadDetail(scope.row)"'))
  assert(source.includes('Campaign ID'))
  assert(source.includes('评分'))
})

test('转客户后的连续动作可跳转客户联系人和商机创建', () => {
  const leadSource = readProjectFile('src/views/TenantLeads.vue')
  const customerSource = readProjectFile('src/views/TenantCustomers.vue')
  const workbenchSource = readProjectFile('src/views/SalesWorkbench.vue')

  assert(leadSource.includes("path: '/tenant/crm/customers'"))
  assert(leadSource.includes("path: '/tenant/crm/sales-workbench'"))
  assert(leadSource.includes('createOpportunity'))
  assert(customerSource.includes('openRouteCustomerDetail'))
  assert(workbenchSource.includes('openOpportunityDialogFromRoute'))
  assert(workbenchSource.includes('query: this.$route.query'))
})
