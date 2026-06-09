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
  if (relativePath === 'src/views/TenantCustomers.vue') {
    const componentDir = path.join(__dirname, '..', 'src/views/tenant-customers')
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

test('租户客户联系人 API 调用后端客户联系人接口', () => {
  const calls = []
  const api = loadTenantApi({
    get(url) {
      calls.push({ method: 'get', url })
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
    delete(url) {
      calls.push({ method: 'delete', url })
      return Promise.resolve({ data: { data: {} } })
    }
  })

  assert.strictEqual(typeof api.fetchTenantCustomerContacts, 'function')
  assert.strictEqual(typeof api.fetchTenantCustomerTimeline, 'function')
  assert.strictEqual(typeof api.fetchTenantCustomerCommunications, 'function')
  assert.strictEqual(typeof api.createTenantCustomerCommunication, 'function')
  assert.strictEqual(typeof api.createTenantCustomerContact, 'function')
  assert.strictEqual(typeof api.updateTenantCustomerContact, 'function')
  assert.strictEqual(typeof api.transferTenantCustomer, 'function')
  assert.strictEqual(typeof api.fetchTenantCustomerBusinessRecords, 'function')
  assert.strictEqual(typeof api.createTenantCustomerBusinessRecord, 'function')
  assert.strictEqual(typeof api.deleteTenantCustomerContact, 'function')
  assert.strictEqual(typeof api.exportTenantCustomerContacts, 'function')
  assert.strictEqual(typeof api.importTenantCustomerContacts, 'function')
  assert.strictEqual(typeof api.fetchTenantCustomerDuplicates, 'function')
  assert.strictEqual(typeof api.mergeTenantCustomers, 'function')

  api.fetchTenantCustomerContacts(42)
  api.fetchTenantCustomerTimeline(42)
  api.fetchTenantCustomerCommunications(42)
  api.createTenantCustomerCommunication(42, {
    communicationType: 'phone',
    content: '电话确认预算',
    communicatedAt: '2026-05-30T10:30:00'
  })
  api.exportTenantCustomerContacts(42)
  api.importTenantCustomerContacts(42, 'name,title,phone,email,primary\n张三,采购经理,13800000000,zhangsan@example.com,true')
  api.createTenantCustomerContact(42, {
    name: '张三',
    title: '采购经理',
    phone: '13800000000',
    email: 'zhangsan@example.com',
    primaryContact: true
  })
  api.updateTenantCustomerContact(42, 99, {
    name: '李四',
    title: '财务经理',
    phone: '13900000000',
    email: 'lisi@example.com',
    primaryContact: false
  })
  api.deleteTenantCustomerContact(42, 99)
  api.fetchTenantCustomerDuplicates({ duplicateRule: 'phone' })
  api.mergeTenantCustomers({
    masterCustomerId: 42,
    mergedCustomerIds: [43],
    duplicateType: 'phone'
  })

  assert.deepStrictEqual(calls, [
    {
      method: 'get',
      url: '/api/tenant/crm/customers/42/contacts'
    },
    {
      method: 'get',
      url: '/api/tenant/crm/customers/42/timeline'
    },
    {
      method: 'get',
      url: '/api/tenant/crm/customers/42/communications'
    },
    {
      method: 'post',
      url: '/api/tenant/crm/customers/42/communications',
      data: {
        communicationType: 'phone',
        content: '电话确认预算',
        communicatedAt: '2026-05-30T10:30:00'
      }
    },
    {
      method: 'get',
      url: '/api/tenant/crm/customers/42/contacts/export'
    },
    {
      method: 'post',
      url: '/api/tenant/crm/customers/42/contacts/import',
      data: {
        content: 'name,title,phone,email,primary\n张三,采购经理,13800000000,zhangsan@example.com,true'
      }
    },
    {
      method: 'post',
      url: '/api/tenant/crm/customers/42/contacts',
      data: {
        name: '张三',
        title: '采购经理',
        phone: '13800000000',
        email: 'zhangsan@example.com',
        primary: true
      }
    },
    {
      method: 'patch',
      url: '/api/tenant/crm/customers/42/contacts/99',
      data: {
        name: '李四',
        title: '财务经理',
        phone: '13900000000',
        email: 'lisi@example.com',
        primary: false
      }
    },
    {
      method: 'delete',
      url: '/api/tenant/crm/customers/42/contacts/99'
    },
    {
      method: 'get',
      url: '/api/tenant/crm/customers/duplicates'
    },
    {
      method: 'post',
      url: '/api/tenant/crm/customers/merge',
      data: {
        masterCustomerId: 42,
        mergedCustomerIds: [43],
        duplicateType: 'phone'
      }
    }
  ])
})

test('客户详情弹窗提供联系人列表加载、新增、编辑和删除入口', () => {
  const source = readProjectFile('src/views/TenantCustomers.vue')

  assert(source.includes('fetchTenantCustomerContacts'))
  assert(source.includes('createTenantCustomerContact'))
  assert(source.includes('updateTenantCustomerContact'))
  assert(source.includes('transferTenantCustomer'))
  assert(source.includes('transferDialogVisible'))
  assert(source.includes('openTransferDialog'))
  assert(source.includes('submitTransferCustomer'))
  assert(source.includes('客户转移'))
  assert(source.includes('fetchTenantCustomerBusinessRecords'))
  assert(source.includes('createTenantCustomerBusinessRecord'))
  assert(source.includes('businessRecordForm'))
  assert(source.includes('客户业务记录'))
  assert(source.includes('saveBusinessRecord'))
  assert(source.includes('deleteTenantCustomerContact'))
  assert(source.includes('exportTenantCustomerContacts'))
  assert(source.includes('importTenantCustomerContacts'))
  assert(source.includes('v-loading="contactsLoading"'))
  assert(source.includes(':loading="exportingContacts"'))
  assert(source.includes(':loading="importingContacts"'))
  assert(source.includes('contactImportError'))
  assert(source.includes('contactCsvFileInput'))
  assert(source.includes('contactForm.name'))
  assert(source.includes('primaryContact'))
  assert(source.includes('decisionRole'))
  assert(source.includes('decisionRelation'))
  assert(source.includes('influenceLevel'))
  assert(source.includes('keyContact'))
  assert(source.includes('决策链'))
  assert(source.includes('关键联系人'))
  assert(source.includes(':loading="savingContact"'))
  assert(source.includes(':loading="deletingContactId === scope.row.id"'))
  assert(source.includes('loadCustomerContacts'))
  assert(source.includes('exportContacts'))
  assert(source.includes('triggerContactCsvImport'))
  assert(source.includes('importContactsCsv'))
  assert(source.includes('saveContact'))
  assert(source.includes('editContact'))
  assert(source.includes('deleteContact'))
  assert(source.includes('editingContactId'))
  assert(source.includes('联系人姓名'))
  assert(source.includes('编辑'))
  assert(source.includes('删除'))
})

test('客户详情弹窗展示客户时间线并处理加载和空状态', () => {
  const source = readProjectFile('src/views/TenantCustomers.vue')

  assert(source.includes('fetchTenantCustomerTimeline'))
  assert(source.includes('customerTimeline'))
  assert(source.includes('timelineLoading'))
  assert(source.includes('loadCustomerTimeline'))
  assert(source.includes('客户时间线'))
  assert(source.includes('el-timeline'))
  assert(source.includes('timelineItemType'))
  assert(source.includes('formatTimelineTime'))
  assert(source.includes('暂无客户动态'))
  assert(source.includes('时间线加载失败'))
})

test('客户详情弹窗展示客户 360 聚合视图', () => {
  const source = readProjectFile('src/views/TenantCustomers.vue')

  assert(source.includes('客户 360'))
  assert(source.includes('customer360Summary'))
  assert(source.includes('sourceLead'))
  assert(source.includes('customerDetail.contacts'))
  assert(source.includes('customerDetail.notes'))
  assert(source.includes('customerDetail.followTasks'))
  assert(source.includes('customerDetail.opportunities'))
  assert(source.includes('customerDetail.ownerHistories'))
  assert(source.includes('customerDetail.attachments'))
  assert(source.includes('customerDetail.tags'))
  assert(source.includes('customerDetail.contracts'))
  assert(source.includes('openOpportunityAmountCent'))
  assert(source.includes('quickFollowDialogVisible'))
  assert(source.includes('quickOpportunityDialogVisible'))
  assert(source.includes('openQuickFollowDialog'))
  assert(source.includes('openQuickOpportunityDialog'))
})

test('客户详情弹窗支持新增客户沟通记录', () => {
  const source = readProjectFile('src/views/TenantCustomers.vue')

  assert(source.includes('客户沟通'))
  assert(source.includes('customerCommunications'))
  assert(source.includes('communicationForm'))
  assert(source.includes('communicationTypeOptions'))
  assert(source.includes('fetchTenantCustomerCommunications'))
  assert(source.includes('createTenantCustomerCommunication'))
  assert(source.includes('loadCustomerCommunications'))
  assert(source.includes('saveCommunication'))
  assert(source.includes('customer_communication'))
})

test('客户详情时间线支持事件类型筛选并覆盖新增事件类型', () => {
  const source = readProjectFile('src/views/TenantCustomers.vue')

  assert(source.includes('timelineTypeFilter'))
  assert(source.includes('timelineTypeOptions'))
  assert(source.includes('filteredCustomerTimeline'))
  assert(source.includes('timelineEventGroup'))
  assert(source.includes('全部'))
  assert(source.includes('资料'))
  assert(source.includes('联系人'))
  assert(source.includes('跟进'))
  assert(source.includes('商机'))
  assert(source.includes('评分'))
  assert(source.includes('负责人'))
  assert(source.includes('合并'))
  assert(source.includes('备注'))
  assert(source.includes('customer_follow'))
  assert(source.includes('customer_score_changed'))
  assert(source.includes('customer_owner_changed'))
  assert(source.includes('customer_lifecycle_changed'))
  assert(source.includes('customer_merged'))
  assert(source.includes('customer_note'))
  assert(source.includes('opportunity_stage_changed'))
})

test('客户列表展示客户活跃度和未跟进天数', () => {
  const source = readProjectFile('src/views/TenantCustomers.vue')

  assert(source.includes('label="活跃度"'))
  assert(source.includes('label="未跟进天数"'))
  assert(source.includes('customerActivityStatusLabel'))
  assert(source.includes('customerActivityStatusTagType'))
  assert(source.includes('近期跟进'))
  assert(source.includes('长期未跟进'))
  assert(source.includes('暂无跟进'))
  assert(source.includes('row.unfollowedDays'))
})

test('客户列表支持展示和维护客户优先级', () => {
  const source = readProjectFile('src/views/TenantCustomers.vue')

  assert(source.includes('prop="priority"'))
  assert(source.includes('customerPriorityOptions'))
  assert(source.includes('customerForm.priority'))
  assert(source.includes('priority: this.customerForm.priority'))
  assert(source.includes('customerPriorityLabel'))
  assert(source.includes('customerPriorityTagType'))
  assert(source.includes('priorityName'))
  assert(source.includes('高优先级'))
  assert(source.includes('重点客户'))
})

test('客户列表展示客户评分和评分等级', () => {
  const source = readProjectFile('src/views/TenantCustomers.vue')

  assert(source.includes('客户评分'))
  assert(source.includes('customerScore'))
  assert(source.includes('customerScoreLevel'))
  assert(source.includes('customerScoreTagType'))
})

test('客户列表展示客户评分构成解释', () => {
  const source = readProjectFile('src/views/TenantCustomers.vue')

  assert(source.includes('评分构成'))
  assert(source.includes('customerScoreFactors'))
  assert(source.includes('customerScoreFactorText'))
  assert(source.includes('open_opportunity_amount'))
})

test('客户列表支持按客户优先级筛选', () => {
  const source = readProjectFile('src/views/TenantCustomers.vue')

  assert(source.includes('filters.priority'))
  assert(source.includes('placeholder="客户优先级"'))
  assert(source.includes('@change="$emit(\'search\')"'))
  assert(source.includes('priority: this.filters.priority || undefined'))
})

test('客户列表、详情和表单支持维护客户画像字段', () => {
  const source = readProjectFile('src/views/TenantCustomers.vue')

  assert(source.includes('label="行业"'))
  assert(source.includes('label="地区"'))
  assert(source.includes('label="规模"'))
  assert(source.includes('label="客户类型"'))
  assert(source.includes('label="生命周期"'))
  assert(source.includes('label="客户来源"'))
  assert(source.includes('label="最近成交"'))
  assert(source.includes('label="健康状态"'))
  assert(source.includes('customerForm.industry'))
  assert(source.includes('customerForm.lifecycleStage'))
  assert(source.includes('customerForm.lastDealAt'))
  assert(source.includes('industry: this.customerForm.industry'))
  assert(source.includes('customerProfileSummary'))
})

test('客户列表支持重复客户识别和合并入口', () => {
  const source = readProjectFile('src/views/TenantCustomers.vue')

  assert(source.includes('fetchTenantCustomerDuplicates'))
  assert(source.includes('mergeTenantCustomers'))
  assert(source.includes('duplicateCustomerDialogVisible'))
  assert(source.includes('loadDuplicateCustomers'))
  assert(source.includes('submitMergeCustomerGroup'))
  assert(source.includes('疑似重复客户'))
  assert(source.includes('合并重复客户'))
  assert(source.includes('duplicateCustomerRule'))
  assert(source.includes('name_phone'))
  assert(source.includes('name_email'))
})
