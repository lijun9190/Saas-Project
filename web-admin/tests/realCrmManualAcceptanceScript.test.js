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

test('准商业手工验收脚本覆盖核心 CRM 流程和 No-Go 条件', () => {
  const source = readDoc('docs/real-crm-manual-acceptance-script.md')

  ;['线索', '客户', '商机', '报价', '合同', '工单', '报表', '自动化', '权限'].forEach(keyword => {
    assert(source.includes(keyword))
  })
  ;['账号角色', '操作步骤', '预期结果', 'No-Go 条件'].forEach(keyword => {
    assert(source.includes(keyword))
  })
  assert(source.includes('真实支付'))
  assert(source.includes('外部沟通系统'))
  assert(source.includes('商机阶段变化'))
  assert(source.includes('站内通知'))
  assert(source.includes('对象标签'))
  assert(source.includes('客户生命周期历史'))
  assert(source.includes('续约商机'))
  assert(source.includes('客户附件上传下载删除'))
  assert(source.includes('合同附件上传下载删除'))
  assert(source.includes('工单附件上传下载删除'))
  assert(source.includes('拜访附件上传下载删除'))
  assert(source.includes('本轮只使用本地存储'))
  assert(source.includes('动作类型、对象类型、对象 ID'))
  assert(source.includes('企微、钉钉或飞书'))
  assert(source.includes('客户健康度'))
  assert(source.includes('续约预警'))
  assert(source.includes('客户成功工作台'))
  assert(source.includes('客户交接清单'))
  assert(source.includes('经营指标'))
  assert(source.includes('健康分误判'))
  assert(source.includes('续约重复提醒'))
  assert(source.includes('越权查看客户风险'))
  assert(source.includes('风险金额口径不一致'))
  assert(source.includes('部门层级'))
  assert(source.includes('数据范围'))
  assert(source.includes('协作人'))
  assert(source.includes('审批中心'))
  assert(source.includes('客户转移'))
  assert(source.includes('公海领取'))
  assert(source.includes('审计记录'))
  assert(source.includes('外部组织架构同步'))
  assert(source.includes('外部审批'))
  assert(source.includes('外部 IM'))
  assert(source.includes('生产部署'))
  assert(source.includes('Go'))
  assert(source.includes('Conditional Go'))
  assert(source.includes('No-Go'))
  ;['安全导出', '保存视图', '经营目标', '目标达成率', '字段脱敏', '导出审计'].forEach(keyword => {
    assert(source.includes(keyword))
  })
  ;['外部 BI', '外部邮件推送', 'Redis 缓存', '财务结算'].forEach(keyword => {
    assert(source.includes(keyword))
  })
  ;['销售漏斗转化率', '客户健康评分', '续约风险客户数', '合同应收回款金额', '工单 SLA 达标率', '拜访覆盖率', '跟进完成率'].forEach(keyword => {
    assert(source.includes(keyword))
  })
  assert(source.includes('视图不保存查询结果快照'))
  assert(source.includes('完成率超过 100% 不截断'))
  ;['字典配置', '阶段配置', '字段配置', '编号规则', '业务规则', '初始化模板', '配置历史', '恢复默认值'].forEach(keyword => {
    assert(source.includes(keyword))
  })
  assert(source.includes('新租户初始化验收路径'))
  assert(source.includes('已有租户配置变更验收路径'))
  assert(source.includes('低代码表单设计器'))
  assert(source.includes('外部组织同步'))
})

test('准商业手工验收脚本覆盖正式商用套餐订阅和内部账单验收路径', () => {
  const source = readDoc('docs/real-crm-manual-acceptance-script.md')

  ;[
    '套餐配置',
    '权益控制',
    '用量统计',
    '试用转正式',
    '到期提醒',
    '超限拦截',
    '内部账单',
    '商务跟进',
    '租户侧套餐权益展示',
    '平台侧商业运营视图'
  ].forEach(keyword => {
    assert(source.includes(keyword))
  })
  assert(source.includes('本轮内部账单不是发票、不接真实支付'))
  assert(source.includes('不接发票、税务或外部财务系统'))
  assert(source.includes('平台商业运营页面'))
  assert(source.includes('租户设置订阅摘要'))
  ;[
    'CommercialPlanServiceTest',
    'CommercialEntitlementServiceTest',
    'CommercialUsageMeterServiceTest',
    'CommercialSubscriptionServiceTest',
    'CommercialLimitGuardServiceTest',
    'InternalBillServiceTest',
    'CommercialFollowupServiceTest',
    'commercialBilling.test.js',
    'commercialSubscriptions.test.js'
  ].forEach(keyword => {
    assert(source.includes(keyword))
  })
})

test('准商业手工验收脚本不包含敏感凭证或生产连接信息', () => {
  const source = readDoc('docs/real-crm-manual-acceptance-script.md')

  assert(source.includes('不记录真实账号密码'))
  assert(source.includes('不记录真实客户资料'))
  assert(source.includes('Token'))
  assert(!/password\s*=/i.test(source))
  assert(!/jdbc:mysql:\/\//i.test(source))
  assert(!/bearer\s+[a-z0-9._-]+/i.test(source))
  assert(!/(^|[^a-z])sk-[a-z0-9]{8,}/i.test(source))
})

test('准商业演示数据说明覆盖新增样例且不承诺外部服务', () => {
  const source = readDoc('docs/real-crm-demo-data-guide.md')

  ;['审批定义', '工单', '客户关系', '拜访', '报表视图'].forEach(keyword => {
    assert(source.includes(keyword))
  })
  ;['不接真实支付', '不接真实邮件', '不调用真实地图服务', '不执行任意 SQL'].forEach(keyword => {
    assert(source.includes(keyword))
  })
  assert(source.includes('不得写成已经完成真实邮件'))
  assert(source.includes('不得写成已经完成真实支付'))
})

test('准商业手工验收脚本覆盖平台租户运营后台与可见范围', () => {
  const source = readDoc('docs/real-crm-manual-acceptance-script.md')

  ;[
    '租户交付工作台',
    '初始化结果',
    '配置完成度',
    '使用健康度',
    '运维检查清单',
    '生命周期状态',
    '运营备注',
    '跟进待办'
  ].forEach(keyword => {
    assert(source.includes(keyword))
  })
  assert(source.includes('平台用户可见范围'))
  assert(source.includes('不能直接查看租户敏感业务明细'))
  assert(source.includes('不承诺真实支付'))
  assert(source.includes('不承诺外部工单'))
  assert(source.includes('不承诺外部 IM'))
  assert(source.includes('不承诺邮件、短信、外部 BI 或生产部署'))
  assert(source.includes('PlatformTenantOpsNoteServiceTest'))
  assert(source.includes('platformTenantOpsNotes.test.js'))
})

test('准商业手工验收脚本覆盖平台安全运维只读汇总和暂缓边界', () => {
  const source = readDoc('docs/real-crm-manual-acceptance-script.md')

  ;[
    '平台安全运维页面',
    '系统健康检查',
    '活动异常事件',
    '任务失败记录',
    '容量限额摘要',
    '安全运营摘要',
    '平台安全运维可见范围'
  ].forEach(keyword => {
    assert(source.includes(keyword))
  })
  assert(source.includes('只读汇总'))
  assert(source.includes('不能直接查看租户敏感业务明细'))
  assert(source.includes('不展示附件路径'))
  assert(source.includes('不展示异常堆栈'))
  assert(source.includes('不承诺外部 APM'))
  assert(source.includes('不承诺外部告警'))
  assert(source.includes('不承诺真实自动备份'))
  assert(source.includes('不承诺生产部署'))
  assert(source.includes('不承诺系统级计划任务'))
  assert(source.includes('PlatformSystemHealthServiceTest'))
  assert(source.includes('PlatformOpsEventServiceTest'))
  assert(source.includes('PlatformOpsTaskFailureServiceTest'))
  assert(source.includes('PlatformOpsCapacityServiceTest'))
  assert(source.includes('PlatformSecurityOpsSummaryServiceTest'))
  assert(source.includes('platformSecurityOps.test.js'))
})

test('准商业手工验收脚本覆盖试点发布反馈验收闭环', () => {
  const source = readDoc('docs/real-crm-manual-acceptance-script.md')

  ;[
    '试点发布门禁',
    '版本记录',
    '反馈提交',
    '问题处理',
    '阻塞问题',
    '试点验收看板',
    '回归清单',
    '试点结论',
    '是否可扩大试点'
  ].forEach(keyword => {
    assert(source.includes(keyword))
  })
  ;[
    '不承诺外部工单',
    '不承诺外部 IM',
    '不承诺真实支付',
    '不承诺灰度平台',
    '不承诺生产部署',
    '不承诺应用商店发布'
  ].forEach(keyword => {
    assert(source.includes(keyword))
  })
  ;[
    'PilotReleaseGateServiceTest',
    'PilotReleaseVersionServiceTest',
    'PilotFeedbackServiceTest',
    'PilotIssueServiceTest',
    'PilotTenantAcceptanceServiceTest',
    'PilotRegressionChecklistServiceTest',
    'pilotReleaseWorkbench.test.js',
    'pilotFeedback.test.js',
    'pilotAcceptanceDashboard.test.js'
  ].forEach(keyword => {
    assert(source.includes(keyword))
  })
})

test('准商业手工验收脚本覆盖导入治理和批次回滚验收路径', () => {
  const source = readDoc('docs/real-crm-manual-acceptance-script.md')

  ;[
    '导入中心',
    '模板下载',
    'CSV 预检',
    '客户、联系人和线索导入',
    '商机、合同和工单导入',
    '错误报告下载',
    '重新上传修正文件',
    '批次回滚预览',
    '执行回滚'
  ].forEach(keyword => {
    assert(source.includes(keyword))
  })
  assert(source.includes('导入上传、预检、正式导入、错误报告下载、重试和回滚均写入审计'))
  assert(source.includes('历史活动导入不得触发当前待办、外部通知或自动化动作'))
  assert(source.includes('TenantImportRollbackServiceTest'))
  assert(source.includes('tenantImportCenter.test.js'))
})
