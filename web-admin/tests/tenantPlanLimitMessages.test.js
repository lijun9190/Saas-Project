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

test('套餐限制工具把后端容量和高级能力错误转换为升级提示', () => {
  const { buildPlanLimitMessage, extractApiErrorMessage, isPlanLimitMessage } = loadPlanLimitUtils()

  const cases = [
    ['线索容量已达套餐上限', '线索容量已达当前套餐上限，请升级套餐后继续新增线索。'],
    ['客户容量已达套餐上限', '客户容量已达当前套餐上限，请升级套餐后继续新增客户。'],
    ['本月导出次数已用完', '本月导出次数已用完，请升级套餐或下月再导出。'],
    ['当前套餐未开通高级报表', '当前套餐未开通高级报表，请升级到专业版后查看老板看板。'],
    ['自动化规则数量已达套餐上限', '自动化规则数量已达当前套餐上限，请升级套餐后继续创建规则。']
  ]

  cases.forEach(([rawMessage, expected]) => {
    assert.strictEqual(isPlanLimitMessage(rawMessage), true)
    assert.strictEqual(buildPlanLimitMessage(rawMessage), expected)
  })
  assert.strictEqual(isPlanLimitMessage('SQL error'), false)
  assert.strictEqual(buildPlanLimitMessage('未知错误', '保存失败'), '未知错误')
  assert.strictEqual(buildPlanLimitMessage('', '保存失败'), '保存失败')
  assert.strictEqual(extractApiErrorMessage({ response: { data: { message: '客户容量已达套餐上限' } } }), '客户容量已达套餐上限')
})

test('CRM 页面接入套餐限制提示工具处理新增导入导出和老板看板错误', () => {
  const leadsSource = readProjectFile('src/views/TenantLeads.vue')
  const customersSource = readProjectFile('src/views/TenantCustomers.vue')
  const workbenchSource = readProjectFile('src/views/SalesWorkbench.vue')
  const opportunitiesSource = readProjectFile('src/views/TenantOpportunities.vue')
  const teamReportsSource = readProjectFile('src/views/TenantTeamReports.vue')

  assert(leadsSource.includes("from '../utils/planLimitMessages'"))
  assert(leadsSource.includes("this.showPlanLimitError(error, '线索新增失败')"))
  assert(leadsSource.includes("this.showPlanLimitError(error, '线索导入失败，请检查 CSV 内容')"))
  assert(leadsSource.includes("this.showPlanLimitError(error, '线索导出失败')"))
  assert(leadsSource.includes("this.showPlanLimitError(error, '线索转客户失败')"))

  assert(customersSource.includes("from '../utils/planLimitMessages'"))
  assert(customersSource.includes("this.showPlanLimitError(error, this.editingCustomerId ? '客户更新失败' : '客户新增失败')"))
  assert(customersSource.includes("this.showPlanLimitError(error, '客户导出失败')"))
  assert(customersSource.includes("this.showPlanLimitError(error, '联系人导出失败')"))
  assert(customersSource.includes("this.showPlanLimitError(error, this.editingContactId ? '联系人更新失败' : '联系人新增失败')"))

  assert(workbenchSource.includes("from '../utils/planLimitMessages'"))
  assert(workbenchSource.includes("this.showPlanLimitError(error, '销售工作台加载失败')"))
  assert(workbenchSource.includes("this.showPlanLimitError(error, '跟进任务创建失败')"))
  assert(opportunitiesSource.includes("this.showPlanLimitError(error, '商机创建失败')"))
  assert(teamReportsSource.includes('professionalLimited = true'))
  assert(teamReportsSource.includes('fetchTenantBossDashboardSummary'))
})
