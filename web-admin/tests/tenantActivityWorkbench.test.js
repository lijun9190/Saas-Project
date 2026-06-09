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

test('租户活动工作台 API 封装行动队列和站内日历接口', () => {
  const calls = []
  const api = loadTenantApi({
    get(url, options) {
      calls.push({ method: 'get', url, options })
      return Promise.resolve({ data: { data: [] } })
    },
    post(url, data) {
      calls.push({ method: 'post', url, data })
      return Promise.resolve({ data: { data: {} } })
    },
    patch() {},
    delete() {}
  })

  api.fetchTenantActivityActionQueue()
  api.fetchTenantActivityCalendar({
    startDate: '2026-06-09',
    endDate: '2026-06-16',
    ownerUserId: 10
  })
  api.fetchTenantActivityTemplates()
  api.createTenantActivityFromTemplate('meeting', {
    objectType: 'customer',
    objectId: 501,
    ownerUserId: 10,
    dueAt: '2026-06-10T09:30:00'
  })
  api.previewTenantActivityRepeat('quote_confirmation', {
    objectType: 'opportunity',
    objectId: 901,
    ownerUserId: 10,
    repeatType: 'weekly',
    startDate: '2026-06-09',
    occurrences: 3,
    dueTime: '09:30'
  })
  api.generateTenantActivityRepeat('renewal_reminder', {
    objectType: 'customer',
    objectId: 501,
    ownerUserId: 10,
    repeatType: 'monthly',
    startDate: '2026-06-09',
    occurrences: 2,
    dueTime: '10:00'
  })

  assert.deepStrictEqual(calls, [
    {
      method: 'get',
      url: '/api/tenant/crm/activities/action-queue',
      options: undefined
    },
    {
      method: 'get',
      url: '/api/tenant/crm/activities/calendar',
      options: {
        params: {
          startDate: '2026-06-09',
          endDate: '2026-06-16',
          ownerUserId: 10
        }
      }
    },
    {
      method: 'get',
      url: '/api/tenant/crm/activities/templates',
      options: undefined
    },
    {
      method: 'post',
      url: '/api/tenant/crm/activities/templates/meeting/create',
      data: {
        objectType: 'customer',
        objectId: 501,
        ownerUserId: 10,
        dueAt: '2026-06-10T09:30:00'
      }
    },
    {
      method: 'post',
      url: '/api/tenant/crm/activities/templates/quote_confirmation/repeat-preview',
      data: {
        objectType: 'opportunity',
        objectId: 901,
        ownerUserId: 10,
        repeatType: 'weekly',
        startDate: '2026-06-09',
        occurrences: 3,
        dueTime: '09:30'
      }
    },
    {
      method: 'post',
      url: '/api/tenant/crm/activities/templates/renewal_reminder/repeat-generate',
      data: {
        objectType: 'customer',
        objectId: 501,
        ownerUserId: 10,
        repeatType: 'monthly',
        startDate: '2026-06-09',
        occurrences: 2,
        dueTime: '10:00'
      }
    }
  ])
})

test('销售工作台渲染统一行动队列和站内日历', () => {
  const source = readProjectFile('src/views/SalesWorkbench.vue')

  assert(source.includes('fetchTenantActivityActionQueue'))
  assert(source.includes('fetchTenantActivityCalendar'))
  assert(source.includes('activityQueue'))
  assert(source.includes('activityCalendarEvents'))
  assert(source.includes('loadActivityQueue'))
  assert(source.includes('loadActivityCalendar'))
  assert(source.includes('visibleActivityCalendarEvents'))
  assert(source.includes('统一行动队列'))
  assert(source.includes('站内日历'))
  assert(source.includes('活动模板'))
  assert(source.includes('模板快速创建'))
  assert(source.includes('重复任务'))
  assert(source.includes('逾期活动'))
  assert(source.includes('未来日程'))
  assert(source.includes('actionQueueGroup'))
  assert(source.includes('activityCalendarDate'))
  assert(source.includes('el-empty v-else description="暂无站内日历"'))
  assert(source.includes('el-empty v-else description="暂无活动模板"'))
  assert(source.includes('loadActivityTemplates'))
  assert(source.includes('activityTemplates'))
  assert(source.includes('templateQuickCreate'))
  assert(source.includes('repeatTaskDialog'))
  assert(source.includes('generateTemplateRepeatTasks'))
  assert(source.includes('repeatType'))
  assert(source.includes('startDate'))
  assert(source.includes('occurrences'))
  assert(source.includes('dueTime'))
})
