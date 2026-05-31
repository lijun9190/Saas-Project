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
  assert(riskRegister.includes('移动端'))
  assert(riskRegister.includes('触发信号'))
  assert(riskRegister.includes('处置动作'))
  assert(riskRegister.includes('No-Go'))
  assert(riskRegister.includes('真实外部沟通系统暂缓'))
})
