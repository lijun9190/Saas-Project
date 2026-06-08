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

function loadPlanLimitUtils() {
  const sourcePath = path.resolve(__dirname, '../src/utils/planLimitMessages.js')
  const source = fs.readFileSync(sourcePath, 'utf8')
    .replace(/export function /g, 'function ')
  const exportedNames = Array.from(source.matchAll(/function\s+([A-Za-z0-9_]+)\s*\(/g)).map(match => match[1])
  const factory = new Function(`${source}\nreturn { ${exportedNames.join(', ')} }`)
  return factory()
}

test('商业权益错误使用稳定 code 和升级建议生成提示', () => {
  const { buildPlanLimitMessageFromError } = loadPlanLimitUtils()
  const message = buildPlanLimitMessageFromError({
    response: {
      data: {
        code: 4601,
        message: '报表导出未在当前套餐开通，请升级套餐后使用。',
        data: {
          errorCode: 'COMMERCIAL_FEATURE_DISABLED',
          featureCode: 'report.export',
          moduleName: '报表导出',
          upgradeSuggestion: '请升级套餐以开通报表导出。'
        }
      }
    }
  }, '导出失败')

  assert.strictEqual(message, '报表导出未在当前套餐开通，请升级套餐后使用。 请升级套餐以开通报表导出。')
})

test('按钮权限工具按商业权益过滤导出导入审批和附件按钮', () => {
  const { canUseButton } = require('../src/utils/buttonPermissions')
  const buttonPermissions = {
    crm: ['crm.customer.export', 'crm.import.upload', 'crm.approval.approve', 'crm.attachment.delete']
  }
  const commercialEntitlements = {
    enabledFeatureCodes: ['data.import', 'files.enabled']
  }

  assert.strictEqual(canUseButton(buttonPermissions, 'crm.import.upload', [], commercialEntitlements), true)
  assert.strictEqual(canUseButton(buttonPermissions, 'crm.attachment.delete', [], commercialEntitlements), true)
  assert.strictEqual(canUseButton(buttonPermissions, 'crm.customer.export', [], commercialEntitlements), false)
  assert.strictEqual(canUseButton(buttonPermissions, 'crm.approval.approve', [], commercialEntitlements), false)
})

test('租户菜单和权限摘要接入商业功能权益', () => {
  const appSource = readProjectFile('src/App.vue')
  const storeSource = readProjectFile('src/store/index.js')

  assert(appSource.includes("entitlement: 'automation.enabled'"))
  assert(appSource.includes("entitlement: 'data.import'"))
  assert(appSource.includes("entitlement: 'customer.success'"))
  assert(appSource.includes("entitlement: 'report.export'"))
  assert(appSource.includes('hasTenantCommercialEntitlement'))
  assert(appSource.includes('setTenantCommercialEntitlements'))
  assert(storeSource.includes('tenantCommercialEntitlements'))
})
