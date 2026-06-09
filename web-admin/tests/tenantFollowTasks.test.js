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

test('租户跟进任务 API 封装列表、创建、完成、延期、关闭和重开接口', () => {
  const calls = []
  const api = loadTenantApi({
    get(url, options) {
      calls.push({ method: 'get', url, options })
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

  api.fetchTenantFollowTasks({ scope: 'today' })
  api.createTenantFollowTask({ title: '今日联系客户', dueAt: '2026-05-21T18:00:00' })
  api.completeTenantFollowTask(801)
  api.postponeTenantFollowTask(801, { dueAt: '2026-05-23T10:00:00' })
  api.closeTenantFollowTask(801)
  api.reopenTenantFollowTask(801)

  assert.deepStrictEqual(calls, [
    {
      method: 'get',
      url: '/api/tenant/crm/follow-tasks',
      options: { params: { scope: 'today' } }
    },
    {
      method: 'post',
      url: '/api/tenant/crm/follow-tasks',
      data: { title: '今日联系客户', dueAt: '2026-05-21T18:00:00' }
    },
    {
      method: 'patch',
      url: '/api/tenant/crm/follow-tasks/801/complete',
      data: {}
    },
    {
      method: 'patch',
      url: '/api/tenant/crm/follow-tasks/801/postpone',
      data: { dueAt: '2026-05-23T10:00:00' }
    },
    {
      method: 'patch',
      url: '/api/tenant/crm/follow-tasks/801/close',
      data: {}
    },
    {
      method: 'patch',
      url: '/api/tenant/crm/follow-tasks/801/reopen',
      data: {}
    }
  ])
})

test('销售工作台接入独立跟进任务列表与完成动作', () => {
  const source = readProjectFile('src/views/SalesWorkbench.vue')

  assert(source.includes('createTenantFollowTask'))
  assert(source.includes('fetchTenantMembers'))
  assert(source.includes('fetchTenantFollowTasks'))
  assert(source.includes('completeTenantFollowTask'))
  assert(source.includes('postponeTenantFollowTask'))
  assert(source.includes('closeTenantFollowTask'))
  assert(source.includes('reopenTenantFollowTask'))
  assert(source.includes('followTaskOwnerFilter'))
  assert(source.includes('followTaskDialog.visible'))
  assert(source.includes('postponeDialog.visible'))
  assert(source.includes('placeholder="按负责人筛选"'))
  assert(source.includes('@click="openFollowTaskDialog"'))
  assert(source.includes('@click="openPostponeDialog(task)"'))
  assert(source.includes('@click="saveFollowTask"'))
  assert(source.includes('@click="savePostponeTask"'))
  assert(source.includes('任务标题'))
  assert(source.includes('延期时间'))
  assert(source.includes('sourceType: \'manual\''))
  assert(source.includes('await createTenantFollowTask'))
  assert(source.includes('await postponeTenantFollowTask(this.postponeDialog.task.id'))
  assert(source.includes('visibleFollowTasks'))
  assert(source.includes('v-model="followTaskScope"'))
  assert(source.includes('v-model="followTaskOwnerFilter"'))
  assert(source.includes('@click="completeFollowTask(task)"'))
  assert(source.includes('fetchTenantFollowTasks(this.buildFollowTaskParams())'))
  assert(source.includes('followTaskSourceText(task)'))
  assert(source.includes('followTaskStatusText(task)'))
  assert(source.includes('followTaskSourceTagType(task)'))
  assert(source.includes('followTaskRiskTagType(task)'))
  assert(source.includes('followTaskPriorityText(task)'))
  assert(source.includes('followTaskPriorityTagType(task)'))
  assert(source.includes('followTaskPriorityReasons(task)'))
  assert(source.includes('class="compact-follow-list"'))
  assert(source.includes('followTaskPriorityText(task)'))
  assert(source.includes("followTaskScope: 'today'"))
  assert(source.includes("label: '逾期'"))
  assert(source.includes("label: '已完成'"))
})
