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

test('M2 备份恢复演练记录模板覆盖公开商用前最小字段', () => {
  const source = readDoc('docs/m2-backup-restore-drill-record-template.md')

  assert(source.includes('演练编号'))
  assert(source.includes('演练时间'))
  assert(source.includes('演练范围'))
  assert(source.includes('备份对象'))
  assert(source.includes('恢复目标'))
  assert(source.includes('执行人'))
  assert(source.includes('复核人'))
  assert(source.includes('执行结果'))
  assert(source.includes('风险处置'))
  assert(source.includes('下一步'))
})

test('M2 备份恢复演练记录模板覆盖危险操作和脱敏边界', () => {
  const source = readDoc('docs/m2-backup-restore-drill-record-template.md')

  assert(source.includes('不得连接生产库'))
  assert(source.includes('不得执行清库'))
  assert(source.includes('不得执行删表'))
  assert(source.includes('不得执行截断表'))
  assert(source.includes('不得记录数据库密码'))
  assert(source.includes('不得记录连接串'))
  assert(source.includes('不得记录 Token'))
  assert(source.includes('不得记录真实客户数据'))
  assert(source.includes('不得记录完整 SQL'))
  assert(source.includes('脱敏'))
})

test('M2 备份恢复演练记录模板不包含敏感凭证或生产连接信息', () => {
  const source = readDoc('docs/m2-backup-restore-drill-record-template.md')

  assert(!/password\s*=/i.test(source))
  assert(!/jdbc:mysql:\/\//i.test(source))
  assert(!/bearer\s+[a-z0-9._-]+/i.test(source))
  assert(!/(^|[^a-z])sk-[a-z0-9]{8,}/i.test(source))
  assert(!/drop\s+database/i.test(source))
  assert(!/drop\s+table/i.test(source))
  assert(!/truncate\s+table/i.test(source))
})
