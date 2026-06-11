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
  const absolutePath = path.join(__dirname, '..', relativePath)
  const source = fs.readFileSync(absolutePath, 'utf8')
  if (relativePath === 'src/views/SalesWorkbench.vue') {
    const componentDir = path.join(__dirname, '..', 'src/views/sales-workbench')
    const componentSource = fs.readdirSync(componentDir)
      .filter(file => file.endsWith('.vue'))
      .map(file => fs.readFileSync(path.join(componentDir, file), 'utf8'))
      .join('\n')
    return `${source}\n${componentSource}`
  }
  if (relativePath === 'src/views/TenantLeads.vue') {
    const componentDir = path.join(__dirname, '..', 'src/views/tenant-leads')
    const componentSource = fs.readdirSync(componentDir)
      .filter(file => file.endsWith('.vue'))
      .map(file => fs.readFileSync(path.join(componentDir, file), 'utf8'))
      .join('\n')
    return `${source}\n${componentSource}`
  }
  if (relativePath === 'src/views/TenantCustomers.vue') {
    const componentDir = path.join(__dirname, '..', 'src/views/tenant-customers')
    const componentSource = fs.readdirSync(componentDir)
      .filter(file => file.endsWith('.vue'))
      .map(file => fs.readFileSync(path.join(componentDir, file), 'utf8'))
      .join('\n')
    return `${source}\n${componentSource}`
  }
  return source
}

test('销售工作台和 CRM 高频页面具备移动端优先布局', () => {
  const workbench = readProjectFile('src/views/SalesWorkbench.vue')
  const customers = readProjectFile('src/views/TenantCustomers.vue')
  const leads = readProjectFile('src/views/TenantLeads.vue')
  const opportunities = readProjectFile('src/views/TenantOpportunities.vue')

  assert(workbench.includes('@media (max-width: 720px)'))
  assert(workbench.includes('mobile-priority-strip'))
  assert(workbench.includes('compact-follow-list'))
  assert(workbench.includes('mobile-workbench-action-hub'))
  assert(workbench.includes('mobile-action-queue'))
  assert(workbench.includes('mobile-calendar-list'))
  assert(workbench.includes('mobile-template-actions'))
  assert(workbench.includes('mobile-workbench-dialog'))
  assert(workbench.includes('::v-deep .mobile-workbench-dialog'))
  assert(customers.includes('@media (max-width: 720px)'))
  assert(leads.includes('@media (max-width: 720px)'))
  assert(opportunities.includes('@media (max-width: 720px)'))
  assert(opportunities.includes('mobile-opportunity-actions'))
})

test('线索客户商机手机宽度提供卡片摘要、关键操作和移动弹窗约束', () => {
  const customers = readProjectFile('src/views/TenantCustomers.vue')
  const leads = readProjectFile('src/views/TenantLeads.vue')
  const opportunities = readProjectFile('src/views/TenantOpportunities.vue')

  assert(leads.includes('lead-table-desktop'))
  assert(leads.includes('mobile-lead-list'))
  assert(leads.includes('mobile-lead-card'))
  assert(leads.includes('mobile-lead-bottom-actions'))
  assert(leads.includes('mobile-lead-dialog'))
  assert(leads.includes('::v-deep .mobile-lead-dialog'))

  assert(customers.includes('customer-table-desktop'))
  assert(customers.includes('mobile-customer-list'))
  assert(customers.includes('mobile-customer-card'))
  assert(customers.includes('mobile-customer-bottom-actions'))
  assert(customers.includes('mobile-customer-dialog'))
  assert(customers.includes('::v-deep .mobile-customer-dialog'))

  assert(opportunities.includes('opportunity-table-desktop'))
  assert(opportunities.includes('mobile-opportunity-list'))
  assert(opportunities.includes('mobile-opportunity-card'))
  assert(opportunities.includes('mobile-opportunity-bottom-actions'))
  assert(opportunities.includes('mobile-opportunity-dialog'))
  assert(opportunities.includes('::v-deep .mobile-opportunity-dialog'))
})

test('拜访快捷跟进活动模板和对象时间线具备手机操作区', () => {
  const customers = readProjectFile('src/views/TenantCustomers.vue')
  const leads = readProjectFile('src/views/TenantLeads.vue')
  const opportunities = readProjectFile('src/views/TenantOpportunities.vue')
  const workbench = readProjectFile('src/views/SalesWorkbench.vue')

  assert(workbench.includes('mobile-visit-card'))
  assert(workbench.includes('mobile-follow-task-dialog'))
  assert(workbench.includes('mobile-template-create-dialog'))
  assert(workbench.includes('mobile-repeat-task-dialog'))
  assert(workbench.includes('mobile-repeat-preview-list'))

  assert(leads.includes('mobile-follow-dialog-body'))
  assert(leads.includes('mobile-follow-form-actions'))
  assert(opportunities.includes('mobile-quick-follow-dialog'))
  assert(opportunities.includes('mobile-opportunity-follow-form'))

  assert(customers.includes('mobile-visit-plan-actions'))
  assert(customers.includes('mobile-visit-checkin-actions'))
  assert(customers.includes('mobile-customer-timeline-panel'))
  assert(customers.includes('mobile-customer-follow-actions'))
  assert(customers.includes('.mobile-visit-plan-actions'))
})

test('移动草稿和重试提示在手机宽度下不遮挡关键操作', () => {
  const customers = readProjectFile('src/views/TenantCustomers.vue')
  const leads = readProjectFile('src/views/TenantLeads.vue')
  const opportunities = readProjectFile('src/views/TenantOpportunities.vue')
  const workbench = readProjectFile('src/views/SalesWorkbench.vue')

  assert(leads.includes('mobile-draft-alert'))
  assert(customers.includes('mobile-draft-alert'))
  assert(opportunities.includes('mobile-draft-alert'))

  assert(leads.includes('mobile-draft-footer-actions'))
  assert(customers.includes('mobile-draft-footer-actions'))
  assert(opportunities.includes('mobile-draft-footer-actions'))

  assert(leads.includes('.mobile-safe-break'))
  assert(customers.includes('.mobile-safe-break'))
  assert(opportunities.includes('.mobile-safe-break'))

  assert(workbench.includes('max-height: 68vh'))
  assert(leads.includes('max-height: 68vh'))
  assert(customers.includes('max-height: 68vh'))
  assert(opportunities.includes('max-height: 68vh'))
})
