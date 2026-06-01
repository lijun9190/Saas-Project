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

test('准商业验收清单覆盖能力域、No-Go 和暂缓项', () => {
  const checklist = readDoc('docs/real-crm-commercial-readiness-checklist.md')

  ;['客户 360', '报价合同', '审批管控', '售后工单', '报表钻取', '自定义分析', '数据迁移', '自动化', '开放底座', '权限协作', '移动适配'].forEach(keyword => {
    assert(checklist.includes(keyword))
  })
  ;['租户隔离失败', '数据范围绕过', '敏感信息泄露', '关键写入无审计', '导入破坏数据', '审批绕过', '开放 API 越权', '报表注入风险'].forEach(keyword => {
    assert(checklist.includes(keyword))
  })
  ;['真实支付', '真实邮件', '电话', '日历', '企微', '钉钉', '飞书'].forEach(keyword => {
    assert(checklist.includes(keyword))
  })
  assert(checklist.includes('mvn -f pom.xml -pl backend/saas-admin-api test'))
  assert(checklist.includes('cd web-admin && npm run build'))
  assert(checklist.includes('docs/real-crm-manual-acceptance-script.md'))
})
