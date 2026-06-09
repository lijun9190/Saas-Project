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

test('租户成员和部门选择器 API 不提交前端租户编号', () => {
  const calls = []
  const api = loadTenantApi({
    get(url, options) {
      calls.push({ method: 'get', url, params: options && options.params })
      return Promise.resolve({ data: { data: [] } })
    }
  })

  api.fetchTenantSelectableMembers({
    scope: 'assignable',
    departmentId: 30,
    keyword: '王',
    limit: 20,
    tenantId: 99
  })
  api.fetchTenantSelectableDepartments({
    keyword: '华东',
    limit: 20,
    tenantId: 99
  })

  assert.deepStrictEqual(calls, [
    {
      method: 'get',
      url: '/api/tenant/members/selectable',
      params: {
        scope: 'assignable',
        departmentId: 30,
        keyword: '王',
        limit: 20
      }
    },
    {
      method: 'get',
      url: '/api/tenant/departments/selectable',
      params: {
        keyword: '华东',
        limit: 20
      }
    }
  ])
})

test('CRM 对象选择器 API 编码对象类型并只提交白名单筛选参数', () => {
  const calls = []
  const api = loadTenantApi({
    get(url, options) {
      calls.push({ method: 'get', url, params: options && options.params })
      return Promise.resolve({ data: { data: [] } })
    }
  })

  api.fetchTenantCrmSelectorOptions('import/job', {
    keyword: '客户',
    customerId: 501,
    ownerUserId: 20,
    status: 'previewed',
    limit: 15,
    tenantId: 99
  })

  assert.deepStrictEqual(calls, [
    {
      method: 'get',
      url: '/api/tenant/crm/selectors/import%2Fjob',
      params: {
        keyword: '客户',
        customerId: 501,
        ownerUserId: 20,
        status: 'previewed',
        limit: 15
      }
    }
  ])
})

test('成员和部门选择器组件使用远程选择数据源', () => {
  const memberSelect = fs.readFileSync(path.resolve(__dirname, '../src/components/crm/TenantMemberSelect.vue'), 'utf8')
  const departmentSelect = fs.readFileSync(path.resolve(__dirname, '../src/components/crm/TenantDepartmentSelect.vue'), 'utf8')

  assert(memberSelect.includes('name: \'TenantMemberSelect\''))
  assert(memberSelect.includes('fetchTenantSelectableMembers'))
  assert(memberSelect.includes('remote-method="remoteSearch"'))
  assert(memberSelect.includes('scope:'))
  assert(memberSelect.includes('departmentId:'))
  assert(memberSelect.includes('this.$emit(\'input\''))
  assert(departmentSelect.includes('name: \'TenantDepartmentSelect\''))
  assert(departmentSelect.includes('fetchTenantSelectableDepartments'))
  assert(departmentSelect.includes('remote-method="remoteSearch"'))
  assert(departmentSelect.includes('this.$emit(\'input\''))
})

test('CRM 对象选择器组件使用统一对象选择数据源', () => {
  const objectSelect = fs.readFileSync(path.resolve(__dirname, '../src/components/crm/TenantCrmObjectSelect.vue'), 'utf8')

  assert(objectSelect.includes('name: \'TenantCrmObjectSelect\''))
  assert(objectSelect.includes('fetchTenantCrmSelectorOptions'))
  assert(objectSelect.includes('remote-method="remoteSearch"'))
  assert(objectSelect.includes('objectType:'))
  assert(objectSelect.includes('customerId:'))
  assert(objectSelect.includes('ownerUserId:'))
  assert(objectSelect.includes('status:'))
  assert(objectSelect.includes('this.$emit(\'input\''))
})
