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

test('M2 备份恢复实际演练记录覆盖风险编号、演练范围和结论', () => {
  const source = readDoc('docs/m2-backup-restore-actual-drill-record.md')

  assert(source.includes('M2 备份恢复实际演练记录'))
  assert(source.includes('M2-RISK-003'))
  assert(source.includes('非破坏性演练'))
  assert(source.includes('执行结论'))
  assert(source.includes('部分通过'))
  assert(source.includes('未执行原因'))
  assert(source.includes('复跑计划'))
  assert(source.includes('关闭结论'))
  assert(source.includes('Conditional Go'))
})

test('M2 备份恢复实际演练记录明确禁止危险操作和不伪装完成', () => {
  const source = readDoc('docs/m2-backup-restore-actual-drill-record.md')

  assert(source.includes('不得清库'))
  assert(source.includes('不得删表'))
  assert(source.includes('不得截断表'))
  assert(source.includes('不得把未执行的破坏性恢复写成已完成'))
  assert(source.includes('需要用户明确确认'))
  assert(!source.includes('破坏性恢复已完成'))
  assert(!source.includes('所有备份恢复风险已关闭'))
})

test('M2 备份恢复实际演练记录不包含敏感凭证或生产连接信息', () => {
  const source = readDoc('docs/m2-backup-restore-actual-drill-record.md')

  assert(source.includes('不得记录真实账号'))
  assert(source.includes('不得记录连接串'))
  assert(source.includes('不得记录 Token'))
  assert(!/jdbc:mysql:\/\//i.test(source))
  assert(!/password\s*=/i.test(source))
  assert(!/bearer\s+[a-z0-9._-]+/i.test(source))
  assert(!/(^|[^a-z])sk-[a-z0-9]{8,}/i.test(source))
  assert(!/(prod|production|生产库)[-_a-z0-9]*\.(mysql|db|rds|internal|corp)/i.test(source))
})
