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
    .replace(/import request from '.\/request'\r?\n\r?\n/, '')
    .replace(/export function /g, 'function ')

  const exportedNames = Array.from(source.matchAll(/function\s+([A-Za-z0-9_]+)\s*\(/g)).map(match => match[1])
  const factory = new Function('request', `${source}\nreturn { ${exportedNames.join(', ')} }`)
  return factory(request)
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
  assert.strictEqual(typeof api.createTenantCustomerContact, 'function')
  assert.strictEqual(typeof api.updateTenantCustomerContact, 'function')
  assert.strictEqual(typeof api.deleteTenantCustomerContact, 'function')
  assert.strictEqual(typeof api.exportTenantCustomerContacts, 'function')
  assert.strictEqual(typeof api.importTenantCustomerContacts, 'function')

  api.fetchTenantCustomerContacts(42)
  api.fetchTenantCustomerTimeline(42)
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
    }
  ])
})

test('客户详情弹窗提供联系人列表加载、新增、编辑和删除入口', () => {
  const source = readProjectFile('src/views/TenantCustomers.vue')

  assert(source.includes('fetchTenantCustomerContacts'))
  assert(source.includes('createTenantCustomerContact'))
  assert(source.includes('updateTenantCustomerContact'))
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
  assert(source.includes('备注'))
  assert(source.includes('customer_follow'))
  assert(source.includes('customer_score_changed'))
  assert(source.includes('customer_owner_changed'))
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
  assert(source.includes('@change="searchCustomers"'))
  assert(source.includes('priority: this.filters.priority || undefined'))
})
