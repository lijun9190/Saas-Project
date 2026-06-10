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

test('租户 API 提供开发者设置、API Key、Webhook 和调用审计入口', () => {
  const apiSource = readProjectFile('src/api/tenant.js')

  assert(apiSource.includes('fetchTenantApiKeys'))
  assert(apiSource.includes('createTenantApiKey'))
  assert(apiSource.includes('updateTenantApiKeyScope'))
  assert(apiSource.includes('fetchTenantApiUsageLogs'))
  assert(apiSource.includes('fetchTenantWebhookSubscriptions'))
  assert(apiSource.includes('createTenantWebhookSubscription'))
  assert(apiSource.includes('/developer/api-keys'))
  assert(apiSource.includes('/developer/api-usage'))
  assert(apiSource.includes('/developer/webhooks'))
})

test('租户设置页展示开发者设置能力', () => {
  const settings = readProjectFile('src/views/TenantSettings.vue')

  assert(settings.includes('开发者设置'))
  assert(settings.includes('API Key'))
  assert(settings.includes('Webhook'))
  assert(settings.includes('调用审计'))
})
