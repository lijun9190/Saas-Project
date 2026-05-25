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

test('平台概览 API 提供查看和导出方法', () => {
  const source = readProjectFile('src/api/platform.js')

  assert(source.includes('export function fetchPlatformOverview()'))
  assert(source.includes("request.get('/api/platform/overview')"))
  assert(source.includes('export function exportPlatformOverview()'))
  assert(source.includes("request.get('/api/platform/overview/export')"))
})
