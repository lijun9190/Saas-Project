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

function readDoc(relativePath) {
  return fs.readFileSync(path.join(__dirname, '..', '..', relativePath), 'utf8')
}

test('真实 CRM 风险登记表保留风险、触发信号和处置口径', () => {
  const riskRegister = readDoc('docs/real-crm-risk-register.md')

  assert(riskRegister.includes('租户隔离'))
  assert(riskRegister.includes('数据范围'))
  assert(riskRegister.includes('审计'))
  assert(riskRegister.includes('导入'))
  assert(riskRegister.includes('审批绕过'))
  assert(riskRegister.includes('工单 SLA'))
  assert(riskRegister.includes('开放 API 越权'))
  assert(riskRegister.includes('自定义报表注入'))
  assert(riskRegister.includes('移动外勤定位误用'))
  assert(riskRegister.includes('自动化误触发'))
  assert(riskRegister.includes('移动端'))
  assert(riskRegister.includes('自动化越权分配'))
  assert(riskRegister.includes('自动化敏感日志'))
  assert(riskRegister.includes('规则编码、动作类型、对象类型、对象 ID 和目标用户'))
  assert(riskRegister.includes('本地文件路径泄露'))
  assert(riskRegister.includes('路径穿越'))
  assert(riskRegister.includes('越权下载'))
  assert(riskRegister.includes('容量失控'))
  assert(riskRegister.includes('物理删除误删'))
  assert(riskRegister.includes('健康分误判'))
  assert(riskRegister.includes('续约重复提醒'))
  assert(riskRegister.includes('越权查看客户风险'))
  assert(riskRegister.includes('风险金额口径不一致'))
  assert(riskRegister.includes('自动化重复创建待办'))
  assert(riskRegister.includes('跨部门越权'))
  assert(riskRegister.includes('协作权限扩散'))
  assert(riskRegister.includes('客户转移争议'))
  assert(riskRegister.includes('公海误回收'))
  assert(riskRegister.includes('动作权限遗漏'))
  assert(riskRegister.includes('JWT 会话未主动失效'))
  assert(riskRegister.includes('客户备注误删不可恢复'))
  assert(riskRegister.includes('动态查询字段绕过'))
  assert(riskRegister.includes('前端大组件拆分回归'))
  ;['配置越权', '跨租户配置污染', '字段配置绕过权限', '编号重复', '阶段停用破坏流程', '初始化覆盖已有配置', '恢复默认值误操作'].forEach(keyword => {
    assert(riskRegister.includes(keyword))
  })
  ;['动作权限', '审计', '白名单', '幂等初始化', '恢复确认'].forEach(keyword => {
    assert(riskRegister.includes(keyword))
  })
  assert(riskRegister.includes('本轮只使用本地存储'))
  assert(riskRegister.includes('触发信号'))
  assert(riskRegister.includes('处置动作'))
  assert(riskRegister.includes('No-Go'))
  assert(riskRegister.includes('Conditional Go'))
  assert(riskRegister.includes('后续优化'))
  assert(riskRegister.includes('真实外部沟通系统暂缓'))
  ;['越权导出', '导出敏感字段', '跨租户统计', '金额口径不一致', '动态维度 SQL 注入', '保存视图越权共享', '目标达成率误导'].forEach(keyword => {
    assert(riskRegister.includes(keyword))
  })
  ;['导出审计', '字段脱敏', '动作权限', '指标口径测试'].forEach(keyword => {
    assert(riskRegister.includes(keyword))
  })
  assert(riskRegister.includes('影响'))
  assert(riskRegister.includes('触发场景'))
  assert(riskRegister.includes('缓解措施'))
  assert(riskRegister.includes('验收方式'))
  assert(riskRegister.includes('租户业务配置中心与自助初始化闭环风险'))
})

test('真实 CRM 风险登记表记录本轮评审修复的触发条件和回归验证', () => {
  const riskRegister = readDoc('docs/real-crm-risk-register.md')

  assert(riskRegister.includes('旧 JWT 在密码、角色或状态变更后仍可访问'))
  assert(riskRegister.includes('客户详情或时间线展示已软删除备注'))
  assert(riskRegister.includes('任意排序字段、报表维度或收入聚合维度'))
  assert(riskRegister.includes('路由懒加载后登录跳转、租户空间或关键 CRM 页面不可访问'))
  assert(riskRegister.includes('JwtAuthenticationFilterTest'))
  assert(riskRegister.includes('TenantCustomerNoteCommandServiceTest'))
  assert(riskRegister.includes('PlatformMetricsAggregationServiceTest'))
  assert(riskRegister.includes('tenantCustomers.test.js'))
})

test('真实 CRM 风险登记表覆盖平台租户运营后台关键风险和门禁', () => {
  const riskRegister = readDoc('docs/real-crm-risk-register.md')

  ;[
    '平台越权查看租户明细',
    '健康度误判',
    '交付状态误操作',
    '暂停归档误用',
    '运营备注泄露敏感信息',
    '检查清单误报风险'
  ].forEach(keyword => {
    assert(riskRegister.includes(keyword))
  })
  ;['影响', '触发场景', '缓解措施', '验收方式'].forEach(keyword => {
    assert(riskRegister.includes(keyword))
  })
  assert(riskRegister.includes('平台侧只看聚合数据'))
  assert(riskRegister.includes('操作审计'))
  assert(riskRegister.includes('状态流转原因'))
  assert(riskRegister.includes('备注脱敏'))
  assert(riskRegister.includes('PlatformTenantOpsNoteServiceTest'))
  assert(riskRegister.includes('PlatformTenantLifecycleServiceTest'))
  assert(riskRegister.includes('platformTenantOpsNotes.test.js'))
})

test('真实 CRM 风险登记表覆盖平台安全运维关键风险和验收方式', () => {
  const riskRegister = readDoc('docs/real-crm-risk-register.md')

  ;[
    '健康检查泄露敏感配置',
    '异常事件保存堆栈',
    '平台越权查看租户明细',
    '容量误报',
    '风险摘要误判',
    '外部告警暂缓风险'
  ].forEach(keyword => {
    assert(riskRegister.includes(keyword))
  })
  ;['影响', '触发场景', '缓解措施', '验收方式'].forEach(keyword => {
    assert(riskRegister.includes(keyword))
  })
  assert(riskRegister.includes('平台安全运维页面'))
  assert(riskRegister.includes('只读汇总'))
  assert(riskRegister.includes('系统健康'))
  assert(riskRegister.includes('活动异常事件'))
  assert(riskRegister.includes('容量限额'))
  assert(riskRegister.includes('安全运营摘要'))
  assert(riskRegister.includes('外部 APM、外部告警、真实自动备份、生产部署或系统级计划任务'))
  assert(riskRegister.includes('PlatformSystemHealthServiceTest'))
  assert(riskRegister.includes('PlatformOpsEventServiceTest'))
  assert(riskRegister.includes('PlatformOpsCapacityServiceTest'))
  assert(riskRegister.includes('PlatformSecurityOpsSummaryServiceTest'))
  assert(riskRegister.includes('platformSecurityOps.test.js'))
})

test('真实 CRM 风险登记表覆盖导入治理风险和审计门禁', () => {
  const riskRegister = readDoc('docs/real-crm-risk-register.md')

  ;[
    '越权导入',
    '字段绕过',
    '重复数据污染',
    '错误报告泄露',
    '批次回滚误删',
    '历史活动误触发自动化'
  ].forEach(keyword => {
    assert(riskRegister.includes(keyword))
  })
  ;[
    '导入上传',
    '预检',
    '正式导入',
    '错误报告下载',
    '重试',
    '回滚'
  ].forEach(keyword => {
    assert(riskRegister.includes(keyword))
  })
  assert(riskRegister.includes('TenantImportJobServiceTest'))
  assert(riskRegister.includes('TenantImportRollbackServiceTest'))
  assert(riskRegister.includes('TenantImportAuditServiceTest'))
  assert(riskRegister.includes('tenantImportCenter.test.js'))
})

test('真实 CRM 风险登记表覆盖试点发布反馈验收闭环风险和关键门禁', () => {
  const riskRegister = readDoc('docs/real-crm-risk-register.md')

  ;[
    '门禁误放行',
    '客户反馈泄露敏感信息',
    '问题优先级误判',
    '阻塞问题未纳入验收',
    '版本记录不完整',
    '回归清单走过场',
    '试点结论失真'
  ].forEach(keyword => {
    assert(riskRegister.includes(keyword))
  })
  ;['影响', '触发场景', '缓解措施', '验收方式'].forEach(keyword => {
    assert(riskRegister.includes(keyword))
  })
  ;[
    '发布门禁',
    '问题审计',
    '敏感信息脱敏',
    '回归清单',
    '验收看板'
  ].forEach(keyword => {
    assert(riskRegister.includes(keyword))
  })
  assert(riskRegister.includes('PilotReleaseGateServiceTest'))
  assert(riskRegister.includes('PilotFeedbackServiceTest'))
  assert(riskRegister.includes('PilotTenantAcceptanceServiceTest'))
  assert(riskRegister.includes('PilotRegressionChecklistServiceTest'))
  assert(riskRegister.includes('pilotAcceptanceDashboard.test.js'))
})

test('真实 CRM 风险登记表覆盖正式商用套餐订阅和内部账单风险边界', () => {
  const riskRegister = readDoc('docs/real-crm-risk-register.md')

  ;[
    '套餐权益误配',
    '用量统计不准',
    '超限误拦截',
    '试用转正式误操作',
    '内部账单金额错误',
    '折扣滥用',
    '被误认为真实发票'
  ].forEach(keyword => {
    assert(riskRegister.includes(keyword))
  })
  ;['影响', '触发场景', '缓解措施', '验收方式'].forEach(keyword => {
    assert(riskRegister.includes(keyword))
  })
  assert(riskRegister.includes('正式商用套餐、订阅权益与内部账单闭环风险'))
  assert(riskRegister.includes('不接真实支付、发票、税务和外部财务系统'))
  assert(riskRegister.includes('内部账单只作为平台运营和商务跟进口径'))
  ;[
    'CommercialPlanServiceTest',
    'CommercialEntitlementServiceTest',
    'CommercialUsageMeterServiceTest',
    'CommercialSubscriptionServiceTest',
    'CommercialLimitGuardServiceTest',
    'InternalBillServiceTest',
    'CommercialFollowupServiceTest',
    'CommercialInvoiceServiceTest',
    'commercialBilling.test.js'
  ].forEach(keyword => {
    assert(riskRegister.includes(keyword))
  })
})
