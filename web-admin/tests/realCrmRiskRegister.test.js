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
  assert(riskRegister.includes('本轮只使用本地存储'))
  assert(riskRegister.includes('触发信号'))
  assert(riskRegister.includes('处置动作'))
  assert(riskRegister.includes('No-Go'))
  assert(riskRegister.includes('Conditional Go'))
  assert(riskRegister.includes('后续优化'))
  assert(riskRegister.includes('真实外部沟通系统暂缓'))
})
