const assert = require('assert')
const fs = require('fs')
const path = require('path')

function readProjectFile(relativePath) {
  return fs.readFileSync(path.join(__dirname, '..', relativePath), 'utf8')
}

function test(name, fn) {
  try {
    fn()
    console.log(`PASS ${name}`)
  } catch (error) {
    console.error(`FAIL ${name}`)
    throw error
  }
}

test('平台概览页面展示最近 7 天收入趋势并保留加载态', () => {
  const source = readProjectFile('src/views/PlatformDashboard.vue')

  assert(source.includes('v-loading="loading"'))
  assert(source.includes('revenueTrend'))
  assert(source.includes('el-table'))
  assert(source.includes('最近 7 天收入趋势'))
  assert(source.includes('amountCent'))
  assert(source.includes('paidOrderCount'))
})
