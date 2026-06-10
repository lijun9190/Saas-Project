const assert = require('assert')
const fs = require('fs')
const path = require('path')
const test = require('node:test')

function readProjectFile(relativePath) {
  return fs.readFileSync(path.resolve(__dirname, '..', relativePath), 'utf8')
}

test('租户 Campaign API wrapper 覆盖查询、写入、启停且不提交 tenantId', () => {
  const source = readProjectFile('src/api/tenant.js')

  assert(source.includes('export function fetchTenantCampaigns'))
  assert(source.includes("request.get('/api/tenant/crm/campaigns'"))
  assert(source.includes('export function fetchTenantCampaignOptions'))
  assert(source.includes("request.get('/api/tenant/crm/campaigns/options'"))
  assert(source.includes('export function fetchTenantCampaignDetail'))
  assert(source.includes('`/api/tenant/crm/campaigns/${campaignId}`'))
  assert(source.includes('export function createTenantCampaign'))
  assert(source.includes("request.post('/api/tenant/crm/campaigns'"))
  assert(source.includes('export function updateTenantCampaign'))
  assert(source.includes('export function updateTenantCampaignStatus'))
  assert(source.includes('campaignCode: data.campaignCode'))
  assert(source.includes('campaignName: data.campaignName'))
  assert(source.includes('batchCode: data.batchCode || null'))
  assert(!source.includes('tenantId: data.tenantId'))
})
