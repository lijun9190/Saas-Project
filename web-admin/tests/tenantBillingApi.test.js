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
    .replace(/import request from '.\/request'\r?\n\r?\n/, '')
    .replace(/export function /g, 'function ')

  const exportedNames = Array.from(source.matchAll(/function\s+([A-Za-z0-9_]+)\s*\(/g)).map(match => match[1])
  const factory = new Function('request', `${source}\nreturn { ${exportedNames.join(', ')} }`)
  return factory(request)
}

test('创建续费订单调用租户续费订单接口且只提交支付渠道', () => {
  const calls = []
  const api = loadTenantApi({
    post(url, data) {
      calls.push({ url, data })
      return Promise.resolve({ data: { data: { orderNo: 'SO-RENEW-001' } } })
    }
  })

  api.createTenantRenewalOrder({ channel: 'wechat' })

  assert.deepStrictEqual(calls, [
    {
      url: '/api/tenant/billing/renewal-orders',
      data: { channel: 'wechat' }
    }
  ])
})
