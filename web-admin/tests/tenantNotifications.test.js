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

test('通知中心提供路由、菜单和 API 封装', () => {
  const apiSource = readProjectFile('src/api/tenant.js')
  const routerSource = readProjectFile('src/router/index.js')
  const appSource = readProjectFile('src/App.vue')

  assert(apiSource.includes('fetchTenantNotifications'))
  assert(apiSource.includes('/api/tenant/notifications'))
  assert(apiSource.includes('markTenantNotificationRead'))
  assert(routerSource.includes("import TenantNotifications from '../views/TenantNotifications.vue'"))
  assert(routerSource.includes("path: '/tenant/notifications'"))
  assert(appSource.includes("path: '/tenant/notifications'"))
  assert(appSource.includes("label: '通知中心'"))
})

test('通知中心页面展示未读数、通知列表和标记已读入口', () => {
  const source = readProjectFile('src/views/TenantNotifications.vue')

  assert(source.includes('unreadCount'))
  assert(source.includes('fetchTenantNotifications'))
  assert(source.includes('markTenantNotificationRead'))
  assert(source.includes('标记已读'))
  assert(source.includes('openNotificationSource'))
  assert(source.includes('sourceType'))
})

test('销售工作台展示每日待办摘要入口', () => {
  const apiSource = readProjectFile('src/api/tenant.js')
  const source = readProjectFile('src/views/SalesWorkbench.vue')

  assert(apiSource.includes('fetchTenantNotificationDigest'))
  assert(apiSource.includes('/api/tenant/crm/notification-digest'))
  assert(source.includes('notificationDigest'))
  assert(source.includes('每日待办摘要'))
  assert(source.includes('todayTaskCount'))
  assert(source.includes('openNotificationsPage'))
})
